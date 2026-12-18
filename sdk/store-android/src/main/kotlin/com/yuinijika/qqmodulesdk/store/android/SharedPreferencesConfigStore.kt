package com.yuinijika.qqmodulesdk.store.android

import android.content.SharedPreferences
import com.yuinijika.qqmodulesdk.api.ConfigStore

/** [ConfigStore] backed by a [SharedPreferences] file. */
public class SharedPreferencesConfigStore(
    private val preferences: SharedPreferences,
) : ConfigStore {
    override fun contains(key: String): Boolean = preferences.contains(key)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        runCatching { preferences.getBoolean(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int =
        runCatching { preferences.getInt(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long =
        runCatching { preferences.getLong(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getString(key: String, defaultValue: String?): String? =
        runCatching { preferences.getString(key, defaultValue) }.getOrDefault(defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    override fun putInt(key: String, value: Int) {
        preferences.edit().putInt(key, value).apply()
    }

    override fun putLong(key: String, value: Long) {
        preferences.edit().putLong(key, value).apply()
    }

    override fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        preferences.edit().remove(key).apply()
    }

    override fun keys(): Set<String> = preferences.all.keys.toSet()

    override fun snapshot(): Map<String, Any> {
        val result = HashMap<String, Any>()
        preferences.all.forEach { (key, value) ->
            if (value != null) result[key] = value
        }
        return result
    }
}
