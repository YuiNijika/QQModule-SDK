package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigBackupTest {
    @Test
    fun exportAndRestoreRoundTrip() {
        val source = InMemoryConfigStore()
        source.putBoolean("demo_flag", true)
        source.putInt("demo_count", 7)
        source.putLong("demo_time", 1700000000000L)
        source.putString("demo_text", "hello\n世界\t!")
        source.putString("demo_empty", "")

        val backup = ConfigBackup.export(source)
        val target = InMemoryConfigStore(mapOf("obsolete" to "x"))
        val restored = ConfigBackup.restore(target, backup)
        assertEquals(5, restored.getOrNull())
        assertEquals(source.snapshot(), target.snapshot())
        assertFalse(target.contains("obsolete"))
    }

    @Test
    fun corruptedBackupLeavesStoreUntouched() {
        val store = InMemoryConfigStore(mapOf("keep" to "value"))
        val before = store.snapshot()
        val bad = "QQMODULESDK-CONFIG-BACKUP v1\nB\t${java.util.Base64.getEncoder().encodeToString("ok".toByteArray())}\t1\nI\t!!\t3"
        val result = ConfigBackup.restore(store, bad)
        assertEquals(ErrorCode.INVALID_ARGUMENT, result.errorOrNull()?.code)
        assertEquals(before, store.snapshot())
    }

    @Test
    fun rejectsUnknownVersionAndMissingHeader() {
        val store = InMemoryConfigStore()
        assertEquals(ErrorCode.INVALID_ARGUMENT, ConfigBackup.restore(store, "QQMODULESDK-CONFIG-BACKUP v2").errorOrNull()?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, ConfigBackup.restore(store, "garbage").errorOrNull()?.code)
        assertTrue(store.snapshot().isEmpty())
    }
}
