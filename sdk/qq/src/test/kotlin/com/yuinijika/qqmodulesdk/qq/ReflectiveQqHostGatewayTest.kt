package com.yuinijika.qqmodulesdk.qq

import com.tencent.mobileqq.app.QQAppInterface
import com.tencent.mobileqq.data.troop.TroopInfo
import com.tencent.mobileqq.qroute.QRoute
import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.impl.KernelServiceImpl
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import com.tencent.qqnt.kernelpublic.nativeinterface.JsonGrayElement
import com.tencent.qqnt.msg.api.IMsgUtilApi
import com.tencent.qqnt.ntrelation.friendsinfo.api.IFriendsInfoService
import com.tencent.qqnt.troop.ITroopListRepoApi
import com.tencent.relation.common.api.IRelationNTUinAndUidApi
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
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
    private lateinit var gateway: ReflectiveQqHostGateway

    @Before
    fun setUp() {
        QRoute.clear()
        kernel = KernelServiceImpl()
        val services = HashMap<Class<*>, Any>()
        services[IKernelService::class.java] = kernel
        MobileQQ.setRuntimeForTest(QQAppInterface("10001", "小鼠", services))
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
