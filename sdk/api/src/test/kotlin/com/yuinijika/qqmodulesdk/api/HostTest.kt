package com.yuinijika.qqmodulesdk.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostTest {
    private fun env(
        type: HostType = HostType.QQ,
        versionCode: Long = 4000L,
        capabilities: Set<HostCapability> = setOf(HostCapability.NT),
        role: ProcessRole = ProcessRole.MAIN,
    ): HostEnv = object : HostEnv {
        override val hostProfile = HostProfile(type, HostVersion(versionCode, "9.0.0"), 34, capabilities)
        override val packageName = "com.example.host"
        override val processName = packageName
        override val processRole = role
        override val hostClassLoader: ClassLoader = HostTest::class.java.classLoader
        override val moduleId = "test"
        override val moduleDataPath = "/tmp/test"
        override val accountUin: String? = null
    }

    @Test
    fun hostVersionComparesByVersionCode() {
        assertTrue(HostVersion(4000L) > HostVersion(3999L))
        assertTrue(HostVersion(4000L).atLeast(4000L))
        assertFalse(HostVersion(3999L).atLeast(4000L))
        assertEquals(0, HostVersion(4000L, "a").compareTo(HostVersion(4000L, "b")))
    }

    @Test
    fun conditionChecksHostAndMinimumVersion() {
        val qqOnly = HostCondition(minQqVersionCode = 4000L, host = HostCondition.HostRestriction.QQ_ONLY)
        assertTrue(qqOnly.evaluate(env()))
        assertFalse(qqOnly.evaluate(env(versionCode = 3999L)))
        assertFalse(qqOnly.evaluate(env(type = HostType.TIM)))

        val timOnly = HostCondition(minTimVersionCode = 3000L, host = HostCondition.HostRestriction.TIM_ONLY)
        assertTrue(timOnly.evaluate(env(type = HostType.TIM, versionCode = 3000L)))
        assertFalse(timOnly.evaluate(env(type = HostType.TIM, versionCode = 2999L)))
        assertFalse(timOnly.evaluate(env(type = HostType.QQ)))
    }

    @Test
    fun conditionChecksCapabilitiesAndFramework() {
        assertTrue(HostCondition(ntOnly = true).evaluate(env()))
        assertFalse(HostCondition(ntOnly = true).evaluate(env(capabilities = emptySet())))

        val condition = HostCondition(
            requiredCapabilities = setOf(HostCapability.NT, HostCapability.KERNEL_MSG_SERVICE),
        )
        assertFalse(condition.evaluate(env(capabilities = setOf(HostCapability.NT))))
        assertTrue(
            condition.evaluate(env(capabilities = setOf(HostCapability.NT, HostCapability.KERNEL_MSG_SERVICE))),
        )

        val nonZygisk = HostCondition(nonZygiskOnly = true)
        assertTrue(nonZygisk.evaluate(env(), HookFrameworkKind.LIBXPOSED))
        assertFalse(nonZygisk.evaluate(env(), HookFrameworkKind.ZYGISK))
    }

    @Test
    fun conditionExtraPredicateIsEvaluated() {
        var allowed = false
        val condition = HostCondition(extra = { allowed })
        assertFalse(condition.evaluate(env()))
        allowed = true
        assertTrue(condition.evaluate(env()))
        assertTrue(HostCondition.None.evaluate(env()))
    }

    @Test
    fun resultMappingKeepsFailure() {
        val ok = SdkResult.ok(2).map { it * 3 }
        assertEquals(6, ok.getOrNull())
        val failure = SdkResult.fail<Int>(ErrorCode.UNSUPPORTED, "nope").map { it * 3 }
        assertTrue(failure is SdkResult.Failure)
        assertEquals(ErrorCode.UNSUPPORTED, failure.errorOrNull()?.code)
    }
}
