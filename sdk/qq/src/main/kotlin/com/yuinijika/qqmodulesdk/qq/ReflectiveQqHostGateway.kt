package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.core.HostReflection

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkCallback
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.FriendInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.MemberRole
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * Best-effort reflective gateway over QQ internals. No host classes are referenced
 * at compile time; every lookup goes through [HostReflection] and failures are turned
 * into structured [SdkResult.Failure] values.
 *
 * Supported: current account, uin/uid conversion (QRoute relation API), friend
 * check, group list (QRoute `ITroopListRepoApi`), text send (QRoute `IMsgUtilApi`
 * + kernel message service), recall, group whole-mute and local JSON gray tips.
 * Text, At, Image (local path), Voice, Video, File, Reply and Card elements are
 * mapped through host `IMsgUtilApi.create*` builders; unknown elements are
 * reported as `UNSUPPORTED`.
 */
public class ReflectiveQqHostGateway(
    private val classLoader: ClassLoader,
) : QqHostGateway {
    override fun currentAccount(): SdkResult<AccountInfo> = guarded("currentAccount") {
        val runtime = runtimeOrNull() ?: return@guarded fail(ErrorCode.NOT_READY, "Host runtime is not available")
        val uin = (HostReflection.readPropertyOrNull(runtime, "currentUin") as? String).orEmpty()
        if (uin.isBlank()) return@guarded fail(ErrorCode.NOT_READY, "No account is signed in")
        val nickname = (HostReflection.readPropertyOrNull(runtime, "currentNickname") as? String)
            ?.takeIf { it.isNotBlank() }
        SdkResult.ok(AccountInfo(uin = uin, nickname = nickname))
    }

    override fun isFriend(uin: String): SdkResult<Boolean> = guarded("isFriend") {
        val uid = uidFromUin(uin).getOrNull()
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Cannot resolve uid for uin '$uin'")
        val service = qrouteApi("com.tencent.qqnt.ntrelation.friendsinfo.api.IFriendsInfoService")
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "IFriendsInfoService is not available")
        val result = runCatching { HostReflection.invokeMethod(service, "isFriend", uid, "") }.getOrNull()
            ?: runCatching { HostReflection.invokeMethod(service, "isFriend", uid) }.getOrNull()
        val friend = result as? Boolean
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "IFriendsInfoService.isFriend signature not matched")
        SdkResult.ok(friend)
    }

    override fun uidFromUin(uin: String): SdkResult<String> = relationCall("getUidFromUin", uin)

    override fun uinFromUid(uid: String): SdkResult<String> = relationCall("getUinFromUid", uid)

    private fun relationCall(method: String, value: String): SdkResult<String> = guarded("relation.$method") {
        val service = qrouteApi(RELATION_API) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "$RELATION_API is not available")
        val result = HostReflection.invokeMethod(service, method, value) as? String
        if (result.isNullOrBlank()) {
            SdkResult.Failure(ErrorCode.NOT_READY, "Relation API returned an empty result for '$value'")
        } else {
            SdkResult.ok(result)
        }
    }

    override fun groups(): SdkResult<List<GroupInfo>> = guarded("groups") {
        val service = qrouteApi(TROOP_REPO_API) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "$TROOP_REPO_API is not available")
        val raw = HostReflection.invokeMethod(service, "getTroopListFromCache") as? List<*>
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "getTroopListFromCache returned no list")
        val groups = raw.mapNotNull { item ->
            item ?: return@mapNotNull null
            val groupUin = HostReflection.readPropertyOrNull(item, "troopuin")?.toString().orEmpty()
            if (groupUin.isBlank()) return@mapNotNull null
            val name = (HostReflection.readPropertyOrNull(item, "troopname")
                ?: HostReflection.readPropertyOrNull(item, "troopNameFromNT"))?.toString().orEmpty().ifBlank { groupUin }
            val owner = HostReflection.readPropertyOrNull(item, "troopowneruin")?.toString()?.takeIf { it.isNotBlank() }
            GroupInfo(groupUin = groupUin, name = name, ownerUin = owner)
        }
        SdkResult.ok(groups)
    }

    override fun friends(): SdkResult<List<FriendInfo>> = guarded("friends") {
        val service = qrouteApi(FRIENDS_INFO_API)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "$FRIENDS_INFO_API is not available")
        val raw = HostReflection.invokeMethod(service, "getAllFriend", "") as? List<*>
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "getAllFriend returned no list")
        val friends = raw.mapNotNull { item ->
            item ?: return@mapNotNull null
            val uid = HostReflection.readPropertyOrNull(item, "uid")?.toString()?.takeIf { it.isNotBlank() }
            val uin = HostReflection.readPropertyOrNull(item, "uin")?.toString()?.takeIf { it.isNotBlank() }
                ?: uid?.let { runCatching { uinFromUid(it).getOrNull() }.getOrNull() }
            if (uin.isNullOrBlank()) return@mapNotNull null
            val nickname = (HostReflection.readPropertyOrNull(item, "nick")
                ?: HostReflection.readPropertyOrNull(item, "nickname"))?.toString()?.takeIf { it.isNotBlank() }
            val remark = HostReflection.readPropertyOrNull(item, "remark")?.toString()?.takeIf { it.isNotBlank() }
            FriendInfo(uin = uin, uid = uid, nickname = nickname, remark = remark)
        }
        SdkResult.ok(friends)
    }

    override fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit> =
        guarded("setMemberShutUp") {
            val service = kernelService("groupService")
                ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available")
            val uid = resolveUid(uin) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Cannot resolve uid for uin '$uin'")
            val info = HostReflection.newInstance(classLoader, listOf(GROUP_MEMBER_SHUT_UP_INFO_CLASS))
                ?: return@guarded fail(ErrorCode.UNSUPPORTED, "GroupMemberShutUpInfo class not found")
            val uidWritten = HostReflection.writePropertyOrNull(info, "uid", uid)
            val timeWritten = HostReflection.writePropertyOrNull(info, "timeStamp", seconds)
            if (!uidWritten || !timeWritten) {
                return@guarded fail(ErrorCode.UNSUPPORTED, "GroupMemberShutUpInfo fields are not writable")
            }
            val infos = ArrayList<Any>().apply { add(info) }
            HostReflection.invokeMethodAllowingCallback(service, "setMemberShutUp", groupUin.toLong(), infos)
            SdkResult.ok(Unit)
        }

    override fun kickMember(groupUin: String, uin: String, block: Boolean): SdkResult<Unit> = guarded("kickMember") {
        val service = kernelService("groupService")
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available")
        val uid = resolveUid(uin) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Cannot resolve uid for uin '$uin'")
        val uids = ArrayList<String>().apply { add(uid) }
        HostReflection.invokeMethodAllowingCallback(service, "kickMember", groupUin.toLong(), uids, block, "")
        SdkResult.ok(Unit)
    }

    override fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit> =
        guarded("setMemberAdmin") {
            val service = kernelService("groupService")
                ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available")
            val uid = resolveUid(uin) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Cannot resolve uid for uin '$uin'")
            val role = HostReflection.enumConstant(classLoader, MEMBER_ROLE_CLASS, if (admin) "ADMIN" else "MEMBER")
                ?: return@guarded fail(ErrorCode.UNSUPPORTED, "MemberRole enum is not available")
            HostReflection.invokeMethodAllowingCallback(service, "modifyMemberRole", groupUin.toLong(), uid, role)
            SdkResult.ok(Unit)
        }

    override fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit> =
        guarded("setMemberCard") {
            val service = kernelService("groupService")
                ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available")
            val uid = resolveUid(uin) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Cannot resolve uid for uin '$uin'")
            HostReflection.invokeMethodAllowingCallback(service, "modifyMemberCardName", groupUin.toLong(), uid, card)
            SdkResult.ok(Unit)
        }

    private fun resolveUid(uin: String): String? = uidFromUin(uin).getOrNull()

    override fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit> = guarded("send") {
        if (elements.isEmpty()) return@guarded fail(ErrorCode.INVALID_ARGUMENT, "elements must not be empty")
        val service = kernelService("msgService")
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel message service is not available")
        val msgUtil = qrouteApi(MSG_UTIL_API)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "$MSG_UTIL_API is not available")
        val contactObject = createContact(contact)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Host Contact class not found")
        val elementObjects = ArrayList<Any>()
        for (element in elements) {
            when (val created = createMessageElement(msgUtil, element)) {
                is SdkResult.Success -> elementObjects += created.value
                is SdkResult.Failure -> return@guarded created
            }
        }
        val msgId = (HostReflection.invokeMethod(
            service,
            "generateMsgUniqueId",
            contact.chatType.value,
            System.currentTimeMillis(),
        ) as? Number)?.toLong() ?: return@guarded fail(ErrorCode.INTERNAL, "generateMsgUniqueId returned no id")
        HostReflection.invokeMethodAllowingCallback(
            service,
            "sendMsg",
            msgId,
            contactObject,
            elementObjects,
            HashMap<Int, Any>(),
        )
        SdkResult.ok(Unit)
    }

    override fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> = guarded("sendGrayTip") {
        val service = kernelService("msgService")
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel message service is not available")
        val contactObject = createContact(contact)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Host Contact class not found")
        val grayElement = HostReflection.newInstance(
            classLoader,
            GRAY_ELEMENT_CLASSES,
            businessId,
            json,
            "",
            false,
            null,
        ) ?: return@guarded fail(ErrorCode.UNSUPPORTED, "JsonGrayElement class not found")
        HostReflection.invokeMethodAllowingCallback(
            service,
            "addLocalJsonGrayTipMsg",
            contactObject,
            grayElement,
            true,
            true,
        )
        SdkResult.ok(Unit)
    }

    override fun fetchGroupMembers(groupUin: String, callback: SdkCallback<List<GroupMemberInfo>>) {
        val service = runCatching { kernelService("groupService") }.getOrNull()
        if (service == null) {
            callback.onResult(SdkResult.Failure(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available"))
            return
        }
        val method = HostReflection.allMethods(service.javaClass).firstOrNull { candidate ->
            candidate.name == "getAllMemberList" &&
                candidate.parameterCount == 3 &&
                candidate.parameterTypes[0].let { it == Long::class.javaPrimitiveType || it == java.lang.Long::class.java } &&
                candidate.parameterTypes[2].isInterface
        }
        if (method == null) {
            callback.onResult(SdkResult.Failure(ErrorCode.UNSUPPORTED, "getAllMemberList signature not found"))
            return
        }
        val callbackType = method.parameterTypes[2]
        val proxy = Proxy.newProxyInstance(
            callbackType.classLoader ?: classLoader,
            arrayOf<Class<*>>(callbackType),
            InvocationHandler { _, callbackMethod, args ->
                try {
                    val errCode = (args?.firstOrNull() as? Number)?.toInt() ?: -1
                    if (errCode != 0) {
                        callback.onResult(
                            SdkResult.Failure(ErrorCode.HOST_UNSUPPORTED, "getAllMemberList failed with code $errCode"),
                        )
                    } else {
                        val result = args?.lastOrNull()
                        val infos = HostReflection.readPropertyOrNull(result, "infos") as? Map<*, *> ?: emptyMap<Any?, Any?>()
                        callback.onResult(SdkResult.ok(infos.values.mapNotNull { mapMember(it) }))
                    }
                } catch (t: Throwable) {
                    callback.onResult(
                        SdkResult.Failure(ErrorCode.INTERNAL, "Failed to parse group members: ${t.message}", t),
                    )
                }
                defaultReturnValue(callbackMethod.returnType)
            },
        )
        try {
            method.isAccessible = true
            method.invoke(service, groupUin.toLong(), false, proxy)
        } catch (t: Throwable) {
            val cause = (t as? InvocationTargetException)?.targetException ?: t
            callback.onResult(SdkResult.Failure(ErrorCode.INTERNAL, "getAllMemberList invocation failed: ${cause.message}", cause))
        }
    }

    private fun mapMember(raw: Any?): GroupMemberInfo? {
        raw ?: return null
        val uin = HostReflection.readPropertyOrNull(raw, "uin")?.toString().orEmpty()
        if (uin.isBlank()) return null
        val role = when (HostReflection.readPropertyOrNull(raw, "role")?.toString()?.uppercase()) {
            "OWNER" -> MemberRole.OWNER
            "ADMIN" -> MemberRole.ADMIN
            "MEMBER" -> MemberRole.MEMBER
            else -> MemberRole.UNKNOWN
        }
        return GroupMemberInfo(
            uin = uin,
            uid = HostReflection.readPropertyOrNull(raw, "uid")?.toString()?.takeIf { it.isNotBlank() },
            nickname = HostReflection.readPropertyOrNull(raw, "nick")?.toString()?.takeIf { it.isNotBlank() },
            card = HostReflection.readPropertyOrNull(raw, "cardName")?.toString()?.takeIf { it.isNotBlank() },
            role = role,
            shutUpEndTimeSec = (HostReflection.readPropertyOrNull(raw, "shutUpTime") as? Number)?.toLong() ?: 0L,
        )
    }

    private fun defaultReturnValue(type: Class<*>): Any? = when (type) {
        Void.TYPE -> null
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        else -> null
    }

    override fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit> = guarded("poke") {
        val runtime = runtimeOrNull() ?: return@guarded fail(ErrorCode.NOT_READY, "Host runtime is not available")
        val handler = HostReflection.invokeMethod(runtime, "getBusinessHandler", POKE_HANDLER_CLASS)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "PaiYiPai handler is not available")
        val peer = contact.peerUin.ifBlank { contact.peerUid }
        val stringFirst = HostReflection.allMethods(handler.javaClass).firstOrNull { candidate ->
            candidate.returnType == Void.TYPE &&
                candidate.parameterTypes.toList() == listOf(
                    String::class.java,
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                )
        }
        val intFirst = HostReflection.allMethods(handler.javaClass).firstOrNull { candidate ->
            candidate.returnType == Void.TYPE &&
                candidate.parameterTypes.toList() == listOf(
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    String::class.java,
                    String::class.java,
                )
        }
        val method = stringFirst ?: intFirst
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "PaiYiPai handler method signature not found")
        method.isAccessible = true
        if (stringFirst != null) {
            method.invoke(handler, targetUin, peer, contact.chatType.value, 1)
        } else {
            method.invoke(handler, contact.chatType.value, 1, targetUin, peer)
        }
        SdkResult.ok(Unit)
    }

    override fun like(uin: String, count: Int): SdkResult<Unit> = guarded("like") {
        val runtime = runtimeOrNull() ?: return@guarded fail(ErrorCode.NOT_READY, "Host runtime is not available")
        val selfUin = (HostReflection.readPropertyOrNull(runtime, "currentUin") as? String)?.toLongOrNull()
            ?: return@guarded fail(ErrorCode.NOT_READY, "Current account is not available")
        val targetUin = uin.toLongOrNull()
            ?: return@guarded fail(ErrorCode.INVALID_ARGUMENT, "uin must be numeric: '$uin'")
        val handler = HostReflection.invokeMethod(runtime, "getBusinessHandler", CARD_HANDLER_CLASS)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "CardHandler is not available")
        val method = HostReflection.allMethods(handler.javaClass).firstOrNull { candidate ->
            candidate.returnType == Void.TYPE &&
                candidate.parameterTypes.toList() == listOf(
                    Long::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType,
                    ByteArray::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                )
        } ?: return@guarded fail(ErrorCode.UNSUPPORTED, "CardHandler like method signature not found")
        val isFriend = isFriend(uin).getOrDefault(false)
        val requestData = byteArrayOf(12, 24, 0, 1, 6, 1, 49, 22, 1, if (isFriend) 49 else 53)
        method.isAccessible = true
        method.invoke(handler, selfUin, targetUin, requestData, if (isFriend) 1 else 5, count, 0)
        SdkResult.ok(Unit)
    }

    private fun createMessageElement(msgUtil: Any, element: MessageElement): SdkResult<Any> {
        val created: Any? = when (element) {
            is MessageElement.Text -> HostReflection.invokeMethod(msgUtil, "createTextElement", element.content)
            is MessageElement.At -> {
                val all = element.isAll
                val display = element.display.ifBlank {
                    if (all) "@全体成员" else "@" + element.targetUin.ifBlank { element.targetUid }
                }
                val uid = if (all) "0" else element.targetUid.ifBlank { element.targetUin }
                HostReflection.invokeMethod(msgUtil, "createAtTextElement", display, uid, if (all) 1 else 2)
            }
            is MessageElement.Image -> {
                val path = element.path
                if (path.isNullOrBlank()) {
                    return fail(ErrorCode.UNSUPPORTED, "Image element requires a local path (download remote images first)")
                }
                HostReflection.invokeMethod(msgUtil, "createPicElement", path, true, 0)
            }
            is MessageElement.Voice -> {
                val duration = (element.durationMs ?: 1000).coerceAtLeast(1000)
                HostReflection.invokeMethod(msgUtil, "createPttElement", element.path, duration, waveAmplitudes(duration))
            }
            is MessageElement.Video -> HostReflection.invokeMethod(msgUtil, "createVideoElement", element.path)
            is MessageElement.File -> HostReflection.invokeMethod(msgUtil, "createFileElement", element.path)
            is MessageElement.Reply -> HostReflection.invokeMethod(msgUtil, "createReplyElement", element.referencedMessageId)
            is MessageElement.Card -> {
                val jsonObject = HostReflection.newInstance(classLoader, JSON_OBJECT_CLASSES, element.json)
                    ?: return fail(ErrorCode.UNSUPPORTED, "org.json.JSONObject not available")
                HostReflection.invokeMethod(msgUtil, "createArkElement", jsonObject)
            }
            is MessageElement.Other -> return fail(ErrorCode.UNSUPPORTED, "Unsupported element type ${element.type}")
        }
        return if (created != null) {
            SdkResult.ok(created)
        } else {
            SdkResult.Failure(ErrorCode.INTERNAL, "Host element builder returned null for ${element::class.simpleName}")
        }
    }

    private fun waveAmplitudes(durationMs: Int): ArrayList<Byte> {
        val count = (durationMs / 40).coerceIn(20, 120)
        return ArrayList<Byte>(count).apply {
            for (index in 0 until count) add((15 + (index * 7) % 70).toByte())
        }
    }

    override fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit> = guarded("recall") {
        val service = kernelService("msgService")
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel message service is not available")
        val contactObject = createContact(contact)
            ?: return@guarded fail(ErrorCode.UNSUPPORTED, "Host Contact class not found")
        HostReflection.invokeMethodAllowingCallback(service, "recallMsg", contactObject, arrayListOf(messageId))
        SdkResult.ok(Unit)
    }

    override fun setGroupShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit> = guarded("setGroupShutUpAll") {
        val service = kernelService("groupService")
            ?: return@guarded fail(ErrorCode.CAPABILITY_MISSING, "Kernel group service is not available")
        HostReflection.invokeMethodAllowingCallback(service, "setGroupShutUp", groupUin.toLong(), enable)
        SdkResult.ok(Unit)
    }

    private fun <T> guarded(operation: String, block: () -> SdkResult<T>): SdkResult<T> = guardedResult(operation, block)

    private fun <T> guardedResult(operation: String, block: () -> SdkResult<T>): SdkResult<T> = try {
        block()
    } catch (t: Throwable) {
        val cause = (t as? InvocationTargetException)?.targetException ?: t
        SdkResult.Failure(ErrorCode.INTERNAL, "$operation failed: ${cause.message}", cause)
    }

    private fun fail(code: ErrorCode, message: String): SdkResult.Failure =
        SdkResult.Failure(code, message)

    private fun runtimeOrNull(): Any? = runCatching {
        val mobileQQ = HostReflection.invokeStatic(classLoader, "mqq.app.MobileQQ", "getMobileQQ")
            ?: return@runCatching null
        HostReflection.invokeMethod(mobileQQ, "peekAppRuntime")
    }.getOrNull()

    private fun qrouteApi(apiClassName: String): Any? = runCatching {
        val apiClass = HostReflection.loadClass(classLoader, apiClassName) ?: return@runCatching null
        HostReflection.invokeStatic(classLoader, "com.tencent.mobileqq.qroute.QRoute", "api", apiClass)
    }.getOrNull()

    private fun kernelService(holderProperty: String): Any? = runCatching {
        val runtime = runtimeOrNull() ?: return@runCatching null
        val kernelInterface = HostReflection.loadClass(classLoader, KERNEL_SERVICE_INTERFACE)
            ?: return@runCatching null
        val kernelImpl = HostReflection.invokeMethod(runtime, "getRuntimeService", kernelInterface, "")
            ?: return@runCatching null
        val holder = HostReflection.readPropertyOrNull(kernelImpl, holderProperty)
            ?: return@runCatching null
        HostReflection.readPropertyOrNull(holder, "service")
    }.getOrNull()

    private fun createContact(contact: ContactRef): Any? {
        val uid = contact.peerUid.ifBlank { contact.peerUin }
        return HostReflection.newInstance(
            classLoader,
            CONTACT_CLASSES,
            contact.chatType.value,
            uid,
            contact.guildId,
        )
    }

    private companion object {
        const val RELATION_API: String = "com.tencent.relation.common.api.IRelationNTUinAndUidApi"
        const val TROOP_REPO_API: String = "com.tencent.qqnt.troop.ITroopListRepoApi"
        const val KERNEL_SERVICE_INTERFACE: String = "com.tencent.qqnt.kernel.api.IKernelService"
        const val MSG_UTIL_API: String = "com.tencent.qqnt.msg.api.IMsgUtilApi"
        const val FRIENDS_INFO_API: String = "com.tencent.qqnt.ntrelation.friendsinfo.api.IFriendsInfoService"
        const val GROUP_MEMBER_SHUT_UP_INFO_CLASS: String = "com.tencent.qqnt.kernel.nativeinterface.GroupMemberShutUpInfo"
        const val MEMBER_ROLE_CLASS: String = "com.tencent.qqnt.kernelpublic.nativeinterface.MemberRole"
        const val POKE_HANDLER_CLASS: String = "com.tencent.mobileqq.paiyipai.PaiYiPaiHandler"
        const val CARD_HANDLER_CLASS: String = "com.tencent.mobileqq.app.CardHandler"
        val GRAY_ELEMENT_CLASSES: List<String> = listOf(
            "com.tencent.qqnt.kernelpublic.nativeinterface.JsonGrayElement",
            "com.tencent.qqnt.kernel.nativeinterface.JsonGrayElement",
        )
        val JSON_OBJECT_CLASSES: List<String> = listOf("org.json.JSONObject")
        val CONTACT_CLASSES: List<String> = listOf(
            "com.tencent.qqnt.kernelpublic.nativeinterface.Contact",
            "com.tencent.qqnt.kernel.nativeinterface.Contact",
        )
    }
}
