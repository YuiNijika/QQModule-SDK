package com.yuinijika.qqmodulesdk.core

/** Reason the first-frame gate reached a decision. */
public enum class FirstFrameReason {
    FRAME_COMMITTED,
    DRAW_COMPLETED,
    TIMEOUT,
    UNAVAILABLE,
}

/** Immutable record of how and when the gate completed. */
public data class FirstFrameCompletion(
    public val reason: FirstFrameReason,
    public val timestampNanos: Long,
)

/**
 * Ensures the first-frame signal completes exactly once. Frame callbacks, draw
 * listeners and timeout fallbacks may race, so only the first completion wins and
 * later ones are ignored.
 */
public class FirstFrameGate {
    private val lock = Any()
    private var state: FirstFrameCompletion? = null

    /** Returns `true` if this call completed the gate, `false` if already completed. */
    public fun complete(reason: FirstFrameReason, timestampNanos: Long = System.nanoTime()): Boolean {
        synchronized(lock) {
            if (state != null) return false
            state = FirstFrameCompletion(reason, timestampNanos)
            return true
        }
    }

    public val isCompleted: Boolean get() = synchronized(lock) { state != null }

    public val completion: FirstFrameCompletion? get() = synchronized(lock) { state }

    public fun reset() {
        synchronized(lock) { state = null }
    }
}
