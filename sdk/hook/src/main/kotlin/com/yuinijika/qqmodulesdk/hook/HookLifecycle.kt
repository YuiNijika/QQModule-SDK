package com.yuinijika.qqmodulesdk.hook

import java.util.concurrent.ConcurrentHashMap

/**
 * Multiplexes many callbacks over a single underlying hook per target key.
 *
 * For each key the first registration creates a payload via [createPayload] and
 * installs it via [install]. Further registrations reuse the same slot and only
 * rebuild the immutable callback snapshot (ordered by [order]). When the last
 * callback is removed the slot is uninstalled through [uninstall].
 *
 * Registration and removal are serialized; dispatch reads the volatile callback
 * snapshot and never blocks on the registry lock.
 */
public class HookLifecycle<K : Any, C : Any, P : Any>(
    private val createPayload: (K) -> P,
    private val install: (Slot<K, C, P>) -> Boolean,
    private val uninstall: (Slot<K, C, P>) -> Boolean,
    private val order: Comparator<C>,
) {
    public class Slot<K : Any, C : Any, P : Any> internal constructor(
        public val id: Long,
        public val key: K,
        public val payload: P,
        callbacks: List<C>,
    ) {
        @Volatile
        public var callbacks: List<C> = callbacks
            internal set
    }

    private val lock = Any()
    private val live = HashMap<K, Slot<K, C, P>>()
    private val lookup = ConcurrentHashMap<Long, Slot<K, C, P>>()
    private var nextId: Long = 1L

    /**
     * Registers [callback] for [key]. Returns an idempotent [Unhook], or `null` when
     * the engine refused to install the underlying hook.
     */
    public fun register(key: K, callback: C): Unhook? {
        synchronized(lock) {
            val existing = live[key]
            if (existing != null) {
                existing.callbacks = (existing.callbacks + callback).sortedWith(order)
                return Unhook { detach(existing, callback) }
            }
            val id = nextId++
            val slot = Slot(id, key, createPayload(key), listOf(callback).sortedWith(order))
            live[key] = slot
            lookup[id] = slot
            val installed = try {
                install(slot)
            } catch (t: Throwable) {
                live.remove(key)
                lookup.remove(id)
                throw t
            }
            if (!installed) {
                live.remove(key)
                lookup.remove(id)
                return null
            }
            return Unhook { detach(slot, callback) }
        }
    }

    private fun detach(slot: Slot<K, C, P>, callback: C) {
        synchronized(lock) {
            if (live[slot.key] !== slot) return
            if (slot.callbacks.none { it === callback }) return
            val remaining = slot.callbacks.filterNot { it === callback }
            slot.callbacks = remaining
            if (remaining.isEmpty() && uninstall(slot)) {
                live.remove(slot.key)
                lookup.remove(slot.id)
            }
        }
    }

    /** Current immutable callback snapshot for [key], or an empty list. */
    public fun callbacks(key: K): List<C> {
        synchronized(lock) {
            return live[key]?.callbacks ?: emptyList()
        }
    }

    public fun slot(key: K): Slot<K, C, P>? = synchronized(lock) { live[key] }

    public fun slotById(id: Long): Slot<K, C, P>? = lookup[id]

    public fun activeCount(): Int = synchronized(lock) { live.size }

    public fun activeSlots(): List<Slot<K, C, P>> = synchronized(lock) { live.values.toList() }

    /** Best-effort removal of every live slot; returns the number of uninstalled slots. */
    public fun uninstallAll(): Int {
        synchronized(lock) {
            var removed = 0
            for (slot in live.values.toList()) {
                if (uninstall(slot)) removed++
            }
            live.clear()
            lookup.clear()
            return removed
        }
    }
}
