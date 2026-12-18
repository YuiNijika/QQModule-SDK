package com.yuinijika.qqmodulesdk.hook.libxposed

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.hook.Chain
import com.yuinijika.qqmodulesdk.hook.EngineInfo
import com.yuinijika.qqmodulesdk.hook.HookCapability
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookParam
import com.yuinijika.qqmodulesdk.hook.Invoker
import com.yuinijika.qqmodulesdk.hook.Unhook
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Member
import java.lang.reflect.Method

/**
 * [HookEngine] implementation over the libxposed API (101/102).
 *
 * The [XposedInterface] instance is supplied by the module entry point, which keeps
 * this engine free of any assumption about how the framework was loaded.
 */
public class LibxposedHookEngine(
    private val base: XposedInterface,
) : HookEngine {
    override val info: EngineInfo = EngineInfo(
        kind = HookFrameworkKind.LIBXPOSED,
        name = base.frameworkName,
        version = base.frameworkVersion,
        versionCode = base.frameworkVersionCode,
        apiLevel = base.apiVersion,
    )

    override val capabilities: Set<HookCapability> = setOf(
        HookCapability.BEFORE,
        HookCapability.AFTER,
        HookCapability.REPLACE,
        HookCapability.INVOKE_ORIGIN,
        HookCapability.DEOPTIMIZE,
        HookCapability.UNHOOK,
    )

    private fun executableOf(method: Member): Executable =
        method as? Executable ?: throw IllegalArgumentException("libxposed only supports Executable members: $method")

    override fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook {
        val handle = base.hook(executableOf(method)).setPriority(priority).intercept { chain ->
            val param = LibxposedParam(chain)
            callback(param)
            if (param.returnsEarly) {
                param.throwable?.let { throw it }
                param.result
            } else {
                chain.proceed(param.args)
            }
        }
        return Unhook { handle.unhook() }
    }

    override fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook {
        val handle = base.hook(executableOf(method)).setPriority(priority).intercept { chain ->
            val param = LibxposedParam(chain)
            try {
                param.result = chain.proceed(chain.args.toTypedArray())
            } catch (t: Throwable) {
                param.throwable = t
            }
            callback(param)
            param.throwable?.let { throw it }
            param.result
        }
        return Unhook { handle.unhook() }
    }

    override fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook {
        val handle = base.hook(executableOf(method)).setPriority(priority).intercept { chain ->
            callback(LibxposedChain(chain))
        }
        return Unhook { handle.unhook() }
    }

    override fun getInvoker(method: Member): Invoker = object : Invoker {
        override fun invokeOrigin(thisObject: Any?, vararg args: Any?): Any? =
            invokeWithType(XposedInterface.Invoker.Type.ORIGIN, thisObject, args)

        override fun invokeWithMaxPriority(maxPriority: Int, thisObject: Any?, vararg args: Any?): Any? =
            invokeWithType(XposedInterface.Invoker.Type.Chain(maxPriority), thisObject, args)

        private fun invokeWithType(
            type: XposedInterface.Invoker.Type,
            thisObject: Any?,
            args: Array<out Any?>,
        ): Any? = when (val target = method) {
            is Method -> base.getInvoker(target).setType(type).invoke(thisObject, *args)
            is Constructor<*> -> {
                val invoker = base.getInvoker(target).setType(type)
                if (thisObject == null) invoker.newInstance(*args) else invoker.invoke(thisObject, *args)
            }
            else -> throw IllegalArgumentException("Unsupported member type: $target")
        }
    }

    override fun deoptimize(method: Member): Boolean = when (method) {
        is Executable -> base.deoptimize(method)
        else -> false
    }

    override fun log(level: LogLevel, tag: String?, message: String, error: Throwable?) {
        val priority = when (level) {
            LogLevel.VERBOSE -> 2
            LogLevel.DEBUG -> 3
            LogLevel.INFO -> 4
            LogLevel.WARN -> 5
            LogLevel.ERROR -> 6
        }
        if (error == null) {
            base.log(priority, tag, message)
        } else {
            base.log(priority, tag, message, error)
        }
    }
}

private class LibxposedParam(
    private val chain: XposedInterface.Chain,
) : HookParam {
    override val method: Member get() = chain.executable
    override val thisObject: Any? get() = chain.thisObject
    override var args: Array<Any?> = chain.args.toTypedArray()

    /** True once a callback assigned [result] or [throwable], requesting an early return. */
    var returnsEarly: Boolean = false
        private set

    override var result: Any? = null
        set(value) {
            field = value
            returnsEarly = true
            if (value != null) throwable = null
        }

    override var throwable: Throwable? = null
        set(value) {
            field = value
            returnsEarly = true
            if (value != null) result = null
        }
}

private class LibxposedChain(
    private val chain: XposedInterface.Chain,
) : Chain {
    override val method: Member get() = chain.executable
    override val thisObject: Any? get() = chain.thisObject
    override var args: Array<Any?> = chain.args.toTypedArray()
    override var result: Any? = null
    override var throwable: Throwable? = null

    override fun proceed(args: Array<Any?>): Any? {
        this.args = args
        val value = chain.proceed(args)
        this.result = value
        return value
    }
}
