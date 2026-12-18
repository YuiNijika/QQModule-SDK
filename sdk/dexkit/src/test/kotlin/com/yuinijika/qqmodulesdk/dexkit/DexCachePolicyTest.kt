package com.yuinijika.qqmodulesdk.dexkit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexCachePolicyTest {
    private val base = DexCacheKey(
        moduleVersion = "1.0.0",
        hostVersionCode = 5000L,
        hostVersionName = "9.1.0",
    )

    @Test
    fun matchesWhenVersionsAndModuleMatch() {
        assertTrue(DexCachePolicy.canReuse(base, base.copy()))
        assertFalse(DexCachePolicy.canReuse(base, base.copy(hostVersionCode = 5001L)))
        assertFalse(DexCachePolicy.canReuse(base, base.copy(hostVersionName = "9.1.1")))
        assertFalse(DexCachePolicy.canReuse(base, base.copy(moduleVersion = "1.0.1")))
    }

    @Test
    fun hotPatchedHostsRequireMatchingFingerprint() {
        val patched = base.copy(isHotPatched = true, dexFingerprint = "abc")
        assertTrue(DexCachePolicy.canReuse(patched, patched.copy()))
        assertFalse(DexCachePolicy.canReuse(patched, patched.copy(dexFingerprint = "def")))
        assertFalse(DexCachePolicy.canReuse(patched, patched.copy(dexFingerprint = null)))
        assertFalse(DexCachePolicy.canReuse(patched, patched.copy(dexFingerprint = "")))
        assertFalse(DexCachePolicy.canReuse(patched, base))
        assertFalse(DexCachePolicy.canReuse(base, patched))
    }

    @Test
    fun identityKnownReflectsFingerprintPresence() {
        assertTrue(base.identityKnown)
        assertTrue(base.copy(isHotPatched = true, dexFingerprint = "abc").identityKnown)
        assertFalse(base.copy(isHotPatched = true, dexFingerprint = null).identityKnown)
        assertFalse(base.copy(isHotPatched = true, dexFingerprint = " ").identityKnown)
    }
}
