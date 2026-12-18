package com.yuinijika.qqmodulesdk.protocol

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import java.io.ByteArrayOutputStream

/** Minimal OIDB SSO package (`OIDBSSOPkg`) fields used by request/response codecs. */
public data class OidbPacket(
    public val command: Int,
    public val serviceType: Int,
    public val result: Int = 0,
    public val body: ByteArray = ByteArray(0),
    public val errorMessage: String = "",
    public val clientVersion: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OidbPacket) return false
        return command == other.command &&
            serviceType == other.serviceType &&
            result == other.result &&
            body.contentEquals(other.body) &&
            errorMessage == other.errorMessage &&
            clientVersion == other.clientVersion
    }

    override fun hashCode(): Int {
        var hash = command
        hash = 31 * hash + serviceType
        hash = 31 * hash + result
        hash = 31 * hash + body.contentHashCode()
        hash = 31 * hash + errorMessage.hashCode()
        hash = 31 * hash + clientVersion.hashCode()
        return hash
    }
}

/**
 * Hand-rolled protobuf wire codec for OIDB packages: uint32_command=1,
 * uint32_service_type=2, uint32_result=3, bytes_bodybuffer=4, str_error_msg=5,
 * str_client_version=6. Unknown fields are skipped and malformed input is
 * reported as `INVALID_ARGUMENT`.
 */
public object OidbCodec {
    private const val FIELD_COMMAND = 1
    private const val FIELD_SERVICE_TYPE = 2
    private const val FIELD_RESULT = 3
    private const val FIELD_BODY = 4
    private const val FIELD_ERROR_MESSAGE = 5
    private const val FIELD_CLIENT_VERSION = 6

    public fun encodeRequest(
        command: Int,
        serviceType: Int,
        body: ByteArray,
        clientVersion: String = "android",
    ): ByteArray = encode(OidbPacket(command, serviceType, 0, body, "", clientVersion))

    public fun encode(packet: OidbPacket): ByteArray {
        val output = ByteArrayOutputStream(packet.body.size + 32)
        output.writeVarintField(FIELD_COMMAND, packet.command.toLong() and 0xFFFFFFFFL)
        output.writeVarintField(FIELD_SERVICE_TYPE, packet.serviceType.toLong() and 0xFFFFFFFFL)
        output.writeVarintField(FIELD_RESULT, packet.result.toLong() and 0xFFFFFFFFL)
        output.writeBytesField(FIELD_BODY, packet.body)
        if (packet.errorMessage.isNotEmpty()) {
            output.writeBytesField(FIELD_ERROR_MESSAGE, packet.errorMessage.toByteArray(Charsets.UTF_8))
        }
        if (packet.clientVersion.isNotEmpty()) {
            output.writeBytesField(FIELD_CLIENT_VERSION, packet.clientVersion.toByteArray(Charsets.UTF_8))
        }
        return output.toByteArray()
    }

    public fun decode(bytes: ByteArray): SdkResult<OidbPacket> = try {
        var command = 0
        var serviceType = 0
        var result = 0
        var body = ByteArray(0)
        var errorMessage = ""
        var clientVersion = ""
        val reader = Reader(bytes)
        while (!reader.isAtEnd()) {
            val key = reader.readVarint()
            val field = (key ushr 3).toInt()
            val wireType = (key and 0x7L).toInt()
            when (wireType) {
                WIRE_VARINT -> {
                    val value = reader.readVarint()
                    when (field) {
                        FIELD_COMMAND -> command = value.toInt()
                        FIELD_SERVICE_TYPE -> serviceType = value.toInt()
                        FIELD_RESULT -> result = value.toInt()
                        else -> Unit
                    }
                }
                WIRE_BYTES -> {
                    val value = reader.readLengthDelimited()
                    when (field) {
                        FIELD_BODY -> body = value
                        FIELD_ERROR_MESSAGE -> errorMessage = String(value, Charsets.UTF_8)
                        FIELD_CLIENT_VERSION -> clientVersion = String(value, Charsets.UTF_8)
                        else -> Unit
                    }
                }
                WIRE_FIXED64 -> reader.skip(8)
                WIRE_FIXED32 -> reader.skip(4)
                else -> throw MalformedPacketException("unsupported wire type $wireType")
            }
        }
        SdkResult.ok(OidbPacket(command, serviceType, result, body, errorMessage, clientVersion))
    } catch (t: MalformedPacketException) {
        SdkResult.Failure(ErrorCode.INVALID_ARGUMENT, "Malformed OIDB packet: ${t.message}", t)
    }

    private const val WIRE_VARINT = 0
    private const val WIRE_FIXED64 = 1
    private const val WIRE_BYTES = 2
    private const val WIRE_FIXED32 = 5

    private class MalformedPacketException(message: String) : Exception(message)

    private fun ByteArrayOutputStream.writeVarint(value: Long) {
        var remaining = value
        while (true) {
            if ((remaining and 0x7FL.inv()) == 0L) {
                write(remaining.toInt())
                return
            }
            write(((remaining and 0x7FL) or 0x80L).toInt())
            remaining = remaining ushr 7
        }
    }

    private fun ByteArrayOutputStream.writeTag(field: Int, wireType: Int) {
        writeVarint(((field shl 3) or wireType).toLong())
    }

    private fun ByteArrayOutputStream.writeVarintField(field: Int, value: Long) {
        writeTag(field, WIRE_VARINT)
        writeVarint(value)
    }

    private fun ByteArrayOutputStream.writeBytesField(field: Int, value: ByteArray) {
        writeTag(field, WIRE_BYTES)
        writeVarint(value.size.toLong())
        write(value)
    }

    private class Reader(private val data: ByteArray) {
        private var position = 0

        fun isAtEnd(): Boolean = position >= data.size

        fun readVarint(): Long {
            var value = 0L
            var shift = 0
            while (true) {
                if (position >= data.size) throw MalformedPacketException("truncated varint")
                val byte = data[position++].toInt() and 0xFF
                value = value or ((byte and 0x7F).toLong() shl shift)
                if ((byte and 0x80) == 0) return value
                shift += 7
                if (shift > 63) throw MalformedPacketException("varint too long")
            }
        }

        fun readLengthDelimited(): ByteArray {
            val length = readVarint()
            if (length < 0 || length > data.size - position) {
                throw MalformedPacketException("invalid length $length")
            }
            val end = position + length.toInt()
            val result = data.copyOfRange(position, end)
            position = end
            return result
        }

        fun skip(count: Int) {
            if (count < 0 || count > data.size - position) throw MalformedPacketException("truncated fixed field")
            position += count
        }
    }
}
