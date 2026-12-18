package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ActionMeta
import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.HostEnv
import com.yuinijika.qqmodulesdk.api.StartupPhase

/** Actions grouped by startup phase for one host process. */
public data class StartupPlan<T : ActionMeta>(
    public val critical: List<T> = emptyList(),
    public val early: List<T> = emptyList(),
    public val deferred: List<T> = emptyList(),
    public val background: List<T> = emptyList(),
) {
    public val isEmpty: Boolean
        get() = critical.isEmpty() && early.isEmpty() && deferred.isEmpty() && background.isEmpty()

    public val size: Int
        get() = critical.size + early.size + deferred.size + background.size

    public fun of(phase: StartupPhase): List<T> = when (phase) {
        StartupPhase.CRITICAL -> critical
        StartupPhase.EARLY -> early
        StartupPhase.DEFERRED -> deferred
        StartupPhase.BACKGROUND -> background
    }

    public fun all(): List<T> = critical + early + deferred + background
}

/**
 * Decides which actions should run in the current process and groups them by
 * phase. Planning is pure: it never instantiates or installs an action.
 *
 * Order follows the input list. Process filtering, enablement and availability
 * conditions are all evaluated here so scheduling code only deals with phases.
 */
public class StartupPlanner {
    public fun <T : ActionMeta> plan(
        actions: List<T>,
        env: HostEnv,
        framework: HookFrameworkKind = HookFrameworkKind.OTHER,
        isEnabled: (T) -> Boolean = { true },
    ): StartupPlan<T> {
        val critical = ArrayList<T>()
        val early = ArrayList<T>()
        val deferred = ArrayList<T>()
        val background = ArrayList<T>()
        for (action in actions) {
            if (env.processRole !in action.roles) continue
            if (!isEnabled(action)) continue
            if (!action.condition.evaluate(env, framework)) continue
            when (action.phase) {
                StartupPhase.CRITICAL -> critical += action
                StartupPhase.EARLY -> early += action
                StartupPhase.DEFERRED -> deferred += action
                StartupPhase.BACKGROUND -> background += action
            }
        }
        return StartupPlan(critical, early, deferred, background)
    }
}
