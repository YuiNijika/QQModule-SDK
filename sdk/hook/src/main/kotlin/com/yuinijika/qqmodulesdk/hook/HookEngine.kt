package com.yuinijika.qqmodulesdk.hook

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import java.lang.reflect.Member

/** Handle that removes one registered hook callback. Calling it more than once is a no-op. */
public fun interface Unhook {
    public fun unhook()
}

/** Invokes the original implementation of a hooked method. */
public interface Invoker {
    public fun invokeOrigin(thisObject: Any?, vararg args: Any?): Any?
    public fun invokeWithMaxPriority(maxPriority: Int, thisObject: Any?, vararg args: Any?): Any?
}

/** Mutable view of a hooked invocation handed to callbacks. */
public interface HookParam {
    public val method: Member
    public val thisObject: Any?
    public var args: Array<Any?>
    public var result: Any?
    public var throwable: Throwable?
}

/** Wraps the original call inside a replacement hook. */
public interface Chain : HookParam {
    public fun proceed(args: Array<Any?> = this.args): Any?
}

/** Reusable [HookParam] implementation, mainly for engine implementations and tests. */
public class SimpleHookParam(
    override val method: Member,
    override val thisObject: Any?,
    override var args: Array<Any?>,
    override var result: Any? = null,
    override var throwable: Throwable? = null,
) : HookParam

/** Optional capabilities declared by a hook engine. */
public enum class HookCapability {
    BEFORE,
    AFTER,
    REPLACE,
    INVOKE_ORIGIN,
    DEOPTIMIZE,
    UNHOOK,
}

/** Identification of the hook framework that backs an engine. */
public data class EngineInfo(
    public val kind: HookFrameworkKind,
    public val name: String,
    public val version: String = "",
    public val versionCode: Long = 0L,
    public val apiLevel: Int = 0,
)

/**
 * Framework-agnostic hook contract. Implementations live in separate modules
 * (`sdk-hook-legacy`, `sdk-hook-libxposed`, ...) so that the rest of the SDK only
 * depends on this interface.
 */
public interface HookEngine {
    public val info: EngineInfo
    public val capabilities: Set<HookCapability>

    public fun onApplicationCreate() {}

    public fun hookBefore(
        method: Member,
        priority: Int = DEFAULT_PRIORITY,
        callback: (HookParam) -> Unit,
    ): Unhook

    public fun hookAfter(
        method: Member,
        priority: Int = DEFAULT_PRIORITY,
        callback: (HookParam) -> Unit,
    ): Unhook

    public fun hookReplace(
        method: Member,
        priority: Int = DEFAULT_PRIORITY,
        callback: (Chain) -> Any?,
    ): Unhook

    /** Returns an invoker for [method], or `null` when the engine cannot invoke originals. */
    public fun getInvoker(method: Member): Invoker? = null

    /** Requests deoptimization of [method]; returns `false` when unsupported. */
    public fun deoptimize(method: Member): Boolean = false

    public fun log(level: LogLevel, tag: String?, message: String, error: Throwable? = null) = Unit

    public companion object {
        public const val DEFAULT_PRIORITY: Int = 50
    }
}
