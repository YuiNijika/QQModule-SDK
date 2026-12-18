package com.yuinijika.qqmodulesdk.core

import com.yuinijika.qqmodulesdk.api.ProcessRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ProcessRoleAndGateTest {
    @Test
    fun resolvesKnownProcessSuffixes() {
        val pkg = "com.tencent.mobileqq"
        assertEquals(ProcessRole.MAIN, ProcessRoleResolver.resolve(pkg, pkg))
        assertEquals(ProcessRole.MSF, ProcessRoleResolver.resolve(pkg, "$pkg:MSF"))
        assertEquals(ProcessRole.TOOL, ProcessRoleResolver.resolve(pkg, "$pkg:tool"))
        assertEquals(ProcessRole.OPENSDK, ProcessRoleResolver.resolve(pkg, "$pkg:openSdk"))
        assertEquals(ProcessRole.QZONE, ProcessRoleResolver.resolve(pkg, "$pkg:qzone1"))
        assertEquals(ProcessRole.QZONE, ProcessRoleResolver.resolve(pkg, "$pkg:qzonelive"))
        assertEquals(ProcessRole.QQFAV, ProcessRoleResolver.resolve(pkg, "$pkg:qqfav"))
        assertEquals(ProcessRole.OTHER, ProcessRoleResolver.resolve(pkg, "$pkg:mini"))
        assertEquals(ProcessRole.OTHER, ProcessRoleResolver.resolve(pkg, "com.other.process"))
        assertEquals(ProcessRole.OTHER, ProcessRoleResolver.resolve(pkg, "$pkg:"))
        assertEquals(ProcessRole.OTHER, ProcessRoleResolver.resolve(pkg, ""))
    }

    @Test
    fun firstFrameGateCompletesOnce() {
        val gate = FirstFrameGate()
        assertFalse(gate.isCompleted)
        assertTrue(gate.complete(FirstFrameReason.FRAME_COMMITTED, 10L))
        assertFalse(gate.complete(FirstFrameReason.TIMEOUT, 20L))
        assertFalse(gate.complete(FirstFrameReason.UNAVAILABLE, 30L))
        assertTrue(gate.isCompleted)
        assertEquals(FirstFrameReason.FRAME_COMMITTED, gate.completion?.reason)
        assertEquals(10L, gate.completion?.timestampNanos)
        gate.reset()
        assertFalse(gate.isCompleted)
        assertTrue(gate.complete(FirstFrameReason.TIMEOUT, 40L))
    }

    @Test
    fun firstFrameGateIsThreadSafe() {
        val gate = FirstFrameGate()
        val threads = 16
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val successes = AtomicInteger(0)
        repeat(threads) { index ->
            pool.execute {
                start.await()
                if (gate.complete(if (index % 2 == 0) FirstFrameReason.FRAME_COMMITTED else FirstFrameReason.TIMEOUT, index.toLong())) {
                    successes.incrementAndGet()
                }
                done.countDown()
            }
        }
        start.countDown()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(1, successes.get())
    }
}
