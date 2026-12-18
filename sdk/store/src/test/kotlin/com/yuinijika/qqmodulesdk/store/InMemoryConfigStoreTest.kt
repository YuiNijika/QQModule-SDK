package com.yuinijika.qqmodulesdk.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryConfigStoreTest {
    @Test
    fun typedReadsAndWrites() {
        val store = InMemoryConfigStore(mapOf("seed" to 7))
        assertTrue(store.contains("seed"))
        assertEquals(7, store.getInt("seed"))
        assertEquals(true, store.getBoolean("missing", true))
        assertEquals(42L, store.getLong("missingLong", 42L))
        assertNull(store.getString("missing"))

        store.putBoolean("b", true)
        store.putInt("i", 3)
        store.putLong("l", 4L)
        store.putString("s", "v")
        assertTrue(store.getBoolean("b"))
        assertEquals(3, store.getInt("i"))
        assertEquals(4L, store.getLong("l"))
        assertEquals("v", store.getString("s"))
        assertEquals(setOf("seed", "b", "i", "l", "s"), store.keys())
        assertEquals(5, store.snapshot().size)

        store.remove("b")
        assertFalse(store.contains("b"))
    }

    @Test
    fun wrongTypeFallsBackToDefault() {
        val store = InMemoryConfigStore(mapOf("s" to "text"))
        assertEquals(false, store.getBoolean("s", false))
        assertEquals(0, store.getInt("s", 0))
    }
}
