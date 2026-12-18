package com.yuinijika.qqmodulesdk.store

import com.yuinijika.qqmodulesdk.api.ConfigStore
import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import java.util.Base64

/**
 * Versioned, fully-validated configuration backup codec.
 *
 * Format: header line followed by `type<TAB>base64(key)<TAB>value` lines.
 * [restore] decodes and validates every line before touching the store, so a
 * corrupted backup never leaves the store partially written.
 */
public object ConfigBackup {
    private const val HEADER = "QQMODULESDK-CONFIG-BACKUP"
    private const val VERSION = 1
    private val encoder: Base64.Encoder = Base64.getEncoder()
    private val decoder: Base64.Decoder = Base64.getDecoder()

    public fun export(store: ConfigStore): String {
        val lines = ArrayList<String>()
        lines += "$HEADER v$VERSION"
        for ((key, value) in store.snapshot().toSortedMap()) {
            val encodedKey = encode(key)
            when (value) {
                is Boolean -> lines += "B\t$encodedKey\t${if (value) 1 else 0}"
                is Int -> lines += "I\t$encodedKey\t$value"
                is Long -> lines += "L\t$encodedKey\t$value"
                is String -> lines += "S\t$encodedKey\t${encode(value)}"
            }
        }
        return lines.joinToString("\n")
    }

    public fun restore(store: ConfigStore, backup: String): SdkResult<Int> {
        val lines = backup.replace("\r\n", "\n").split("\n").filter { it.isNotEmpty() }
        if (lines.isEmpty() || lines.first() != "$HEADER v$VERSION") {
            return SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Unsupported or missing backup header")
        }
        val decoded = LinkedHashMap<String, Any>()
        for ((index, line) in lines.drop(1).withIndex()) {
            val parts = line.split("\t", limit = 3)
            if (parts.size != 3) return malformed(index + 2, "expected 3 tab-separated columns")
            val key = decode(parts[1])?.takeIf { it.isNotBlank() }
                ?: return malformed(index + 2, "invalid key encoding")
            val type = parts[0]
            val raw = parts[2]
            val value: Any = when (type) {
                "B" -> when (raw) {
                    "0" -> false
                    "1" -> true
                    else -> return malformed(index + 2, "invalid boolean '$raw'")
                }
                "I" -> raw.toIntOrNull() ?: return malformed(index + 2, "invalid int '$raw'")
                "L" -> raw.toLongOrNull() ?: return malformed(index + 2, "invalid long '$raw'")
                "S" -> decode(raw) ?: return malformed(index + 2, "invalid string encoding")
                else -> return malformed(index + 2, "unknown type '$type'")
            }
            if (key in decoded) return malformed(index + 2, "duplicate key '$key'")
            decoded[key] = value
        }
        // Validation finished: apply the whole snapshot to the store.
        for (existing in store.keys().toList()) {
            if (existing !in decoded) store.remove(existing)
        }
        for ((key, value) in decoded) {
            when (value) {
                is Boolean -> store.putBoolean(key, value)
                is Int -> store.putInt(key, value)
                is Long -> store.putLong(key, value)
                is String -> store.putString(key, value)
            }
        }
        return SdkResult.ok(decoded.size)
    }

    private fun malformed(line: Int, reason: String): SdkResult.Failure =
        SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Malformed backup at line $line: $reason")

    private fun encode(text: String): String = encoder.encodeToString(text.toByteArray(Charsets.UTF_8))

    private fun decode(text: String): String? = runCatching {
        String(decoder.decode(text), Charsets.UTF_8)
    }.getOrNull()
}
