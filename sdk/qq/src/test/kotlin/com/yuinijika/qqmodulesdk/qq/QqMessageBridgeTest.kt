package com.yuinijika.qqmodulesdk.qq

import com.yuinijika.qqmodulesdk.api.qq.AccountChangedEvent
import com.yuinijika.qqmodulesdk.api.qq.AccountInfo
import com.yuinijika.qqmodulesdk.api.qq.ChatType
import com.yuinijika.qqmodulesdk.api.qq.MessageElement
import com.yuinijika.qqmodulesdk.api.qq.MessageReceivedEvent
import com.yuinijika.qqmodulesdk.api.qq.MessageSentEvent
import com.yuinijika.qqmodulesdk.event.EventBus
import com.yuinijika.qqmodulesdk.event.subscribe
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.test.FakeHookEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqMessageBridgeTest {
    private class HostTextElement(
        val content: String,
        val atType: Int = 0,
        val atNtUid: String = "",
        val atUid: Long = 0L,
    )

    private class HostPttElement(val filePath: String, val duration: Int)
    private class HostReplyElement(val msgId: Long)
    private class HostPicElement(val originImageUrl: String?, val sourcePath: String? = null)
    private class HostFileElement(val filePath: String, val fileName: String)
    private class HostElement(
        val elementType: Int,
        val textElement: HostTextElement? = null,
        val picElement: HostPicElement? = null,
        val fileElement: HostFileElement? = null,
        val pttElement: HostPttElement? = null,
        val replyElement: HostReplyElement? = null,
    )

    private class HostMsgRecord(
        val msgId: Long,
        val chatType: Int,
        val peerUin: String,
        val peerUid: String?,
        val senderUin: String,
        val senderUid: String?,
        val msgTime: Long,
        val elements: List<HostElement>,
    )

    private class ReceiveService {
        val calls = mutableListOf<Any>()
        fun onRecvMsg(records: ArrayList<Any>) {
            calls.add(records)
        }
    }

    private class SendService {
        fun onAddSendMsg(record: Any) = Unit
    }

    private class AccountSwitchTrigger {
        fun onAccountChanged() = Unit
    }

    private fun record(id: Long = 42L) = HostMsgRecord(
        msgId = id,
        chatType = 2,
        peerUin = "123456",
        peerUid = "group-uid",
        senderUin = "10001",
        senderUid = "user-uid",
        msgTime = 1700000000L,
        elements = listOf(
            HostElement(1, textElement = HostTextElement("hello ")),
            HostElement(2, picElement = HostPicElement("https://example.invalid/a.jpg", "/tmp/a.jpg")),
            HostElement(3, fileElement = HostFileElement("/tmp/a.apk", "a.apk")),
            HostElement(99),
        ),
    )

    @Test
    fun mapsAtVoiceAndReplyElements() {
        val raw = HostMsgRecord(
            msgId = 5L,
            chatType = 1,
            peerUin = "10002",
            peerUid = "friend-uid",
            senderUin = "10002",
            senderUid = "friend-uid",
            msgTime = 1700000001L,
            elements = listOf(
                HostElement(1, textElement = HostTextElement("@小明 ", atType = 2, atNtUid = "uid-at", atUid = 10086L)),
                HostElement(1, textElement = HostTextElement("看这里")),
                HostElement(4, pttElement = HostPttElement("/tmp/voice.silk", 2500)),
                HostElement(7, replyElement = HostReplyElement(88L)),
            ),
        )
        val message = QqMessageMapper.fromHostRecord(raw)!!
        assertEquals(4, message.elements.size)
        val at = message.elements[0] as MessageElement.At
        assertEquals("uid-at", at.targetUid)
        assertEquals("10086", at.targetUin)
        assertEquals("@小明 ", at.display)
        assertEquals(false, at.isAll)
        assertEquals("@小明 看这里", message.text)
        val voice = message.elements[2] as MessageElement.Voice
        assertEquals("/tmp/voice.silk", voice.path)
        assertEquals(2500, voice.durationMs)
        assertEquals(MessageElement.Reply(88L), message.elements[3])
    }

    @Test
    fun mapsHostRecordAndElements() {
        val raw = record()
        val message = QqMessageMapper.fromHostRecord(raw)
        assertNotNull(message)
        message!!
        assertEquals(42L, message.id)
        assertEquals(ChatType.GROUP, message.contact.chatType)
        assertEquals("123456", message.contact.peerUin)
        assertEquals("group-uid", message.contact.peerUid)
        assertEquals("10001", message.senderUin)
        assertEquals("user-uid", message.senderUid)
        assertEquals(1700000000L, message.timestampSec)
        assertEquals(raw, message.raw)
        assertEquals("hello ", message.text)
        assertEquals(
            listOf(
                MessageElement.Text("hello "),
                MessageElement.Image(url = "https://example.invalid/a.jpg", path = "/tmp/a.jpg"),
                MessageElement.File("/tmp/a.apk", "a.apk"),
            ),
            message.elements.take(3),
        )
        val other = message.elements.last() as MessageElement.Other
        assertEquals(99, other.type)
        assertNull(QqMessageMapper.fromHostRecord(null))
    }

    @Test
    fun receiveHookDispatchesNormalizedEvents() {
        val engine = FakeHookEngine()
        val bus = EventBus()
        val received = mutableListOf<MessageReceivedEvent>()
        bus.subscribe<MessageReceivedEvent> { received += it }
        val method = ReceiveService::class.java.getDeclaredMethod("onRecvMsg", ArrayList::class.java)
        val bridge = QqMessageEventBridge(HookScope(engine, "qq-events"), bus)
        bridge.installReceive(method)

        val service = ReceiveService()
        val records = arrayListOf<Any>(record(7L))
        engine.dispatch(method, service, arrayOf(records)) { null }

        assertEquals(1, received.size)
        assertEquals(7L, received.single().message.id)
        assertEquals("hello ", received.single().message.text)
    }

    @Test
    fun accountBridgeDispatchesAccountChangedEvent() {
        val engine = FakeHookEngine()
        val bus = EventBus()
        val events = mutableListOf<AccountChangedEvent>()
        bus.subscribe<AccountChangedEvent> { events += it }
        val method = AccountSwitchTrigger::class.java.getDeclaredMethod("onAccountChanged")
        QqAccountEventBridge(HookScope(engine, "qq-events"), bus) { AccountInfo("20001", nickname = "新账号") }
            .install(method)

        engine.dispatch(method, AccountSwitchTrigger(), emptyArray()) { null }
        assertEquals(1, events.size)
        assertEquals("20001", events.single().account?.uin)

        val failing = FakeHookEngine()
        QqAccountEventBridge(HookScope(failing, "qq-events"), bus) { throw IllegalStateException("not ready") }
            .install(method)
        failing.dispatch(method, AccountSwitchTrigger(), emptyArray()) { null }
        assertEquals(2, events.size)
        assertNull(events.last().account)
    }

    @Test
    fun sendHookDispatchesSentEventsAndAcceptsSingleRecord() {
        val engine = FakeHookEngine()
        val bus = EventBus()
        val sent = mutableListOf<MessageSentEvent>()
        bus.subscribe<MessageSentEvent> { sent += it }
        val method = SendService::class.java.getDeclaredMethod("onAddSendMsg", Any::class.java)
        val bridge = QqMessageEventBridge(HookScope(engine, "qq-events"), bus)
        bridge.installSend(method)

        engine.dispatch(method, SendService(), arrayOf(record(9L))) { null }
        assertEquals(1, sent.size)
        assertEquals(9L, sent.single().message.id)
        assertTrue(sent.single().message.elements.isNotEmpty())
    }
}
