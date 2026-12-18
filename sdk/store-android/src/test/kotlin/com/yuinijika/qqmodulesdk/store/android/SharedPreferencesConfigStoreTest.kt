package com.yuinijika.qqmodulesdk.store.android

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedPreferencesConfigStoreTest {
    private class FakeSharedPreferences : SharedPreferences {
        val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(data)

        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            data[key] as? MutableSet<String> ?: defValues

        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue

        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue

        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue

        override fun contains(key: String): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor(data)

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private class FakeEditor(private val data: MutableMap<String, Any?>) : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private val removed = HashSet<String>()

        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply { pending[key] = values }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { pending[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { removed += key }
        override fun clear(): SharedPreferences.Editor = apply { removed += data.keys; pending.clear() }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            removed.forEach { data.remove(it) }
            removed.clear()
            pending.forEach { (key, value) -> data[key] = value }
            pending.clear()
        }
    }

    private val prefs = FakeSharedPreferences()
    private val store = SharedPreferencesConfigStore(prefs)

    @Test
    fun typedValuesRoundTripAndRemove() {
        store.putBoolean("b", true)
        store.putInt("i", 7)
        store.putLong("l", 9L)
        store.putString("s", "text")

        assertTrue(store.contains("b"))
        assertTrue(store.getBoolean("b", false))
        assertEquals(7, store.getInt("i", 0))
        assertEquals(9L, store.getLong("l", 0L))
        assertEquals("text", store.getString("s", null))
        assertEquals(setOf("b", "i", "l", "s"), store.keys())
        assertEquals(4, store.snapshot().size)

        store.remove("b")
        assertFalse(store.contains("b"))
        assertFalse(store.snapshot().containsKey("b"))
    }

    @Test
    fun defaultsUsedForMissingOrWrongTypedValues() {
        prefs.data["s"] = "not-an-int"
        assertEquals(5, store.getInt("s", 5))
        assertEquals(42L, store.getLong("missing", 42L))
        assertEquals(true, store.getBoolean("missing", true))
        assertNull(store.getString("missing", null))
    }
}
