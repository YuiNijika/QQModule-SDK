package com.yuinijika.qqmodulesdk.hook

import java.lang.reflect.Member

/** Stage at which a hook callback failed. */
public enum class HookStage {
    BEFORE,
    AFTER,
    REPLACE,
}

/** Error record passed to a [HookScope] error sink. */
public data class HookFailure(
    public val owner: String?,
    public val method: Member,
    public val stage: HookStage,
    public val error: Throwable,
)

/**
 * Engine-bound hook DSL with callback error isolation.
 *
 * ```kotlin
 * val scope = HookScope(engine, owner = "my_feature")
 * with(scope) {
 *     method.before { param -> param.args[0] = "x" }
 *     method.after { param -> ... }
 *     method.replace { chain -> chain.proceed() }
 * }
 * ```
 *
 * Exceptions thrown by `before` / `after` callbacks are reported to [onError] and
 * swallowed so they never break the host. Exceptions thrown by `replace` callbacks
 * are reported and rethrown, matching engine replacement semantics.
 */
public class HookScope(
    public val engine: HookEngine,
    public val owner: String? = null,
    private val onError: (HookFailure) -> Unit = {},
) {
    private fun report(method: Member, stage: HookStage, error: Throwable) {
        runCatching { onError(HookFailure(owner, method, stage, error)) }
    }

    public fun Member.before(
        priority: Int = HookEngine.DEFAULT_PRIORITY,
        block: (HookParam) -> Unit,
    ): Unhook {
        val target = this
        return engine.hookBefore(target, priority) { param ->
            try {
                block(param)
            } catch (t: Throwable) {
                report(target, HookStage.BEFORE, t)
            }
        }
    }

    public fun Member.after(
        priority: Int = HookEngine.DEFAULT_PRIORITY,
        block: (HookParam) -> Unit,
    ): Unhook {
        val target = this
        return engine.hookAfter(target, priority) { param ->
            try {
                block(param)
            } catch (t: Throwable) {
                report(target, HookStage.AFTER, t)
            }
        }
    }

    public fun Member.replace(
        priority: Int = HookEngine.DEFAULT_PRIORITY,
        block: (Chain) -> Any?,
    ): Unhook {
        val target = this
        return engine.hookReplace(target, priority) { chain ->
            try {
                block(chain)
            } catch (t: Throwable) {
                report(target, HookStage.REPLACE, t)
                throw t
            }
        }
    }
}
