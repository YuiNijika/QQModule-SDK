package com.yuinijika.qqmodulesdk.qq

import com.tencent.mobileqq.app.CardHandler
import com.tencent.mobileqq.app.QQAppInterface
import com.tencent.mobileqq.paiyipai.PaiYiPaiHandler
import com.tencent.mobileqq.data.troop.TroopInfo
import com.tencent.mobileqq.qroute.QRoute
import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.impl.KernelServiceImpl
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberFixture
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberListResult
import com.tencent.qqnt.kernel.nativeinterface.GroupMemberShutUpInfo
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import com.tencent.qqnt.kernelpublic.nativeinterface.JsonGrayElement
import com.tencent.qqnt.kernelpublic.nativeinterface.MemberRole as HostMemberRole
import com.tencent.qqnt.msg.api.IMsgUtilApi
import com.tencent.qqnt.ntrelation.friendsinfo.api.IFriendsInfoService
import com.tencent.qqnt.troop.ITroopListRepoApi
import com.tencent.relation.common.api.IRelationNTUinAndUidApi
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.MemberRole
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import org.json.JSONObject
import mqq.app.MobileQQ
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReflectiveQqHostGatewayTest {
    private val loader = ReflectiveQqHostGatewayTest::class.java.classLoader
    private lateinit var kernel: KernelServiceImpl
    private lateinit var app: QQAppInterface
    private lateinit var gateway: ReflectiveQqHostGateway

    @Before
    fun setUp() {
        QRoute.clear()
        kernel = KernelServiceImpl()
        val services = HashMap<Class<*>, Any>()
        services[IKernelService::class.java] = kernel
        app = QQAppInterface("10001", "小鼠", services)
        MobileQQ.setRuntimeForTest(app)
        gateway = ReflectiveQqHostGateway(loader)
        QRoute.register(
            IRelationNTUinAndUidApi::class.java,
            object : IRelationNTUinAndUidApi {
                override fun getUidFromUin(uin: String): String = "uid-$uin"
                override fun getUinFromUid(uid: String): String = "uin-$uid"
            },
        )
    }

    @After
    fun tearDown() {
        MobileQQ.setRuntimeForTest(null)
        QRoute.clear()
    }

    @Test
    fun readsCurrentAccountFromHostRuntime() {
        val account = gateway.currentAccount().getOrNull()
        assertEquals("10001", account?.uin)
        assertEquals("小鼠", account?.nickname)

        MobileQQ.setRuntimeForTest(null)
        val failure = gateway.currentAccount()
        assertEquals(ErrorCode.NOT_READY, failure.errorOrNull()?.code)
    }

    @Test
    fun convertsUinAndUidThroughRelationApi() {
        assertEquals("uid-10001", gateway.uidFromUin("10001").getOrNull())
        assertEquals("uin-uid-1", gateway.uinFromUid("uid-1").getOrNull())
    }

    @Test
    fun mapsTroopListFromQRoute() {
        QRoute.register(
            ITroopListRepoApi::class.java,
            object : ITroopListRepoApi {
                override fun getTroopListFromCache(): List<Any> = listOf(
                    TroopInfo("123", "测试群", "10001"),
                    TroopInfo("456", "另一个群"),
                )
            },
        )
        val groups = gateway.groups().getOrNull()
        assertEquals(2, groups?.size)
        assertEquals("123", groups?.get(0)?.groupUin)
        assertEquals("测试群", groups?.get(0)?.name)
        assertEquals("10001", groups?.get(0)?.ownerUin)
        assertEquals("456", groups?.get(1)?.groupUin)
        assertEquals("另一个群", groups?.get(1)?.name)
    }

    private class FriendEntry(val uin: String, val uid: String?, val nick: String?, val remark: String?)

    @Test
    fun listsFriendsFromFriendsService() {
        QRoute.register(
            IFriendsInfoService::class.java,
            object : IFriendsInfoService {
                override fun isFriend(uid: String, caller: String): Boolean = false
                override fun getAllFriend(caller: String): List<Any> = listOf(
                    FriendEntry("10001", "uid-1", "小鼠", "备注"),
                    FriendEntry("", "uid-2", "无uin", null),
                )
            },
        )
        val friends = gateway.friends().getOrNull()
        assertEquals(2, friends?.size)
        assertEquals("10001", friends?.get(0)?.uin)
        assertEquals("uid-1", friends?.get(0)?.uid)
        assertEquals("小鼠", friends?.get(0)?.nickname)
        assertEquals("备注", friends?.get(0)?.remark)
        assertEquals("uin-uid-2", friends?.get(1)?.uin)
        assertEquals("无uin", friends?.get(1)?.nickname)
    }

    @Test
    fun fetchesGroupMembersAndFiltersMutedMembers() {
        val nowSec = System.currentTimeMillis() / 1000L
        kernel.groupService.service.memberListProvider = { groupUin ->
            assertEquals(123L, groupUin)
            GroupMemberListResult(
                mapOf(
                    "uid-1" to GroupMemberFixture(10001L, "uid-1", "名片", "小鼠", "OWNER", 0L),
                    "uid-2" to GroupMemberFixture(10002L, "uid-2", "", "成员", "ADMIN", nowSec + 600L),
                    "uid-3" to GroupMemberFixture(10003L, "uid-3", "", "过期", "MEMBER", nowSec - 10L),
                ),
            )
        }
        var fetched: List<GroupMemberInfo>? = null
        gateway.fetchGroupMembers("123") { result -> fetched = result.getOrNull() }
        assertEquals(3, fetched?.size)
        val owner = fetched!![0]
        assertEquals("10001", owner.uin)
        assertEquals("uid-1", owner.uid)
        assertEquals("名片", owner.card)
        assertEquals("小鼠", owner.nickname)
        assertEquals(MemberRole.OWNER, owner.role)
        assertEquals(0L, owner.shutUpEndTimeSec)
        assertEquals(MemberRole.ADMIN, fetched!![1].role)
        assertEquals(nowSec + 600L, fetched!![1].shutUpEndTimeSec)

        val services = QqServiceLocator(gateway)
        var muted: List<GroupMemberInfo>? = null
        services.groups.mutedMembers("123") { result -> muted = result.getOrNull() }
        assertEquals(listOf("10002"), muted?.map { it.uin })

        var blankError: com.yuinijika.qqmodulesdk.api.ErrorCode? = null
        services.groups.members("  ") { result -> blankError = result.errorOrNull()?.code }
        assertEquals(com.yuinijika.qqmodulesdk.api.ErrorCode.INVALID_ARGUMENT, blankError)
    }

    @Test
    fun moderatesGroupMembersThroughKernelGroupService() {
        assertTrue(gateway.setMemberShutUp("123", "10001", 600).isSuccess)
        val shutUp = kernel.groupService.service.memberShutUpCalls.single()
        assertEquals(123L, shutUp.first)
        val info = shutUp.second.single() as GroupMemberShutUpInfo
        assertEquals("uid-10001", info.uid)
        assertEquals(600, info.timeStamp)
        assertTrue(shutUp.third is IOperateCallback)

        assertTrue(gateway.setMemberAdmin("123", "10001", true).isSuccess)
        assertTrue(gateway.setMemberAdmin("123", "10001", false).isSuccess)
        assertEquals(
            listOf(HostMemberRole.ADMIN, HostMemberRole.MEMBER),
            kernel.groupService.service.roleCalls.map { it.role },
        )
        assertEquals("uid-10001", kernel.groupService.service.roleCalls.first().uid)

        assertTrue(gateway.kickMember("123", "10001", true).isSuccess)
        val kick = kernel.groupService.service.kickCalls.single()
        assertEquals(123L, kick.groupUin)
        assertEquals(listOf("uid-10001"), kick.uids)
        assertEquals(true, kick.block)
        assertTrue(kick.callback is IOperateCallback)

        assertTrue(gateway.setMemberCard("123", "10001", "新名片").isSuccess)
        assertEquals(Triple(123L, "uid-10001", "新名片"), kernel.groupService.service.cardCalls.single())
    }

    @Test
    fun pokesAndLikesThroughBusinessHandlers() {
        val pokeHandler = PaiYiPaiHandler()
        val cardHandler = CardHandler()
        app.handlers[PaiYiPaiHandler::class.java.name] = pokeHandler
        app.handlers[CardHandler::class.java.name] = cardHandler

        val groupContact = ContactRef(ChatType.GROUP, "123", "group-uid")
        assertTrue(gateway.poke(groupContact, "10002").isSuccess)
        assertEquals(listOf("10002", "123", 2, 1), pokeHandler.calls.single())

        assertTrue(gateway.like("10002", 5).isSuccess)
        val call = cardHandler.zanCalls.single()
        assertEquals(10001L, call[0])
        assertEquals(10002L, call[1])
        assertTrue(
            (call[2] as ByteArray).contentEquals(byteArrayOf(12, 24, 0, 1, 6, 1, 49, 22, 1, 53)),
        )
        assertEquals(5, call[3])
        assertEquals(5, call[4])
        assertEquals(0, call[5])
    }

    @Test
    fun checksFriendThroughFriendsService() {
        QRoute.register(
            IFriendsInfoService::class.java,
            object : IFriendsInfoService {
                override fun isFriend(uid: String, caller: String): Boolean = uid == "uid-10001" && caller.isEmpty()
            },
        )
        assertEquals(true, gateway.isFriend("10001").getOrNull())
        assertEquals(false, gateway.isFriend("9999").getOrNull())
    }

    @Test
    fun recallsMessageThroughKernelMessageService() {
        val contact = ContactRef(ChatType.GROUP, "123", "group-uid", "guild-1")
        assertTrue(gateway.recall(contact, 88L).isSuccess)

        val call = kernel.msgService.service.recallCalls.single()
        val hostContact = call.first as Contact
        assertEquals(2, hostContact.chatType)
        assertEquals("group-uid", hostContact.peerUid)
        assertEquals("guild-1", hostContact.guildId)
        assertEquals(listOf(88L), call.second)
        assertTrue(call.third is IOperateCallback)
    }

    @Test
    fun mutesGroupThroughKernelGroupService() {
        assertTrue(gateway.setGroupShutUpAll("123", true).isSuccess)
        val call = kernel.groupService.service.shutUpCalls.single()
        assertEquals(123L, call.first)
        assertEquals(true, call.second)
        assertTrue(call.third is IOperateCallback)
    }

    private class FakeMsgUtil : IMsgUtilApi {
        val created = mutableListOf<String>()
        override fun createTextElement(text: String): Any = "text:$text".also { created += it }
        override fun createAtTextElement(text: String, uid: String, atType: Int): Any =
            "at:$text:$uid:$atType".also { created += it }
        override fun createPicElement(path: String, isOriginal: Boolean, picType: Int): Any =
            "pic:$path:$isOriginal:$picType".also { created += it }
        override fun createPttElement(path: String, durationMs: Int, waveAmplitudes: ArrayList<Byte>): Any =
            "ptt:$path:$durationMs:${waveAmplitudes.size}".also { created += it }
        override fun createVideoElement(path: String): Any = "video:$path".also { created += it }
        override fun createFileElement(path: String): Any = "file:$path".also { created += it }
        override fun createReplyElement(msgId: Long): Any = "reply:$msgId".also { created += it }
        override fun createArkElement(data: Any): Any =
            "ark:${(data as? JSONObject)?.raw}".also { created += it }
    }

    @Test
    fun sendsTextThroughMsgUtilAndKernelMessageService() {
        val msgUtil = FakeMsgUtil()
        QRoute.register(IMsgUtilApi::class.java, msgUtil)
        val contact = ContactRef(ChatType.FRIEND, "10002", "friend-uid", "guild-2")
        assertTrue(gateway.send(contact, listOf(MessageElement.Text("hello"), MessageElement.Text(" world"))).isSuccess)

        val call = kernel.msgService.service.sendCalls.single()
        assertEquals(9001L, call.msgId)
        val hostContact = call.contact as Contact
        assertEquals(1, hostContact.chatType)
        assertEquals("friend-uid", hostContact.peerUid)
        assertEquals(listOf("text:hello", "text: world"), call.elements)
        assertTrue(call.attributes.isEmpty())
        assertTrue(call.callback is IOperateCallback)
        assertEquals(listOf("text:hello", "text: world"), msgUtil.created)
    }

    @Test
    fun sendsRichElementsThroughHostBuilders() {
        val msgUtil = FakeMsgUtil()
        QRoute.register(IMsgUtilApi::class.java, msgUtil)
        val contact = ContactRef(ChatType.GROUP, "123", "group-uid")
        val elements = listOf(
            MessageElement.At(targetUin = "10086", targetUid = "uid-1", display = "@小明"),
            MessageElement.At(isAll = true),
            MessageElement.Image(path = "/tmp/a.jpg"),
            MessageElement.Voice(path = "/tmp/a.silk", durationMs = 2000),
            MessageElement.Video("/tmp/v.mp4"),
            MessageElement.File("/tmp/f.txt"),
            MessageElement.Reply(77L),
            MessageElement.Card("{\"app\":\"demo\"}"),
        )
        assertTrue(gateway.send(contact, elements).isSuccess)

        val call = kernel.msgService.service.sendCalls.single()
        assertEquals(
            listOf(
                "at:@小明:uid-1:2",
                "at:@全体成员:0:1",
                "pic:/tmp/a.jpg:true:0",
                "ptt:/tmp/a.silk:2000:50",
                "video:/tmp/v.mp4",
                "file:/tmp/f.txt",
                "reply:77",
                "ark:{\"app\":\"demo\"}",
            ),
            call.elements,
        )
    }

    @Test
    fun sendsGrayTipThroughKernelMessageService() {
        val contact = ContactRef(ChatType.FRIEND, "10002", "friend-uid")
        assertTrue(gateway.sendGrayTip(contact, "{\"tips\":\"hi\"}", 99L).isSuccess)
        val call = kernel.msgService.service.grayTipCalls.single()
        val element = call.element as JsonGrayElement
        assertEquals(99L, element.busiId)
        assertEquals("{\"tips\":\"hi\"}", element.json)
        assertEquals(true, call.push)
        assertEquals(true, call.add)
        assertTrue(call.callback is IOperateCallback)
    }

    @Test
    fun nonTextOrMissingMsgUtilIsReportedExplicitly() {
        val contact = ContactRef(ChatType.FRIEND, "10002")
        val image = gateway.send(contact, listOf(MessageElement.Image(url = "https://example.invalid/a.jpg")))
        assertEquals(ErrorCode.UNSUPPORTED, image.errorOrNull()?.code)

        val missing = gateway.send(contact, listOf(MessageElement.Text("hi")))
        assertEquals(ErrorCode.UNSUPPORTED, missing.errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, gateway.send(contact, emptyList()).errorOrNull()?.code)
    }
}
