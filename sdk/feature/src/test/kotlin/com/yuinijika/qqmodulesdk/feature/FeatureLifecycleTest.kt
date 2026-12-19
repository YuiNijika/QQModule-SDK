package com.yuinijika.qqmodulesdk.feature

import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.store.InMemoryConfigStore
import com.yuinijika.qqmodulesdk.test.testQqEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLifecycleTest {
    private class PhaseFeature(
        key: String,
        phase: StartupPhase,
        private val onInstall: (String) -> Unit,
    ) : Feature(key = key, name = key, defaultEnabled = true, phase = phase) {
        override fun install() {
            onInstall(key)
        }
    }

    @Test
    fun runsSyncPhasesOnceAndDefersPostFramePhases() {
        val installed = mutableListOf<String>()
        val registry = FeatureRegistry(InMemoryConfigStore(), testQqEnv()).register(
            PhaseFeature("critical", StartupPhase.CRITICAL) { installed += it },
            PhaseFeature("early", StartupPhase.EARLY) { installed += it },
            PhaseFeature("deferred", StartupPhase.DEFERRED) { installed += it },
            PhaseFeature("background", StartupPhase.BACKGROUND) { installed += it },
        )
        val lifecycle = FeatureLifecycle(registry)

        lifecycle.runSyncPhases()
        lifecycle.runSyncPhases()
        assertEquals(listOf("critical", "early"), installed)
        assertTrue(lifecycle.isCompleted(StartupPhase.CRITICAL))
        assertTrue(lifecycle.isCompleted(StartupPhase.EARLY))
        assertFalse(lifecycle.isCompleted(StartupPhase.DEFERRED))

        lifecycle.runPostFramePhases()
        lifecycle.runPostFramePhases()
        assertEquals(listOf("critical", "early", "deferred", "background"), installed)
        assertEquals(
            listOf(StartupPhase.CRITICAL, StartupPhase.EARLY, StartupPhase.DEFERRED, StartupPhase.BACKGROUND),
            lifecycle.completedPhases(),
        )
        assertEquals(4, lifecycle.plan.size)
    }
}
