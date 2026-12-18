package com.yuinijika.qqmodulesdk.test

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.hook.Chain
import com.yuinijika.qqmodulesdk.hook.EngineInfo
import com.yuinijika.qqmodulesdk.hook.HookCapability
import com.yuinijika.qqmodulesdk.hook.HookEngine
import com.yuinijika.qqmodulesdk.hook.HookParam
import com.yuinijika.qqmodulesdk.hook.Invoker
import com.yuinijika.qqmodulesdk.hook.SimpleHookParam
import com.yuinijika.qqmodulesdk.hook.Unhook
import java.lang.reflect.Member
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory [HookEngine] used by JVM tests. It records callbacks and can simulate
 * an invocation through [dispatch], following the same before/after/replace
 * ordering rules the real engines are expected to satisfy.
 */
public class FakeHookEngine(
    info: EngineInfo = EngineInfo(
        kind = HookFrameworkKind.LEGACY_XPOSED,
        name = "FakeHookEngine",
        version = "1.0.0",
        versionCode = 1L,
        apiLevel = 82,
    ),
) : HookEngine {
    override val info: EngineInfo = info
    override val capabilities: Set<HookCapability> = setOf(
        HookCapability.BEFORE,
        HookCapability.AFTER,
        HookCapability.REPLACE,
        HookCapability.INVOKE_ORIGIN,
        HookCapability.UNHOOK,
    )

    /** Callback exceptions swallowed by the simulated engine. */
    public val callbackErrors: CopyOnWriteArrayList<Throwable> = CopyOnWriteArrayList()

    /** Log records captured from [log]. */
    public val logRecords: CopyOnWriteArrayList<String> = CopyOnWriteArrayList()

    private class Entry(
        val id: Long,
        val method: Member,
        val capability: HookCapability,
        val priority: Int,
        val sequence: Long,
        val before: ((HookParam) -> Unit)?,
        val after: ((HookParam) -> Unit)?,
        val replace: ((Chain) -> Any?)?,
    ) {
        @Volatile
        var active: Boolean = true
    }

    private val ids = AtomicLong(0L)
    private val sequences = AtomicLong(0L)
    private val entries = CopyOnWriteArrayList<Entry>()
    private val invokers = ConcurrentHashMap<Member, (Any?, Array<Any?>) -> Any?>()

    override fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
        add(Entry(ids.incrementAndGet(), method, HookCapability.BEFORE, priority, sequences.incrementAndGet(), callback, null, null))

    override fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
        add(Entry(ids.incrementAndGet(), method, HookCapability.AFTER, priority, sequences.incrementAndGet(), null, callback, null))

    override fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook =
        add(Entry(ids.incrementAndGet(), method, HookCapability.REPLACE, priority, sequences.incrementAndGet(), null, null, callback))

    private fun add(entry: Entry): Unhook {
        entries.add(entry)
        return Unhook {
            entry.active = false
            entries.remove(entry)
        }
    }

    public fun hookCount(method: Member? = null): Int =
        entries.count { it.active && (method == null || it.method == method) }

    public fun clear(): Unit {
        entries.forEach { it.active = false }
        entries.clear()
    }

    /** Registers the original implementation used by [getInvoker]. */
    public fun registerInvoker(method: Member, block: (Any?, Array<Any?>) -> Any?) {
        invokers[method] = block
    }

    override fun getInvoker(method: Member): Invoker? {
        val block = invokers[method] ?: return null
        return object : Invoker {
            override fun invokeOrigin(thisObject: Any?, vararg args: Any?): Any? = block(thisObject, arrayOf(*args))

            override fun invokeWithMaxPriority(maxPriority: Int, thisObject: Any?, vararg args: Any?): Any? =
                block(thisObject, arrayOf(*args))
        }
    }

    override fun deoptimize(method: Member): Boolean = true

    override fun log(level: LogLevel, tag: String?, message: String, error: Throwable?) {
        logRecords += "${level.name}/$tag: $message"
    }

    /**
     * Simulates one call to [method]. Before callbacks run in descending priority
     * order, then the replacement chain or [invokeOriginal], then after callbacks
     * in reverse order. A non-null result or throwable set by a before callback
     * skips the replacement/original call.
     */
    public fun dispatch(
        method: Member,
        thisObject: Any?,
        args: Array<Any?>,
        invokeOriginal: (Array<Any?>) -> Any?,
    ): Any? {
        val param = SimpleHookParam(method, thisObject, args.copyOf())
        val matching = entries.filter { it.active && it.method == method }
        val beforeHooks = matching
            .filter { it.capability == HookCapability.BEFORE }
            .sortedWith(compareByDescending<Entry> { it.priority }.thenBy { it.sequence })
        for (entry in beforeHooks) {
            if (!entry.active) continue
            try {
                entry.before?.invoke(param)
            } catch (t: Throwable) {
                callbackErrors += t
            }
        }
        val earlyOutcome = param.result != null || param.throwable != null
        if (!earlyOutcome) {
            val replaceHooks = matching
                .filter { it.capability == HookCapability.REPLACE }
                .sortedWith(compareByDescending<Entry> { it.priority }.thenBy { it.sequence })
            if (replaceHooks.isEmpty()) {
                try {
                    param.result = invokeOriginal(param.args)
                } catch (t: Throwable) {
                    param.throwable = t
                }
            } else {
                val chain = ChainImpl(param, replaceHooks, 0, thisObject, invokeOriginal)
                try {
                    val value = chain.proceed(param.args)
                    param.result = value
                    param.args = chain.args
                } catch (t: Throwable) {
                    param.throwable = t
                }
            }
        }
        val afterHooks = matching
            .filter { it.capability == HookCapability.AFTER }
            .sortedWith(compareBy<Entry> { it.priority }.thenByDescending { it.sequence })
        for (entry in afterHooks) {
            if (!entry.active) continue
            try {
                entry.after?.invoke(param)
            } catch (t: Throwable) {
                callbackErrors += t
            }
        }
        param.throwable?.let { throw it }
        return param.result
    }

    private class ChainImpl(
        private val param: HookParam,
        private val replaces: List<Entry>,
        private val index: Int,
        override val thisObject: Any?,
        private val invokeOriginal: (Array<Any?>) -> Any?,
    ) : Chain {
        override val method: Member get() = param.method
        override var args: Array<Any?> = param.args
        override var result: Any? = param.result
        override var throwable: Throwable? = param.throwable

        override fun proceed(args: Array<Any?>): Any? {
            this.args = args
            val value = if (index < replaces.size) {
                replaces[index].replace!!.invoke(ChainImpl(param, replaces, index + 1, thisObject, invokeOriginal).also {
                    it.args = args
                })
            } else {
                invokeOriginal(args)
            }
            this.result = value
            return value
        }
    }
}
