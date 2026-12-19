package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.ContactRef
import com.yuinijika.qqmodulesdk.api.qq.FriendInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupInfo
import com.yuinijika.qqmodulesdk.api.qq.GroupMemberInfo
import com.yuinijika.qqmodulesdk.api.qq.MemberRole
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.api.qq.isGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QqServiceLocatorTest {
    private class FakeGateway : QqHostGateway {
        var accountResult: SdkResult<AccountInfo> = SdkResult.ok(AccountInfo("10001", nickname = "小鼠"))
        var friendResult: SdkResult<Boolean> = SdkResult.ok(true)
        var uidResult: SdkResult<String> = SdkResult.ok("uid-1")
        var uinResult: SdkResult<String> = SdkResult.ok("10001")
        var groupsResult: SdkResult<List<GroupInfo>> = SdkResult.ok(listOf(GroupInfo("123", "测试群", "10001")))
        var sendResult: SdkResult<Unit> = SdkResult.ok(Unit)
        var recallResult: SdkResult<Unit> = SdkResult.ok(Unit)
        var shutUpResult: SdkResult<Unit> = SdkResult.ok(Unit)
        var grayTipResult: SdkResult<Unit> = SdkResult.ok(Unit)
        var friendsResult: SdkResult<List<FriendInfo>> = SdkResult.ok(listOf(FriendInfo("10001", nickname = "小鼠")))
        var moderationResult: SdkResult<Unit> = SdkResult.ok(Unit)
        var membersResult: List<GroupMemberInfo> = emptyList()
        var interactionResult: SdkResult<Unit> = SdkResult.ok(Unit)
        val interactionCalls = mutableListOf<String>()
        var throwOnSend: Throwable? = null
        var lastGrayTip: Triple<ContactRef, String, Long>? = null
        val moderationCalls = mutableListOf<String>()

        val calls = mutableListOf<String>()
        var lastUid: String? = null
        var lastContact: ContactRef? = null
        var lastElements: List<MessageElement> = emptyList()
        var lastRecallId: Long = -1
        var lastShutUp: Pair<String, Boolean>? = null

        override fun currentAccount(): SdkResult<AccountInfo> {
            calls += "currentAccount"
            return accountResult
        }

        override fun isFriend(uin: String): SdkResult<Boolean> {
            calls += "isFriend:$uin"
            return friendResult
        }

        override fun uidFromUin(uin: String): SdkResult<String> {
            calls += "uidFromUin:$uin"
            lastUid = uin
            return uidResult
        }

        override fun uinFromUid(uid: String): SdkResult<String> {
            calls += "uinFromUid:$uid"
            return uinResult
        }

        override fun groups(): SdkResult<List<GroupInfo>> {
            calls += "groups"
            return groupsResult
        }

        override fun send(contact: ContactRef, elements: List<MessageElement>): SdkResult<Unit> {
            calls += "send"
            lastContact = contact
            lastElements = elements
            throwOnSend?.let { throw it }
            return sendResult
        }

        override fun recall(contact: ContactRef, messageId: Long): SdkResult<Unit> {
            calls += "recall"
            lastRecallId = messageId
            return recallResult
        }

        override fun setGroupShutUpAll(groupUin: String, enable: Boolean): SdkResult<Unit> {
            calls += "setGroupShutUpAll"
            lastShutUp = groupUin to enable
            return shutUpResult
        }

        override fun sendGrayTip(contact: ContactRef, json: String, businessId: Long): SdkResult<Unit> {
            calls += "sendGrayTip"
            lastGrayTip = Triple(contact, json, businessId)
            return grayTipResult
        }

        override fun friends(): SdkResult<List<FriendInfo>> {
            calls += "friends"
            return friendsResult
        }

        override fun setMemberShutUp(groupUin: String, uin: String, seconds: Int): SdkResult<Unit> {
            moderationCalls += "shutUp:$groupUin:$uin:$seconds"
            return moderationResult
        }

        override fun kickMember(groupUin: String, uin: String, block: Boolean): SdkResult<Unit> {
            moderationCalls += "kick:$groupUin:$uin:$block"
            return moderationResult
        }

        override fun setMemberAdmin(groupUin: String, uin: String, admin: Boolean): SdkResult<Unit> {
            moderationCalls += "admin:$groupUin:$uin:$admin"
            return moderationResult
        }

        override fun setMemberCard(groupUin: String, uin: String, card: String): SdkResult<Unit> {
            moderationCalls += "card:$groupUin:$uin:$card"
            return moderationResult
        }

        override fun fetchGroupMembers(groupUin: String, callback: com.yuinijika.qqmodulesdk.api.SdkCallback<List<GroupMemberInfo>>) {
            calls += "fetchGroupMembers:$groupUin"
            callback.onResult(SdkResult.ok(membersResult))
        }

        override fun poke(contact: ContactRef, targetUin: String): SdkResult<Unit> {
            interactionCalls += "poke:${contact.peerUin}:$targetUin"
            return interactionResult
        }

        override fun like(uin: String, count: Int): SdkResult<Unit> {
            interactionCalls += "like:$uin:$count"
            return interactionResult
        }
    }

    private val gateway = FakeGateway()
    private val services = QqServiceLocator(gateway)
    private val groupContact = ContactRef(ChatType.GROUP, "12345")

    @Test
    fun accountServiceExposesLoginState() {
        assertEquals("10001", services.account.current().getOrNull()?.uin)
        assertTrue(services.account.isLoggedIn())

        gateway.accountResult = SdkResult.Failure(ErrorCode.NOT_READY, "no account")
        assertFalse(services.account.isLoggedIn())
        assertEquals(ErrorCode.NOT_READY, services.account.current().errorOrNull()?.code)
    }

    @Test
    fun contactServiceValidatesInputsAndTrims() {
        assertTrue(services.contacts.isFriend(" 10001 ").getOrNull() == true)
        assertEquals("isFriend:10001", gateway.calls.last())

        services.contacts.uidFromUin(" 10001 ")
        assertEquals("10001", gateway.lastUid)
        assertEquals("uid-1", services.contacts.uidFromUin("10001").getOrNull())
        assertEquals("10001", services.contacts.uinFromUid("uid-1").getOrNull())

        val blank = services.contacts.uidFromUin("   ")
        assertEquals(ErrorCode.INVALID_ARGUMENT, blank.errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.contacts.uinFromUid("").errorOrNull()?.code)
    }

    @Test
    fun groupServiceMapsGroupsAndValidatesShutUp() {
        assertEquals(listOf(GroupInfo("123", "测试群", "10001")), services.groups.groups().getOrNull())
        assertTrue(services.groups.setShutUpAll(" 12345 ", true).isSuccess)
        assertEquals("12345" to true, gateway.lastShutUp)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.setShutUpAll("", false).errorOrNull()?.code)
    }

    @Test
    fun messageServiceConvertsTextAndValidates() {
        assertTrue(services.messages.sendText(groupContact, "hello").isSuccess)
        assertEquals(groupContact, gateway.lastContact)
        assertEquals(listOf(MessageElement.Text("hello")), gateway.lastElements)

        val empty = services.messages.send(groupContact, emptyList())
        assertEquals(ErrorCode.INVALID_ARGUMENT, empty.errorOrNull()?.code)

        val badContact = ContactRef(ChatType.UNKNOWN, "")
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.messages.sendText(badContact, "hi").errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.messages.recall(groupContact, -1L).errorOrNull()?.code)

        assertTrue(services.messages.recall(groupContact, 99L).isSuccess)
        assertEquals(99L, gateway.lastRecallId)
    }

    @Test
    fun contactFriendsAndGroupModerationValidateAndForward() {
        assertEquals(listOf(FriendInfo("10001", nickname = "小鼠")), services.contacts.friends().getOrNull())

        assertTrue(services.groups.setMemberShutUp(" 123 ", " 10001 ", 600).isSuccess)
        assertTrue(services.groups.kickMember("123", "10001", true).isSuccess)
        assertTrue(services.groups.setMemberAdmin("123", "10001", false).isSuccess)
        assertTrue(services.groups.setMemberCard("123", "10001", "名片").isSuccess)
        assertEquals(
            listOf("shutUp:123:10001:600", "kick:123:10001:true", "admin:123:10001:false", "card:123:10001:名片"),
            gateway.moderationCalls,
        )
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.setMemberShutUp("123", "10001", -1).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.setMemberShutUp("", "10001", 1).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.kickMember("123", " ", false).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.setMemberAdmin("", "1", true).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.groups.setMemberCard("123", "", "x").errorOrNull()?.code)
    }

    @Test
    fun groupMembersAreFetchedAndMutedFilteredByExpiry() {
        val nowSec = System.currentTimeMillis() / 1000L
        gateway.membersResult = listOf(
            GroupMemberInfo("10001", role = MemberRole.OWNER),
            GroupMemberInfo("10002", role = MemberRole.MEMBER, shutUpEndTimeSec = nowSec + 300L),
            GroupMemberInfo("10003", role = MemberRole.MEMBER, shutUpEndTimeSec = nowSec - 5L),
        )
        var members: List<GroupMemberInfo>? = null
        services.groups.members(" 123 ") { members = it.getOrNull() }
        assertEquals(3, members?.size)
        assertEquals("fetchGroupMembers:123", gateway.calls.last())

        var muted: List<GroupMemberInfo>? = null
        services.groups.mutedMembers("123") { muted = it.getOrNull() }
        assertEquals(listOf("10002"), muted?.map { it.uin })

        var blankCode: ErrorCode? = null
        services.groups.members(" ") { blankCode = it.errorOrNull()?.code }
        assertEquals(ErrorCode.INVALID_ARGUMENT, blankCode)
        var mutedBlank: ErrorCode? = null
        services.groups.mutedMembers("") { mutedBlank = it.errorOrNull()?.code }
        assertEquals(ErrorCode.INVALID_ARGUMENT, mutedBlank)
    }

    @Test
    fun chatUiServiceValidatesAndForwardsGrayTip() {
        assertTrue(services.chatUi.sendGrayTip(groupContact, "{\"tips\":1}", 9L).isSuccess)
        assertEquals(Triple(groupContact, "{\"tips\":1}", 9L), gateway.lastGrayTip)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.chatUi.sendGrayTip(groupContact, " ", 9L).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.chatUi.sendGrayTip(groupContact, "{}", -1L).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.chatUi.sendGrayTip(ContactRef(ChatType.UNKNOWN, ""), "{}", 1L).errorOrNull()?.code)
    }

    @Test
    fun messageServiceConvenienceBuilders() {
        assertTrue(services.messages.sendImage(groupContact, "/tmp/a.jpg", "sum").isSuccess)
        assertEquals(listOf(MessageElement.Image(path = "/tmp/a.jpg", summary = "sum")), gateway.lastElements)

        assertTrue(services.messages.sendVoice(groupContact, "/tmp/a.silk", 2000).isSuccess)
        assertEquals(listOf(MessageElement.Voice("/tmp/a.silk", 2000)), gateway.lastElements)

        assertTrue(services.messages.sendVideo(groupContact, "/tmp/v.mp4").isSuccess)
        assertEquals(listOf(MessageElement.Video("/tmp/v.mp4")), gateway.lastElements)

        assertTrue(services.messages.sendFile(groupContact, "/tmp/f.txt", "f.txt").isSuccess)
        assertEquals(listOf(MessageElement.File("/tmp/f.txt", "f.txt")), gateway.lastElements)

        assertTrue(services.messages.sendCard(groupContact, "{\"app\":1}").isSuccess)
        assertEquals(listOf(MessageElement.Card("{\"app\":1}")), gateway.lastElements)

        assertTrue(services.messages.sendReplyText(groupContact, 77L, "hi").isSuccess)
        assertEquals(listOf(MessageElement.Reply(77L), MessageElement.Text("hi")), gateway.lastElements)

        assertTrue(services.messages.sendAt(groupContact, "10086", "hello").isSuccess)
        assertEquals(
            listOf(MessageElement.At(targetUin = "10086", display = "@10086"), MessageElement.Text(" hello")),
            gateway.lastElements,
        )
        assertTrue(services.messages.sendAt(groupContact, "").isSuccess)
        assertEquals(
            listOf(MessageElement.At(display = "@全体成员", isAll = true)),
            gateway.lastElements,
        )

        assertTrue(services.groups.unmuteMember("123", "10001").isSuccess)
        assertEquals("shutUp:123:10001:0", gateway.moderationCalls.last())
        assertTrue(groupContact.isGroup)
    }

    @Test
    fun interactionServiceValidatesAndForwards() {
        assertTrue(services.interaction.poke(groupContact, " 10086 ").isSuccess)
        assertTrue(services.interaction.like(" 10001 ", 3).isSuccess)
        assertEquals(listOf("poke:12345:10086", "like:10001:3"), gateway.interactionCalls)

        assertEquals(ErrorCode.INVALID_ARGUMENT, services.interaction.poke(groupContact, " ").errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.interaction.poke(ContactRef(ChatType.UNKNOWN, ""), "1").errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.interaction.like("", 1).errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, services.interaction.like("10001", 0).errorOrNull()?.code)

        gateway.interactionResult = SdkResult.Failure(ErrorCode.CAPABILITY_MISSING, "no handler")
        assertEquals(ErrorCode.CAPABILITY_MISSING, services.interaction.like("10001", 1).errorOrNull()?.code)
    }

    @Test
    fun gatewayFailuresAndExceptionsAreNormalized() {
        gateway.sendResult = SdkResult.Failure(ErrorCode.CAPABILITY_MISSING, "no service")
        val failure = services.messages.sendText(groupContact, "x")
        assertEquals(ErrorCode.CAPABILITY_MISSING, failure.errorOrNull()?.code)

        gateway.throwOnSend = IllegalStateException("host exploded")
        val thrown = services.messages.sendText(groupContact, "x")
        val error = thrown.errorOrNull()
        assertEquals(ErrorCode.INTERNAL, error?.code)
        assertTrue(error?.message.orEmpty().contains("messages.send failed"))
        assertEquals("host exploded", error?.cause?.message)
    }
}
