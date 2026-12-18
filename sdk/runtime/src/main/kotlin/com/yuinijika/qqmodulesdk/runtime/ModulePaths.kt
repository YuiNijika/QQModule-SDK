package com.yuinijika.qqmodulesdk.runtime

import java.io.File

/** Deterministic per-module data directory layout under the host app's files dir. */
public object ModulePaths {
    public fun dataDir(filesDir: File, moduleId: String): File =
        File(filesDir, "qqmodulesdk/${sanitize(moduleId)}")

    public fun sanitize(moduleId: String): String {
        val cleaned = moduleId.replace(Regex("[^A-Za-z0-9_.-]"), "_").trim('_', '.')
        return cleaned.ifEmpty { "module" }
    }
}
