package com.yuinijika.qqmodulesdk.protocol

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.test.FakeHookEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolCodecTest {
    @Test
    fun wupRoundTripAndRejectsMalformedInput() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val encoded = WupCodec.encode(payload)
        assertEquals(payload.size + 4, encoded.size)
        assertArrayEquals(payload, WupCodec.decode(encoded).getOrNull())
        assertEquals(ErrorCode.INVALID_ARGUMENT, WupCodec.decode(byteArrayOf(1, 2)).errorOrNull()?.code)
        val badLength = byteArrayOf(0, 0, 0, 3, 9)
        assertEquals(ErrorCode.INVALID_ARGUMENT, WupCodec.decode(badLength).errorOrNull()?.code)
    }

    @Test
    fun oidbRoundTrip() {
        val packet = OidbPacket(
            command = 0xEB7,
            serviceType = 1,
            result = 0,
            body = byteArrayOf(10, 20, 30),
            errorMessage = "",
            clientVersion = "android 9.0.0",
        )
        val decoded = OidbCodec.decode(OidbCodec.encode(packet)).getOrNull()
        assertEquals(packet, decoded)
        assertEquals("android 9.0.0", decoded?.clientVersion)

        val response = OidbPacket(0xEB7, 1, result = 7, body = ByteArray(0), errorMessage = "denied", clientVersion = "v")
        assertEquals(response, OidbCodec.decode(OidbCodec.encode(response)).getOrNull())
    }

    @Test
    fun oidbDecodeSkipsUnknownFieldsAndRejectsTruncatedData() {
        // field 15 (wire type 0) varint 1, followed by a valid command field
        val unknownField = byteArrayOf(((15 shl 3) or 0).toByte(), 1)
        val valid = OidbCodec.encode(OidbPacket(command = 99, serviceType = 2, body = byteArrayOf(7)))
        val decoded = OidbCodec.decode(unknownField + valid).getOrNull()
        assertEquals(99, decoded?.command)
        assertEquals(2, decoded?.serviceType)
        assertArrayEquals(byteArrayOf(7), decoded?.body)

        val truncated = byteArrayOf(((1 shl 3) or 0).toByte(), 0x80.toByte())
        assertEquals(ErrorCode.INVALID_ARGUMENT, OidbCodec.decode(truncated).errorOrNull()?.code)
        val badWire = byteArrayOf(((1 shl 3) or 3).toByte())
        assertEquals(ErrorCode.INVALID_ARGUMENT, OidbCodec.decode(badWire).errorOrNull()?.code)
    }

    @Test
    fun serviceMsgInterceptorForwardsFirstArgument() {
        val engine = FakeHookEngine()
        val seen = mutableListOf<Any>()
        val fixture = Fixture()
        val method = Fixture::class.java.getDeclaredMethod("onReceive", Any::class.java)
        ServiceMsgInterceptor(HookScope(engine, "protocol")).installResponse(method) { seen += it }
        engine.dispatch(method, fixture, arrayOf<Any?>("packet")) { null }
        assertEquals(listOf<Any>("packet"), seen)
    }

    private class Fixture {
        @Suppress("unused")
        fun onReceive(message: Any) = Unit
    }
}
