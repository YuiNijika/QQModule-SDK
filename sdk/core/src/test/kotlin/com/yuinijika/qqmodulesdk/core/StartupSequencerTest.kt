package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ActionMeta
import com.yuinijika.qqmodulesdk.api.HostCondition
import com.yuinijika.qqmodulesdk.api.ProcessRole
import com.yuinijika.qqmodulesdk.api.StartupPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupSequencerTest {
    private data class Action(
        override val key: String,
        override val phase: StartupPhase,
        override val roles: Set<ProcessRole> = setOf(ProcessRole.MAIN),
        override val condition: HostCondition = HostCondition.None,
    ) : ActionMeta

    @Test
    fun runsEachPhaseOnceInCallerDrivenOrder() {
        val plan = StartupPlan(
            critical = listOf(Action("c", StartupPhase.CRITICAL)),
            early = listOf(Action("e1", StartupPhase.EARLY), Action("e2", StartupPhase.EARLY)),
            deferred = listOf(Action("d", StartupPhase.DEFERRED)),
            background = listOf(Action("b", StartupPhase.BACKGROUND)),
        )
        val executed = mutableListOf<String>()
        val sequencer = StartupSequencer(plan, runner = { executed += it.key })

        assertTrue(sequencer.runCritical())
        assertTrue(sequencer.runEarly())
        assertFalse(sequencer.runEarly())
        assertTrue(sequencer.runDeferred())
        assertFalse(sequencer.runDeferred())
        assertTrue(sequencer.runBackground())
        assertFalse(sequencer.runBackground())

        assertEquals(listOf("c", "e1", "e2", "d", "b"), executed)
        assertEquals(
            listOf(StartupPhase.CRITICAL, StartupPhase.EARLY, StartupPhase.DEFERRED, StartupPhase.BACKGROUND),
            sequencer.startedPhases(),
        )
    }

    @Test
    fun firstFrameSignalCompletesOnlyOnce() {
        val sequencer = StartupSequencer(StartupPlan<Action>(), runner = { })
        assertFalse(sequencer.isFirstFrameCompleted)
        assertTrue(sequencer.onFirstFrame(FirstFrameReason.DRAW_COMPLETED, 1L))
        assertFalse(sequencer.onFirstFrame(FirstFrameReason.TIMEOUT, 2L))
        assertTrue(sequencer.isFirstFrameCompleted)
        assertEquals(FirstFrameReason.DRAW_COMPLETED, sequencer.firstFrameCompletion?.reason)
        assertEquals(1L, sequencer.firstFrameCompletion?.timestampNanos)
    }
}
