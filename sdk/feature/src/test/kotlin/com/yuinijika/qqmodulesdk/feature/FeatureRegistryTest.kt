package com.yuinijika.qqmodulesdk.feature

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.HostCapability
import com.yuinijika.qqmodulesdk.api.HostCondition
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.store.InMemoryConfigStore
import com.yuinijika.qqmodulesdk.test.testQqEnv
import com.yuinijika.qqmodulesdk.test.testTimEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureRegistryTest {
    open class DemoFeature(
        key: String,
        defaultEnabled: Boolean = true,
        roles: Set<ProcessRole> = setOf(ProcessRole.MAIN),
        phase: StartupPhase = StartupPhase.EARLY,
        condition: HostCondition = HostCondition.None,
    ) : Feature(key = key, name = "Demo $key", defaultEnabled = defaultEnabled, roles = roles, phase = phase, condition = condition) {
        var clicks by intOption("clicks", "Clicks", 2, choices = listOf("a", "b", "c"))
        var label by stringOption("label", "Label", "hi")
        var flag by booleanOption("flag", "Flag", false)

        var installCount: Int = 0
        var failOnInstall: Throwable? = null

        override fun install() {
            installCount++
            failOnInstall?.let { throw it }
        }
    }

    class InfraDemo : InfraTask(key = "infra", name = "Infra") {
        var installCount = 0
        override fun install() {
            installCount++
        }
    }

    class FailingFeature : Feature("failing", "Failing", defaultEnabled = true) {
        override fun install() {
            throw IllegalStateException("boom")
        }
    }

    @Test
    fun duplicateFeatureKeyIsRejected() {
        val registry = FeatureRegistry(InMemoryConfigStore(), testQqEnv())
        registry.register(DemoFeature("dup"))
        try {
            registry.register(DemoFeature("dup"))
            throw AssertionError("expected failure")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Duplicate feature key"))
        }
    }

    @Test
    fun optionDefaultsAndWritesUseDerivedKeys() {
        val store = InMemoryConfigStore()
        val feature = DemoFeature("demo")
        FeatureRegistry(store, testQqEnv()).register(feature)

        assertEquals(2, feature.clicks)
        assertEquals("hi", feature.label)
        assertFalse(feature.flag)

        feature.clicks = 1
        feature.label = "changed"
        feature.flag = true
        assertEquals(1, store.getInt("demo_clicks"))
        assertEquals("changed", store.getString("demo_label"))
        assertTrue(store.getBoolean("demo_flag"))

        val descriptors = feature.options
        assertEquals(listOf("clicks", "label", "flag"), descriptors.map { it.settingKey })
        assertEquals(OptionKind.INT_CHOICE, descriptors[0].kind)
        assertEquals(listOf("a", "b", "c"), descriptors[0].choices)
        assertEquals("demo_clicks", descriptors[0].fullKey)
    }

    @Test
    fun planRespectsRolePhaseSwitchAndCondition() {
        val store = InMemoryConfigStore()
        val env = testQqEnv(versionCode = 4000L)
        val registry = FeatureRegistry(store, env, HookFrameworkKind.LIBXPOSED)
        val enabled = DemoFeature("enabled", phase = StartupPhase.EARLY)
        val disabled = DemoFeature("disabled", defaultEnabled = false)
        val critical = DemoFeature("critical", phase = StartupPhase.CRITICAL)
        val otherProcess = DemoFeature("msfOnly", roles = setOf(ProcessRole.MSF))
        val futureHost = DemoFeature(
            "futureHost",
            condition = HostCondition(minQqVersionCode = 5000L),
        )
        val timOnly = DemoFeature("timOnly", condition = HostCondition(host = HostCondition.HostRestriction.TIM_ONLY))
        val zygiskBlocked = DemoFeature(
            "zygiskBlocked",
            condition = HostCondition(nonZygiskOnly = true),
        )
        val infra = InfraDemo()
        registry.register(enabled, disabled, critical, otherProcess, futureHost, timOnly, zygiskBlocked, infra)

        val plan = registry.plan()
        assertEquals(listOf("critical"), plan.critical.map { it.key })
        assertTrue(plan.early.map { it.key }.containsAll(listOf("enabled", "zygiskBlocked", "infra")))
        assertFalse(plan.early.any { it.key == "disabled" || it.key == "msfOnly" || it.key == "futureHost" || it.key == "timOnly" })
        assertTrue(plan.deferred.isEmpty())

        store.putBoolean("disabled", true)
        val replanned = registry.plan()
        assertTrue(replanned.early.any { it.key == "disabled" })

        val zygiskPlan = FeatureRegistry(store, env, HookFrameworkKind.ZYGISK)
            .register(DemoFeature("zygiskBlocked", condition = HostCondition(nonZygiskOnly = true)))
            .plan()
        assertTrue(zygiskPlan.isEmpty)

        val timPlan = FeatureRegistry(store, testTimEnv())
            .register(DemoFeature("timFeature", condition = HostCondition(minTimVersionCode = 3500L, ntOnly = true)))
            .plan()
        assertEquals(1, timPlan.size)
    }

    @Test
    fun infraTaskAlwaysRunsEvenWhenStoreHasFalse() {
        val store = InMemoryConfigStore(mapOf("infra" to false))
        val infra = InfraDemo()
        val registry = FeatureRegistry(store, testQqEnv()).register(infra)
        assertTrue(infra.hidden)
        assertTrue(registry.isEnabled(infra))
        assertEquals(listOf("infra"), registry.plan().early.map { it.key })
    }

    @Test
    fun installFailureIsIsolatedAndAttributed() {
        val env = testQqEnv()
        val registry = FeatureRegistry(InMemoryConfigStore(), env)
        val good = DemoFeature("good")
        val failing = FailingFeature()
        registry.register(good, failing)
        val plan = registry.plan()

        val report = registry.runPhase(plan, StartupPhase.EARLY)
        assertEquals(listOf("good"), report.installed)
        assertEquals(listOf("failing"), report.failures.map { it.featureKey })
        assertEquals(1, good.installCount)
        assertTrue(report.hasFailures)
        val records = registry.errors().records("failing")
        assertEquals(1, records.size)
        assertEquals("boom", records.single().error?.message)
    }

    @Test
    fun registryKeepsFeatureLookupAndAll() {
        val registry = FeatureRegistry(InMemoryConfigStore(), testQqEnv())
        registry.register(DemoFeature("a"), DemoFeature("b"))
        assertNotNull(registry.feature("a"))
        assertEquals(listOf("a", "b"), registry.all.map { it.key })
        assertEquals(listOf("a", "b"), registry.installAll(registry.plan()).flatMap { it.installed })
    }
}
