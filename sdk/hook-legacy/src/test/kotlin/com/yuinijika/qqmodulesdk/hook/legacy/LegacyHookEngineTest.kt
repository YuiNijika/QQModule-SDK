package com.yuinijika.qqmodulesdk.hook.legacy

import com.yuinijika.qqmodulesdk.api.HookFrameworkKind
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.hook.Chain
import com.yuinijika.qqmodulesdk.hook.HookCapability
import com.yuinijika.qqmodulesdk.hook.HookParam
import com.yuinijika.qqmodulesdk.hook.Unhook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Member

class LegacyHookEngineTest {
    private class FakeLegacyBridge(override val versionCode: Int = 93) : LegacyBridge {
        class Entry(
            val kind: String,
            val method: Member,
            val priority: Int,
            val before: ((HookParam) -> Unit)?,
            val replace: ((Chain) -> Any?)?,
        ) {
            var active: Boolean = true
        }

        val entries = mutableListOf<Entry>()
        val logs = mutableListOf<String>()
        var lastOriginalCall: Triple<Member, Any?, Array<Any?>>? = null

        private fun record(kind: String, method: Member, priority: Int, before: ((HookParam) -> Unit)?, replace: ((Chain) -> Any?)?): Unhook {
            val entry = Entry(kind, method, priority, before, replace)
            entries += entry
            return Unhook { entry.active = false }
        }

        override fun hookBefore(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
            record("before", method, priority, callback, null)

        override fun hookAfter(method: Member, priority: Int, callback: (HookParam) -> Unit): Unhook =
            record("after", method, priority, callback, null)

        override fun hookReplace(method: Member, priority: Int, callback: (Chain) -> Any?): Unhook =
            record("replace", method, priority, null, callback)

        override fun invokeOriginal(method: Member, thisObject: Any?, args: Array<Any?>): Any? {
            lastOriginalCall = Triple(method, thisObject, args)
            return "original"
        }

        override fun log(message: String) {
            logs += message
        }

        override fun log(error: Throwable) {
            logs += "throwable:${error.message}"
        }
    }

    private val method: Member = String::class.java.getDeclaredMethod("length")

    @Test
    fun reportsLegacyEngineMetadataAndCapabilities() {
        val engine = LegacyHookEngine(FakeLegacyBridge(versionCode = 93))
        assertEquals(HookFrameworkKind.LEGACY_XPOSED, engine.info.kind)
        assertEquals("93", engine.info.version)
        assertEquals(93L, engine.info.versionCode)
        assertEquals(93, engine.info.apiLevel)
        assertEquals(
            setOf(
                HookCapability.BEFORE,
                HookCapability.AFTER,
                HookCapability.REPLACE,
                HookCapability.INVOKE_ORIGIN,
                HookCapability.UNHOOK,
            ),
            engine.capabilities,
        )
        assertFalse(engine.deoptimize(method))
    }

    @Test
    fun delegatesHooksAndHonoursUnhook() {
        val bridge = FakeLegacyBridge()
        val engine = LegacyHookEngine(bridge)
        val before: (HookParam) -> Unit = {}
        val after: (HookParam) -> Unit = {}
        val replace: (Chain) -> Any? = { "replaced" }

        val u1 = engine.hookBefore(method, 7, before)
        val u2 = engine.hookAfter(method, 30, after)
        val u3 = engine.hookReplace(method, 99, replace)

        assertEquals(listOf("before", "after", "replace"), bridge.entries.map { it.kind })
        assertEquals(listOf(7, 30, 99), bridge.entries.map { it.priority })
        assertTrue(bridge.entries.all { it.method == method && it.active })
        assertEquals("replaced", bridge.entries[2].replace?.invoke(FakeChain()))

        u1.unhook()
        u2.unhook()
        u3.unhook()
        assertTrue(bridge.entries.none { it.active })
    }

    @Test
    fun invokerForwardsToBridgeOriginalCall() {
        val bridge = FakeLegacyBridge()
        val engine = LegacyHookEngine(bridge)
        val receiver = Any()
        val invoker = engine.getInvoker(method)
        assertEquals("original", invoker.invokeOrigin(receiver, "a", 2))
        assertEquals(method, bridge.lastOriginalCall?.first)
        assertEquals(receiver, bridge.lastOriginalCall?.second)
        assertEquals(listOf<Any?>("a", 2), bridge.lastOriginalCall?.third?.toList())

        invoker.invokeWithMaxPriority(100, null, "b")
        assertEquals(listOf<Any?>("b"), bridge.lastOriginalCall?.third?.toList())
    }

    @Test
    fun logForwardsMessageAndThrowable() {
        val bridge = FakeLegacyBridge()
        val engine = LegacyHookEngine(bridge)
        engine.log(LogLevel.INFO, "tag", "hello", null)
        engine.log(LogLevel.ERROR, null, "plain", IllegalStateException("bad"))
        assertEquals(listOf("tag hello", "plain", "throwable:bad"), bridge.logs)
    }

    private class FakeChain : Chain {
        override val method: Member = String::class.java.getDeclaredMethod("length")
        override val thisObject: Any? = null
        override var args: Array<Any?> = emptyArray()
        override var result: Any? = null
        override var throwable: Throwable? = null
        override fun proceed(args: Array<Any?>): Any? = result
    }
}
