package com.yuinijika.qqmodulesdk.core

/** Phase in which an attributed error happened. */
public enum class ErrorPhase {
    HOOK_BEFORE,
    HOOK_AFTER,
    HOOK_REPLACE,
    FEATURE_INSTALL,
    SERVICE_CALL,
    CONFIG,
    OTHER,
}

/** One attributed failure record. */
public data class ErrorRecord(
    public val ownerKey: String,
    public val phase: ErrorPhase,
    public val message: String,
    public val error: Throwable? = null,
    public val timestampMillis: Long = System.currentTimeMillis(),
)

/**
 * Bounded, thread-safe error attribution store. Each feature or service reports
 * under its own key so diagnostics can point at the owner instead of a global log.
 */
public class ErrorStore(
    private val capacityPerOwner: Int = DEFAULT_CAPACITY,
    private val onRecord: ((ErrorRecord) -> Unit)? = null,
) {
    private val lock = Any()
    private val byOwner = HashMap<String, ArrayDeque<ErrorRecord>>()

    public fun report(
        ownerKey: String,
        phase: ErrorPhase,
        message: String,
        error: Throwable? = null,
    ): ErrorRecord {
        val record = ErrorRecord(ownerKey, phase, message, error, System.currentTimeMillis())
        synchronized(lock) {
            val queue = byOwner.getOrPut(ownerKey) { ArrayDeque() }
            queue.addLast(record)
            while (queue.size > capacityPerOwner) queue.removeFirst()
        }
        runCatching { onRecord?.invoke(record) }
        return record
    }

    public fun records(ownerKey: String): List<ErrorRecord> = synchronized(lock) {
        byOwner[ownerKey]?.toList() ?: emptyList()
    }

    public fun allRecords(): List<ErrorRecord> = synchronized(lock) {
        byOwner.values.flatten()
    }

    public fun owners(): Set<String> = synchronized(lock) { byOwner.keys.toSet() }

    public fun clear() {
        synchronized(lock) { byOwner.clear() }
    }

    public companion object {
        public const val DEFAULT_CAPACITY: Int = 20
    }
}
