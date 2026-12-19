package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ActionMeta
import com.yuinijika.qqmodulesdk.api.StartupPhase

/**
 * Executes a [StartupPlan] phase by phase, each phase at most once.
 *
 * Callers drive timing: `CRITICAL` before/inside `onCreate`, `EARLY` right after it,
 * `DEFERRED` once [onFirstFrame] reports a first-frame signal (or immediately in
 * background processes), and `BACKGROUND` after deferred work. The embedded
 * [firstFrameGate] guarantees the frame signal itself only counts once.
 */
public class StartupSequencer<T : ActionMeta>(
    private val plan: StartupPlan<T>,
    private val runner: (T) -> Unit,
    public val firstFrameGate: FirstFrameGate = FirstFrameGate(),
) {
    private val lock = Any()
    private val started = LinkedHashSet<StartupPhase>()

    public fun runCritical(): Boolean = runPhase(StartupPhase.CRITICAL)

    public fun runEarly(): Boolean = runPhase(StartupPhase.EARLY)

    public fun runDeferred(): Boolean = runPhase(StartupPhase.DEFERRED)

    public fun runBackground(): Boolean = runPhase(StartupPhase.BACKGROUND)

    public fun runPhase(phase: StartupPhase): Boolean {
        synchronized(lock) {
            if (!started.add(phase)) return false
        }
        for (action in plan.of(phase)) runner(action)
        return true
    }

    public fun onFirstFrame(
        reason: FirstFrameReason = FirstFrameReason.FRAME_COMMITTED,
        timestampNanos: Long = System.nanoTime(),
    ): Boolean = firstFrameGate.complete(reason, timestampNanos)

    public val isFirstFrameCompleted: Boolean get() = firstFrameGate.isCompleted

    public val firstFrameCompletion: FirstFrameCompletion? get() = firstFrameGate.completion

    public fun startedPhases(): List<StartupPhase> = synchronized(lock) { started.toList() }
}
