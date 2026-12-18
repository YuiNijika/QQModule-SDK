package com.yuinijika.qqmodulesdk.test

import com.yuinijika.qqmodulesdk.hook.HookFailure
import com.yuinijika.qqmodulesdk.hook.HookScope
import com.yuinijika.qqmodulesdk.hook.HookStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HookDslTest {
    @Suppress("unused")
    private class Greeter {
        fun greet(name: String): String = "hello $name"
    }

    private val method = Greeter::class.java.getDeclaredMethod("greet", String::class.java)
    private val original: (Array<Any?>) -> Any? = { args -> "hello ${args[0]}" }

    @Test
    fun beforeCanRewriteArguments() {
        val engine = FakeHookEngine()
        with(HookScope(engine, "owner")) {
            method.before { param -> param.args[0] = "sdk" }
        }
        assertEquals("hello sdk", engine.dispatch(method, Greeter(), arrayOf("world"), original))
        assertEquals(1, engine.hookCount(method))
    }

    @Test
    fun afterCanRewriteResult() {
        val engine = FakeHookEngine()
        with(HookScope(engine, "owner")) {
            method.after { param -> param.result = "${param.result}!" }
        }
        assertEquals("hello world!", engine.dispatch(method, Greeter(), arrayOf("world"), original))
    }

    @Test
    fun replaceCanProceedOrShortCircuit() {
        val engine = FakeHookEngine()
        with(HookScope(engine, "owner")) {
            method.replace { chain ->
                val base = chain.proceed(arrayOf("${chain.args[0]} & co")) as String
                base.uppercase()
            }
        }
        assertEquals("HELLO WORLD & CO", engine.dispatch(method, Greeter(), arrayOf("world"), original))

        val shortCircuit = FakeHookEngine()
        with(HookScope(shortCircuit, "owner")) {
            method.replace { _ -> "fixed" }
        }
        assertEquals("fixed", shortCircuit.dispatch(method, Greeter(), arrayOf("world"), original))
    }

    @Test
    fun beforeAndAfterFailuresAreReportedAndSwallowed() {
        val engine = FakeHookEngine()
        val failures = mutableListOf<HookFailure>()
        val scope = HookScope(engine, "my_feature") { failures += it }
        with(scope) {
            method.before { throw IllegalStateException("before boom") }
            method.after { throw IllegalStateException("after boom") }
        }
        assertEquals("hello world", engine.dispatch(method, Greeter(), arrayOf("world"), original))
        assertEquals(listOf(HookStage.BEFORE, HookStage.AFTER), failures.map { it.stage })
        assertTrue(failures.all { it.owner == "my_feature" })
        assertEquals(arrayListOf("before boom", "after boom"), failures.map { it.error.message })
    }

    @Test
    fun replaceFailureIsReportedAndRethrown() {
        val engine = FakeHookEngine()
        val failures = mutableListOf<HookFailure>()
        val scope = HookScope(engine, "my_feature") { failures += it }
        with(scope) {
            method.replace { throw IllegalArgumentException("replace boom") }
        }
        try {
            engine.dispatch(method, Greeter(), arrayOf("world"), original)
            throw AssertionError("expected exception")
        } catch (expected: IllegalArgumentException) {
            assertEquals("replace boom", expected.message)
        }
        assertEquals(1, failures.size)
        assertEquals(HookStage.REPLACE, failures.single().stage)
    }

    @Test
    fun callbacksRunByPriorityAndUnhookRemovesOnlyThatCallback() {
        val engine = FakeHookEngine()
        val order = mutableListOf<String>()
        val scope = HookScope(engine, "owner")
        val unhook = with(scope) {
            method.before(priority = 1) { order += "low" }
            method.before(priority = 10) { order += "high" }
            method.after(priority = 1) { order += "after-low" }
            method.after(priority = 10) { order += "after-high" }
        }
        engine.dispatch(method, Greeter(), arrayOf("world"), original)
        // before: descending priority; after: unwind order
        assertEquals(listOf("high", "low", "after-low", "after-high"), order)

        order.clear()
        unhook.unhook()
        engine.dispatch(method, Greeter(), arrayOf("world"), original)
        // `unhook` captured the last registered callback (after-high); only it is removed.
        assertEquals(listOf("high", "low", "after-low"), order)
    }

    @Test
    fun beforeEarlyResultSkipsOriginal() {
        val engine = FakeHookEngine()
        with(HookScope(engine, "owner")) {
            method.before { param -> param.result = "cached" }
        }
        var originalCalled = false
        val out = engine.dispatch(method, Greeter(), arrayOf("world")) {
            originalCalled = true
            "unreachable"
        }
        assertEquals("cached", out)
        assertEquals(false, originalCalled)
    }
}
