package com.yuinijika.qqmodulesdk.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorStoreTest {
    @Test
    fun keepsBoundedHistoryPerOwner() {
        val store = ErrorStore(capacityPerOwner = 2)
        store.report("a", ErrorPhase.CONFIG, "one")
        store.report("a", ErrorPhase.CONFIG, "two")
        store.report("a", ErrorPhase.CONFIG, "three")
        store.report("b", ErrorPhase.SERVICE_CALL, "x", IllegalStateException("x"))

        assertEquals(listOf("two", "three"), store.records("a").map { it.message })
        assertEquals(1, store.records("b").size)
        assertEquals(setOf("a", "b"), store.owners())
        assertEquals(3, store.allRecords().size)
        store.clear()
        assertTrue(store.owners().isEmpty())
    }

    @Test
    fun recordCallbackFailureDoesNotBreakReporting() {
        val store = ErrorStore(onRecord = { throw IllegalStateException("sink broken") })
        val record = store.report("a", ErrorPhase.OTHER, "event")
        assertEquals("event", record.message)
        assertEquals(1, store.records("a").size)
    }
}
