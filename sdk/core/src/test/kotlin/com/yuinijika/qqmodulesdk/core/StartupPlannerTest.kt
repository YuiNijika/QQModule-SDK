package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ErrorCode
import com.yuinijika.qqmodulesdk.api.SdkResult
import com.yuinijika.qqmodulesdk.test.TestHostEnv
import com.yuinijika.qqmodulesdk.test.testQqEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupPlannerTest {
    private data class Action(
        override val key: String,
        override val roles: Set<com.yuinijika.qqmodulesdk.api.ProcessRole>,
        override val phase: com.yuinijika.qqmodulesdk.api.StartupPhase,
        override val condition: com.yuinijika.qqmodulesdk.api.HostCondition = com.yuinijika.qqmodulesdk.api.HostCondition.None,
    ) : com.yuinijika.qqmodulesdk.api.ActionMeta

    @Test
    fun groupsByPhasePreservingOrderAndFiltersProcessRole() {
        val env = testQqEnv(role = com.yuinijika.qqmodulesdk.api.ProcessRole.MAIN)
        val main = setOf(com.yuinijika.qqmodulesdk.api.ProcessRole.MAIN)
        val msf = setOf(com.yuinijika.qqmodulesdk.api.ProcessRole.MSF)
        val actions = listOf(
            Action("a", main, com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY),
            Action("b", msf, com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY),
            Action("c", main, com.yuinijika.qqmodulesdk.api.StartupPhase.CRITICAL),
            Action("d", main, com.yuinijika.qqmodulesdk.api.StartupPhase.DEFERRED),
            Action("e", main, com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY),
            Action("f", main, com.yuinijika.qqmodulesdk.api.StartupPhase.BACKGROUND),
        )
        val plan = StartupPlanner().plan(actions, env)
        assertEquals(listOf("c"), plan.critical.map { it.key })
        assertEquals(listOf("a", "e"), plan.early.map { it.key })
        assertEquals(listOf("d"), plan.deferred.map { it.key })
        assertEquals(listOf("f"), plan.background.map { it.key })
        assertEquals(5, plan.size)
        assertFalse(plan.isEmpty)
        assertEquals(listOf("a", "e"), plan.of(com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY).map { it.key })
        assertEquals(5, plan.all().size)
    }

    @Test
    fun filtersDisabledAndUnavailableActions() {
        val env = testQqEnv(versionCode = 4000L)
        val main = setOf(com.yuinijika.qqmodulesdk.api.ProcessRole.MAIN)
        val actions = listOf(
            Action("disabled", main, com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY),
            Action(
                "needsNewHost",
                main,
                com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY,
                com.yuinijika.qqmodulesdk.api.HostCondition(minQqVersionCode = 5000L),
            ),
            Action(
                "zygiskBlocked",
                main,
                com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY,
                com.yuinijika.qqmodulesdk.api.HostCondition(nonZygiskOnly = true),
            ),
            Action("ok", main, com.yuinijika.qqmodulesdk.api.StartupPhase.EARLY),
        )
        val plan = StartupPlanner().plan(
            actions = actions,
            env = env,
            framework = com.yuinijika.qqmodulesdk.api.HookFrameworkKind.ZYGISK,
            isEnabled = { it.key != "disabled" },
        )
        assertEquals(listOf("ok"), plan.early.map { it.key })
    }

    @Test
    fun emptyPlanIsEmpty() {
        val plan = StartupPlanner().plan(emptyList<Action>(), testQqEnv())
        assertTrue(plan.isEmpty)
        assertEquals(0, plan.size)
    }
}
