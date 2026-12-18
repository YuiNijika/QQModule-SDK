package com.yuinijika.qqmodulesdk.hook.legacy

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.hook.Chain
import com.yuinijika.qqmodulesdk.hook.EngineInfo
import com.yuinijika.qqmodulesdk.hook.HookCapability
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookParam
import com.yuinijika.qqmodulesdk.hook.Invoker
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Member

/**
 * Thin seam over the static legacy Xposed API so the engine can be unit-tested
 * without an Xposed runtime and alternative legacy bridges can be plugged in.
 */
public interface LegacyBridge {
    public val versionCode: Int

    public fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook
    public fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook
    public fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook

    public fun invokeOriginal(method: Member, thisObject: Any?, args: Array<Any?>): Any?

    public fun log(message: String)
    public fun log(error: Throwable)
}

/**
 * [HookEngine] implementation for the legacy Xposed API (API 82).
 *
 * Legacy Xposed has no replacement chain priority control, so
 * [Invoker.invokeWithMaxPriority] falls back to the original invocation.
 */
public class LegacyHookEngine(
    private val bridge: LegacyBridge = XposedLegacyBridge(),
) : HookEngine {
    override val info: EngineInfo = EngineInfo(
        kind = HookFrameworkKind.LEGACY_XPOSED,
        name = "Legacy Xposed",
        version = bridge.versionCode.toString(),
        versionCode = bridge.versionCode.toLong(),
        apiLevel = bridge.versionCode,
    )

    override val capabilities: Set<HookCapability> = setOf(
        HookCapability.BEFORE,
        HookCapability.AFTER,
        HookCapability.REPLACE,
        HookCapability.INVOKE_ORIGIN,
        HookCapability.UNHOOK,
    )

    override fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
        bridge.hookBefore(method, priority, callback)

    override fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
        bridge.hookAfter(method, priority, callback)

    override fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook =
        bridge.hookReplace(method, priority, callback)

    override fun getInvoker(method: Member): Invoker = object : Invoker {
        override fun invokeOrigin(thisObject: Any?, vararg args: Any?): Any? =
            bridge.invokeOriginal(method, thisObject, arrayOf(*args))

        override fun invokeWithMaxPriority(maxPriority: Int, thisObject: Any?, vararg args: Any?): Any? =
            bridge.invokeOriginal(method, thisObject, arrayOf(*args))
    }

    override fun deoptimize(method: Member): Boolean = false

    override fun log(level: LogLevel, tag: String?, message: String, error: Throwable?) {
        bridge.log(if (tag.isNullOrEmpty()) message else "$tag $message")
        error?.let(bridge::log)
    }
}
