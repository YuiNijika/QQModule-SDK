package com.yuinijika.qqmodulesdk.feature

import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.NoOpLog
import com.yuinijika.qqmodulesdk.api.SdkLog
import com.yuinijika.qqmodulesdk.api.StartupPhase
import com.yuinijika.qqmodulesdk.core.StartupPlan

/**
 * Drives a [FeatureRegistry] plan through startup phases, each phase at most once.
 *
 * [runSyncPhases] runs `CRITICAL` and `EARLY` synchronously during host startup.
 * [runPostFramePhases] runs `DEFERRED` then `BACKGROUND`; callers invoke it after
 * the first-frame signal (or immediately in headless processes).
 */
public class FeatureLifecycle(
    private val registry: FeatureRegistry,
    private val log: SdkLog = NoOpLog,
) {
    public val plan: StartupPlan<Feature> = registry.plan()
    private val lock = Any()
    private val completed = LinkedHashSet<StartupPhase>()

    public fun runSyncPhases(): List<PhaseReport> =
        listOf(runPhase(StartupPhase.CRITICAL), runPhase(StartupPhase.EARLY))

    public fun runPostFramePhases(): List<PhaseReport> =
        listOf(runPhase(StartupPhase.DEFERRED), runPhase(StartupPhase.BACKGROUND))

    public fun runPhase(phase: StartupPhase): PhaseReport {
        synchronized(lock) {
            if (!completed.add(phase)) return PhaseReport(phase, emptyList(), emptyList())
        }
        val report = registry.runPhase(plan, phase)
        if (report.hasFailures) {
            log.log(
                LogLevel.ERROR,
                "FeatureLifecycle",
                "Phase $phase failures: ${report.failures.joinToString { it.featureKey }}",
            )
        }
        return report
    }

    public fun completedPhases(): List<StartupPhase> = synchronized(lock) { completed.toList() }

    public fun isCompleted(phase: StartupPhase): Boolean = synchronized(lock) { phase in completed }
}
