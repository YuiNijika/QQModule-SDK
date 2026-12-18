package com.yuinijika.qqmodulesdk.api

/** Logical isolation scope of a configuration store. */
public enum class ConfigScope {
    GLOBAL,
    ACCOUNT,
    MODULE,
}

/**
 * Typed key-value configuration backend. Implementations are responsible for
 * thread safety and, where applicable, cross-process consistency.
 */
public interface ConfigStore {
    public fun contains(key: String): Boolean

    public fun getBoolean(key: String, defaultValue: Boolean = false): Boolean
    public fun getInt(key: String, defaultValue: Int = 0): Int
    public fun getLong(key: String, defaultValue: Long = 0L): Long
    public fun getString(key: String, defaultValue: String? = null): String?

    public fun putBoolean(key: String, value: Boolean)
    public fun putInt(key: String, value: Int)
    public fun putLong(key: String, value: Long)
    public fun putString(key: String, value: String)

    public fun remove(key: String)

    public fun keys(): Set<String>
    public fun snapshot(): Map<String, Any>
}
