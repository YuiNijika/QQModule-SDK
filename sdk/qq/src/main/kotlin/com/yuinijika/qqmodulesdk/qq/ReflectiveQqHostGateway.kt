package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.core.HostReflection

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import java.lang.reflect.InvocationTargetException

/**
 * Best-effort reflective gateway over QQ internals. No host classes are referenced
 * at compile time; every lookup goes through [HostReflection] and failures are turned
 * into structured [SdkResult.Failure] values.
 *
 * Supported in v1: current account, uin/uid conversion (QRoute relation API),
 * group list (QRoute `ITroopListRepoApi`), recall (kernel message service) and
 * group whole-mute (kernel group service). `send` and `isFriend` are not yet
 * implemented here and return `UNSUPPORTED`; supply a custom [QqHostGateway] or
 * wait for the host-validated adapter before relying on them.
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

    override fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit> =
        fail(ErrorCode.UNSUPPORTED, "send is not implemented in the v1 reflective gateway; provide a QqHostGateway")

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
        val CONTACT_CLASSES: List<String> = listOf(
            "com.tencent.qqnt.kernelpublic.nativeinterface.Contact",
            "com.tencent.qqnt.kernel.nativeinterface.Contact",
        )
    }
}
