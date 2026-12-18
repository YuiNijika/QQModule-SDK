package com.yuinijika.qqmodulesdk.event

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class EventBusTest {
    private open class BaseEvent : Event
    private open class MessageEvent(val text: String) : BaseEvent()
    private class PrivateMessageEvent(text: String) : MessageEvent(text)

    private class CancelEvent : AbstractCancellableEvent()

    private fun directExecutor(): Executor = Executor { it.run() }

    @Test
    fun deliversInPriorityOrderThenRegistrationOrder() {
        val bus = EventBus()
        val order = mutableListOf<String>()
        bus.subscribe(MessageEvent::class.java, 0) { order += "a" }
        bus.subscribe(MessageEvent::class.java, 10) { order += "b" }
        bus.subscribe(MessageEvent::class.java, 0) { order += "c" }
        bus.subscribe(MessageEvent::class.java, -5) { order += "d" }

        val report = bus.dispatch(MessageEvent("hi"))
        assertEquals(listOf("b", "a", "c", "d"), order)
        assertEquals(4, report.delivered)
        assertEquals(0, report.failed)
    }

    @Test
    fun matchesSubtypesAndSupertypeSubscriptions() {
        val bus = EventBus()
        val seen = mutableListOf<String>()
        bus.subscribe(BaseEvent::class.java) { seen += "base" }
        bus.subscribe(PrivateMessageEvent::class.java) { seen += "private" }
        bus.dispatch(MessageEvent("x"))
        assertEquals(listOf("base"), seen)
        bus.dispatch(PrivateMessageEvent("y"))
        assertEquals(listOf("base", "base", "private"), seen)
    }

    @Test
    fun cancellationStopsRemainingListeners() {
        val bus = EventBus()
        val seen = mutableListOf<String>()
        bus.subscribe(CancelEvent::class.java, 10) { seen += "first"; it.cancel() }
        bus.subscribe(CancelEvent::class.java, 0) { seen += "second" }
        val event = CancelEvent()
        val report = bus.dispatch(event)
        assertEquals(listOf("first"), seen)
        assertTrue(event.isCancelled)
        assertTrue(report.cancelled)
        assertEquals(1, report.delivered)
    }

    @Test
    fun listenerFailureIsIsolatedAndReported() {
        val failures = mutableListOf<String>()
        val bus = EventBus { _, error -> failures += error.message.orEmpty() }
        val seen = mutableListOf<String>()
        bus.subscribe(MessageEvent::class.java, 10) { throw IllegalStateException("broken") }
        bus.subscribe(MessageEvent::class.java, 0) { seen += it.text }

        val report = bus.dispatch(MessageEvent("ok"))
        assertEquals(listOf("ok"), seen)
        assertEquals(1, report.failed)
        assertEquals(1, report.delivered)
        assertEquals(listOf("broken"), failures)
    }

    @Test
    fun unsubscribeDuringDispatchSkipsNotYetInvokedListeners() {
        val bus = EventBus()
        val seen = mutableListOf<String>()
        lateinit var second: EventBus.Subscription
        bus.subscribe(MessageEvent::class.java, 10) {
            seen += "first"
            second.close()
        }
        second = bus.subscribe(MessageEvent::class.java, 0) { seen += "second" }

        bus.dispatch(MessageEvent("x"))
        assertEquals(listOf("first"), seen)
        assertFalse(second.isActive)
        bus.dispatch(MessageEvent("x"))
        assertEquals(listOf("first", "first"), seen)
    }

    @Test
    fun subscribeDuringDispatchTakesEffectOnNextDispatch() {
        val bus = EventBus()
        val seen = mutableListOf<String>()
        bus.subscribe(MessageEvent::class.java, 10) {
            seen += "first"
            bus.subscribe(MessageEvent::class.java, 0) { seen += "late" }
        }
        bus.dispatch(MessageEvent("x"))
        assertEquals(listOf("first"), seen)
        bus.dispatch(MessageEvent("x"))
        assertTrue(seen.contains("late"))
    }

    @Test
    fun reifiedSubscriptionAndAsyncPostWork() {
        val bus = EventBus()
        var received: String? = null
        val subscription = bus.subscribe<MessageEvent> { received = it.text }
        bus.post(MessageEvent("async"), directExecutor())
        assertEquals("async", received)
        subscription.close()
        assertFalse(subscription.isActive)
        bus.post(MessageEvent("ignored"), directExecutor())
        assertEquals("async", received)
        assertEquals(0, bus.listenerCount())
    }
}
