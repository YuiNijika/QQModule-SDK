package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigStore
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe in-memory [ConfigStore]. Serves as the reference backend for tests
 * and as the fallback when a persistent backend is unavailable.
 */
public class InMemoryConfigStore(initial: Map<String, Any> = emptyMap()) : ConfigStore {
    private val values = ConcurrentHashMap<String, Any>()

    init {
        values.putAll(initial)
    }

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] as? Boolean ?: defaultValue

    override fun getInt(key: String, defaultValue: Int): Int = values[key] as? Int ?: defaultValue

    override fun getLong(key: String, defaultValue: Long): Long = values[key] as? Long ?: defaultValue

    override fun getString(key: String, defaultValue: String?): String? = values[key] as? String ?: defaultValue

    override fun putBoolean(key: String, value: Boolean) {
        values[key] = value
    }

    override fun putInt(key: String, value: Int) {
        values[key] = value
    }

    override fun putLong(key: String, value: Long) {
        values[key] = value
    }

    override fun putString(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }

    override fun keys(): Set<String> = values.keys.toSet()

    override fun snapshot(): Map<String, Any> = values.toMap()
}
