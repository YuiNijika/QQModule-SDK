package com.yuinijika.qqmodulesdk.protocol

import com.yuinijika.qqmodulesdk.api.SdkResult

/** One host SSO request. */
public data class PacketRequest(
    public val serviceCmd: String,
    public val payload: ByteArray,
    public val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PacketRequest) return false
        return serviceCmd == other.serviceCmd && payload.contentEquals(other.payload) && timeoutMs == other.timeoutMs
    }

    override fun hashCode(): Int = 31 * (31 * serviceCmd.hashCode() + payload.contentHashCode()) + timeoutMs.hashCode()

    public companion object {
        public const val DEFAULT_TIMEOUT_MS: Long = 30_000L
    }
}

/** Sends and receives host SSO packets. Implementations may be reflective or custom. */
public interface PacketTransport {
    public fun send(request: PacketRequest): SdkResult<Unit>
}
