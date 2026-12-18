package com.yuinijika.qqmodulesdk.runtime

import com.yuinijika.qqmodulesdk.api.HostCapability
import com.yuinijika.qqmodulesdk.api.HostType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostDetectorTest {
    @Test
    fun detectsHostTypeFromPackageName() {
        assertEquals(HostType.QQ, HostDetector.detectHostType("com.tencent.mobileqq"))
        assertEquals(HostType.TIM, HostDetector.detectHostType("com.tencent.tim"))
        assertEquals(HostType.QQ_LITE, HostDetector.detectHostType("com.tencent.qqlite"))
        assertEquals(HostType.QQ_INTL, HostDetector.detectHostType("com.tencent.mobileqqi"))
        assertEquals(HostType.UNKNOWN, HostDetector.detectHostType("com.example.host"))
    }

    @Test
    fun ntThresholdOnlyAppliesToQq() {
        assertFalse(HostDetector.isNt(HostType.QQ, 4175L))
        assertTrue(HostDetector.isNt(HostType.QQ, 4176L))
        assertFalse(HostDetector.isNt(HostType.TIM, 9999L))
        assertFalse(HostDetector.isNt(HostType.QQ_LITE, 9999L))
    }

    @Test
    fun capabilitiesFollowHostTypeAndNt() {
        assertEquals(
            setOf(HostCapability.RESOURCE_INJECTION, HostCapability.DYNAMIC_ACTIVITY_PROXY),
            HostDetector.detectCapabilities(HostType.QQ, 4000L),
        )
        assertTrue(HostCapability.NT in HostDetector.detectCapabilities(HostType.QQ, 5000L))
        assertTrue(HostDetector.detectCapabilities(HostType.TIM, 4000L).contains(HostCapability.DYNAMIC_ACTIVITY_PROXY))
        assertTrue(HostDetector.detectCapabilities(HostType.UNKNOWN, 5000L).isEmpty())
    }

    @Test
    fun modulePathIsSanitized() {
        assertEquals("my_module", ModulePaths.sanitize("my/module"))
        assertEquals("module", ModulePaths.sanitize("///"))
        assertEquals("a-b_c", ModulePaths.sanitize("a-b_c"))
    }

    @Test
    fun cmdlineParsingStopsAtNul() {
        val bytes = "com.tencent.mobileqq:MSF\u0000ignored".toByteArray()
        assertEquals("com.tencent.mobileqq:MSF", ProcessIdentity.parseCmdline(bytes))
        assertEquals("abc", ProcessIdentity.parseCmdline("abc".toByteArray()))
        assertEquals("", ProcessIdentity.parseCmdline(ByteArray(0)))
    }
}
