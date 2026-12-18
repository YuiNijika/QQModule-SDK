package com.yuinijika.qqmodulesdk.api

/** Marker interface for events dispatched through the SDK event bus. */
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
