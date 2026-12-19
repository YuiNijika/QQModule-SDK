package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult

/** One configuration migration step applied once when [version] exceeds the store version. */
public interface ConfigMigration {
    public val version: Int
    public fun migrate(store: ConfigStore)
}

/** Runs ordered, versioned migrations tracked by [VERSION_KEY] in the store itself. */
public object ConfigMigrations {
    public const val VERSION_KEY: String = "__config_version"

    public fun currentVersion(store: ConfigStore): Int = store.getInt(VERSION_KEY, 0)

    public fun run(store: ConfigStore, migrations: List<ConfigMigration>): SdkResult<Int> {
        val sorted = migrations.sortedBy { it.version }
        if (sorted.any { it.version <= 0 }) {
            return SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Migration versions must be positive")
        }
        val duplicate = sorted.groupBy { it.version }.entries.firstOrNull { it.value.size > 1 }
        if (duplicate != null) {
            return SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Duplicate migration version ${duplicate.key}")
        }
        var version = currentVersion(store)
        var applied = 0
        for (migration in sorted) {
            if (migration.version <= version) continue
            try {
                migration.migrate(store)
            } catch (t: Throwable) {
                val message = "Migration ${migration.version} failed: ${t.message}"
                return SdkResult.Failure(ErrorCode.INTERNAL, message, t)
            }
            store.putInt(VERSION_KEY, migration.version)
            version = migration.version
            applied++
        }
        return SdkResult.ok(applied)
    }
}
