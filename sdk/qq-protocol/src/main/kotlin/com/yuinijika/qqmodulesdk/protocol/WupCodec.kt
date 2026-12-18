package com.yuinijika.qqmodulesdk.protocol

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Length-prefixed WUP payload framing (4-byte big-endian length including the header). */
public object WupCodec {
    public fun encode(payload: ByteArray): ByteArray {
        val output = ByteArrayOutputStream(payload.size + 4)
        DataOutputStream(output).use { data ->
            data.writeInt(payload.size + 4)
            data.write(payload)
        }
        return output.toByteArray()
    }

    public fun decode(encoded: ByteArray): SdkResult<ByteArray> {
        if (encoded.size < 4) return SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "WUP payload is shorter than header")
        return runCatching {
            DataInputStream(ByteArrayInputStream(encoded)).use { data ->
                val declared = data.readInt()
                val payloadLength = declared - 4
                if (payloadLength < 0 || payloadLength > encoded.size - 4) {
                    return SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "WUP length $declared does not match ${encoded.size} bytes")
                }
                val bytes = ByteArray(payloadLength)
                data.readFully(bytes)
                SdkResult.ok(bytes)
            }
        }.getOrElse { SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Malformed WUP payload: ${it.message}", it) }
    }
}
