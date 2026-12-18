package com.yuinijika.qqmodulesdk.event

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

/** Marker interface for events dispatched through [EventBus]. */
public interface Event

/** Event that a listener may cancel; cancelling stops delivery to remaining listeners. */
public interface CancellableEvent : Event {
    public val isCancelled: Boolean
    public fun cancel()
}

/** Convenience base class for cancellable events. */
public abstract class AbstractCancellableEvent : CancellableEvent {
    @Volatile
    private var cancelled: Boolean = false

    override val isCancelled: Boolean get() = cancelled

    override fun cancel() {
        cancelled = true
    }
}

/** Summary of one synchronous dispatch. */
public data class DispatchReport(
    public val delivered: Int,
    public val failed: Int,
    public val cancelled: Boolean,
)

/** Receives exceptions thrown by listeners; one failing listener never blocks the rest. */
public fun interface EventErrorHandler {
    public fun onError(event: Event, error: Throwable)
}

/**
 * Type-safe event bus with priority ordering, cancellation and listener isolation.
 *
 * Listeners are invoked in descending priority order, ties broken by registration
 * order. A subscription is matched when its declared type is assignable from the
 * dispatched event. Subscribe/unsubscribe during dispatch is safe: newly added
 * listeners start with the next dispatch and removed listeners are skipped if they
 * have not been invoked yet.
 */
public class EventBus(
    private val errorHandler: EventErrorHandler = EventErrorHandler { _, _ -> },
) {
    internal class Entry(
        val id: Long,
        val type: Class<*>,
        val priority: Int,
        @Volatile var listener: ((Any) -> Unit)?,
    )

    private val nextId = AtomicLong(1L)
    private val entries = CopyOnWriteArrayList<Entry>()

    public fun <T : Event> subscribe(type: Class<T>, priority: Int = 0, listener: (T) -> Unit): Subscription {
        val entry = Entry(nextId.getAndIncrement(), type, priority) { event ->
            @Suppress("UNCHECKED_CAST")
            listener(event as T)
        }
        entries.add(entry)
        return Subscription(this, entry)
    }

    public fun dispatch(event: Event): DispatchReport {
        val snapshot = entries
            .filter { it.listener != null && it.type.isInstance(event) }
            .sortedWith(compareByDescending<Entry> { it.priority }.thenBy { it.id })
        var delivered = 0
        var failed = 0
        for (entry in snapshot) {
            if (event is CancellableEvent && event.isCancelled) break
            val listener = entry.listener ?: continue
            try {
                listener(event)
                delivered++
            } catch (t: Throwable) {
                failed++
                runCatching { errorHandler.onError(event, t) }
            }
        }
        return DispatchReport(delivered, failed, event is CancellableEvent && event.isCancelled)
    }

    /** Dispatches [event] on [executor]. */
    public fun post(event: Event, executor: Executor) {
        executor.execute { dispatch(event) }
    }

    public fun listenerCount(): Int = entries.count { it.listener != null }

    public fun clear() {
        for (entry in entries) entry.listener = null
        entries.clear()
    }

    internal fun remove(subscription: Subscription) {
        val entry = subscription.entry
        entry.listener = null
        entries.remove(entry)
    }

    public class Subscription internal constructor(
        private val bus: EventBus,
        internal val entry: Entry,
    ) : AutoCloseable {
        public val isActive: Boolean get() = entry.listener != null

        override fun close() {
            bus.remove(this)
        }
    }
}

/** Reified convenience for [EventBus.subscribe]. */
public inline fun <reified T : Event> EventBus.subscribe(
    priority: Int = 0,
    noinline listener: (T) -> Unit,
): EventBus.Subscription = subscribe(T::class.java, priority, listener)
