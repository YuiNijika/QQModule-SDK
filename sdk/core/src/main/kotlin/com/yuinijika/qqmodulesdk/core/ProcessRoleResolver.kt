package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ProcessRole

/** Maps a host package name and process name to a normalized [ProcessRole]. */
public object ProcessRoleResolver {
    public fun resolve(packageName: String, processName: String): ProcessRole {
        if (processName.isEmpty()) return ProcessRole.OTHER
        if (processName == packageName) return ProcessRole.MAIN
        val separator = processName.indexOf(':')
        if (separator < 0 || separator == processName.lastIndex) return ProcessRole.OTHER
        val suffix = processName.substring(separator + 1).lowercase()
        return when {
            suffix == "msf" -> ProcessRole.MSF
            suffix == "tool" -> ProcessRole.TOOL
            suffix == "opensdk" -> ProcessRole.OPENSDK
            suffix.startsWith("qzone") -> ProcessRole.QZONE
            suffix.startsWith("qqfav") -> ProcessRole.QQFAV
            else -> ProcessRole.OTHER
        }
    }
}
