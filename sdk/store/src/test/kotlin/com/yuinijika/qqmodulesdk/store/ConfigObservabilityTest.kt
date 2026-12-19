package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.ErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ConfigObservabilityTest {
    @Test
    fun observableStoreNotifiesListenersAndUnregisters() {
        val delegate = InMemoryConfigStore()
        val changes = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val observable = ObservableConfigStore(delegate, errorHandler = { key, error -> errors += "$key:${error.message}" })
        val handle = observable.addListener { key, value -> changes += if (value == null) "$key=null" else "$key=$value" }
        observable.addListener { _, _ -> throw IllegalStateException("listener boom") }
        observable.putBoolean("flag", true)
        observable.putInt("count", 3)
        observable.putString("name", "sdk")
        observable.remove("flag")
        assertEquals(listOf("flag=true", "count=3", "name=sdk", "flag=null"), changes)
        assertEquals(2, observable.listenerCount)
        handle.close()
        handle.close()
        assertEquals(1, observable.listenerCount)
        assertEquals(4, errors.size)
        assertEquals(mapOf("count" to 3, "name" to "sdk"), delegate.snapshot())
    }

    @Test
    fun migrationsRunInOrderOnceAndTrackVersion() {
        val store = InMemoryConfigStore(mapOf("old_key" to "v"))
        val migrations = listOf(
            object : ConfigMigration {
                override val version: Int = 2
                override fun migrate(store: ConfigStore) {
                    store.putString("new_key", store.getString("old_key").orEmpty())
                    store.remove("old_key")
                }
            },
            object : ConfigMigration {
                override val version: Int = 1
                override fun migrate(store: ConfigStore) {
                    store.putInt("step1", 1)
                }
            },
        )
        assertEquals(2, ConfigMigrations.run(store, migrations).getOrNull())
        assertEquals(2, ConfigMigrations.currentVersion(store))
        assertEquals("v", store.getString("new_key"))
        assertFalse(store.contains("old_key"))
        assertEquals(1, store.getInt("step1"))
        assertEquals(0, ConfigMigrations.run(store, migrations).getOrNull())
    }

    @Test
    fun migrationFailureStopsAndRejectsDuplicates() {
        val store = InMemoryConfigStore()
        val failing = listOf(
            object : ConfigMigration {
                override val version: Int = 1
                override fun migrate(store: ConfigStore) { store.putInt("a", 1) }
            },
            object : ConfigMigration {
                override val version: Int = 2
                override fun migrate(store: ConfigStore) { error("boom") }
            },
        )
        assertEquals(ErrorCode.INTERNAL, ConfigMigrations.run(store, failing).errorOrNull()?.code)
        assertEquals(1, ConfigMigrations.currentVersion(store))

        val duplicate = listOf(
            object : ConfigMigration {
                override val version: Int = 3
                override fun migrate(store: ConfigStore) = Unit
            },
            object : ConfigMigration {
                override val version: Int = 3
                override fun migrate(store: ConfigStore) = Unit
            },
        )
        assertEquals(ErrorCode.INVALID_ARGUMENT, ConfigMigrations.run(store, duplicate).errorOrNull()?.code)
    }
}
