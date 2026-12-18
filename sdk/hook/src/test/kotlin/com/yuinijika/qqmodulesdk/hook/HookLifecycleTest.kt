package com.yuinijika.qqmodulesdk.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class HookLifecycleTest {
    private class TestLifecycle {
        val installs = AtomicInteger(0)
        val uninstalls = AtomicInteger(0)
        var acceptInstall = true

        val lifecycle = HookLifecycle<String, Int, String>(
            createPayload = { key -> "payload:$key" },
            install = {
                if (!acceptInstall) return@HookLifecycle false
                installs.incrementAndGet()
                true
            },
            uninstall = {
                uninstalls.incrementAndGet()
                true
            },
            order = Comparator { a, b -> b.compareTo(a) },
        )
    }

    @Test
    fun firstRegistrationInstallsAndLastRemovalUninstalls() {
        val t = TestLifecycle()
        val unhook1 = t.lifecycle.register("m", 1)
        val unhook2 = t.lifecycle.register("m", 5)
        assertNotNull(unhook1)
        assertNotNull(unhook2)
        assertEquals(1, t.installs.get())
        assertEquals(0, t.uninstalls.get())
        assertEquals(listOf(5, 1), t.lifecycle.callbacks("m"))
        assertEquals(1, t.lifecycle.activeCount())

        unhook1!!.unhook()
        assertEquals(listOf(5), t.lifecycle.callbacks("m"))
        assertEquals(0, t.uninstalls.get())

        unhook1.unhook() // idempotent
        assertEquals(listOf(5), t.lifecycle.callbacks("m"))

        unhook2!!.unhook()
        assertEquals(0, t.lifecycle.activeCount())
        assertEquals(1, t.uninstalls.get())
    }

    @Test
    fun failedInstallReturnsNullAndLeavesNoSlot() {
        val t = TestLifecycle()
        t.acceptInstall = false
        assertNull(t.lifecycle.register("m", 1))
        assertEquals(0, t.lifecycle.activeCount())
        assertEquals(0, t.uninstalls.get())
    }

    @Test
    fun throwingInstallRollsBackSlot() {
        val lifecycle = HookLifecycle<String, Int, String>(
            createPayload = { it },
            install = { throw IllegalStateException("boom") },
            uninstall = { true },
            order = Comparator { a, b -> a - b },
        )
        try {
            lifecycle.register("m", 1)
            throw AssertionError("expected exception")
        } catch (expected: IllegalStateException) {
            assertEquals("boom", expected.message)
        }
        assertEquals(0, lifecycle.activeCount())
    }

    @Test
    fun slotsAreIsolatedByKeyAndLookupByIdWorks() {
        val t = TestLifecycle()
        val a = t.lifecycle.register("a", 1)!!
        val b = t.lifecycle.register("b", 2)!!
        assertEquals(2, t.installs.get())
        assertEquals(2, t.lifecycle.activeCount())
        val slotA = t.lifecycle.slot("a")
        assertNotNull(slotA)
        assertEquals(slotA, t.lifecycle.slotById(slotA!!.id))
        assertEquals("payload:a", slotA.payload)
        a.unhook()
        b.unhook()
        assertEquals(2, t.uninstalls.get())
    }

    @Test
    fun concurrentRegistrationsShareOneUnderlyingInstall() {
        val t = TestLifecycle()
        val threads = 16
        val perThread = 25
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val unhooks = java.util.concurrent.ConcurrentLinkedQueue<Unhook>()
        repeat(threads) {
            pool.execute {
                start.await()
                repeat(perThread) {
                    t.lifecycle.register("m", it)?.let(unhooks::add)
                }
                done.countDown()
            }
        }
        start.countDown()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(1, t.installs.get())
        assertEquals(threads * perThread, t.lifecycle.callbacks("m").size)
        unhooks.forEach { it.unhook() }
        assertEquals(0, t.lifecycle.activeCount())
        assertEquals(1, t.uninstalls.get())
    }

    @Test
    fun uninstallAllClearsEverything() {
        val t = TestLifecycle()
        t.lifecycle.register("a", 1)
        t.lifecycle.register("b", 2)
        assertEquals(2, t.lifecycle.uninstallAll())
        assertEquals(0, t.lifecycle.activeCount())
    }
}
