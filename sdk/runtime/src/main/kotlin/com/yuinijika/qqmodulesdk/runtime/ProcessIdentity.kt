package com.yuinijika.qqmodulesdk.runtime

import java.io.File

/** Reads the current process name without relying on Android APIs. */
public object ProcessIdentity {
    private const val CMDLINE_PATH: String = "/proc/self/cmdline"

    public fun readProcessName(): String? = runCatching {
        parseCmdline(File(CMDLINE_PATH).readBytes())
    }.getOrNull()?.takeIf { it.isNotBlank() }

    public fun parseCmdline(bytes: ByteArray): String {
        val nul = bytes.indexOfFirst { it.toInt() == 0 }
        val length = if (nul >= 0) nul else bytes.size
        return String(bytes, 0, length, Charsets.UTF_8).trim()
    }

    public fun current(fallback: () -> String): String =
        readProcessName() ?: runCatching(fallback).getOrDefault("")
}
