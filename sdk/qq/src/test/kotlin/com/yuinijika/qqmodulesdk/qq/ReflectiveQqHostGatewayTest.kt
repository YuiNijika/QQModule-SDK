package com.yuinijika.qqmodulesdk.qq

import com.tencent.mobileqq.app.QQAppInterface
import com.tencent.mobileqq.data.troop.TroopInfo
import com.tencent.mobileqq.qroute.QRoute
import com.tencent.qqnt.kernel.api.IKernelService
import com.tencent.qqnt.kernel.impl.KernelServiceImpl
import com.tencent.qqnt.kernel.nativeinterface.IOperateCallback
import com.tencent.qqnt.kernelpublic.nativeinterface.Contact
import com.tencent.qqnt.ntrelation.friendsinfo.api.IFriendsInfoService
import com.tencent.qqnt.troop.ITroopListRepoApi
import com.tencent.relation.common.api.IRelationNTUinAndUidApi
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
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

    @Test
    fun unsupportedOperationsFailExplicitly() {
        val send = gateway.send(ContactRef(ChatType.FRIEND, "10002"), emptyList())
        assertEquals(ErrorCode.UNSUPPORTED, send.errorOrNull()?.code)
    }
}
