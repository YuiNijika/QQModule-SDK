package com.yuinijika.qqmodulesdk.task

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TaskSchedulerTest {
    @Test
    fun runsDelayedTaskAndIsolatesErrors() {
        val errors = CopyOnWriteArrayList<String>()
        val latch = CountDownLatch(1)
        TaskScheduler(errorHandler = { name, error -> errors += "$name:${error.message}" }).use { scheduler ->
            scheduler.schedule("boom", 5L) { throw IllegalStateException("bad") }
            scheduler.schedule("ok", 10L) { latch.countDown() }
            assertTrue(latch.await(2, TimeUnit.SECONDS))
            val deadline = System.currentTimeMillis() + 2000
            while (errors.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(5)
        }
        assertEquals(listOf("boom:bad"), errors)
    }

    @Test
    fun fixedRateRunsRepeatedlyAndCanBeCancelled() {
        val runs = CopyOnWriteArrayList<Int>()
        var count = 0
        val latch = CountDownLatch(3)
        TaskScheduler().use { scheduler ->
            val handle = scheduler.scheduleAtFixedRate("repeat", 0L, 10L) {
                runs += ++count
                latch.countDown()
            }
            assertTrue(latch.await(2, TimeUnit.SECONDS))
            handle.cancel()
            handle.cancel()
            Thread.sleep(50)
            val snapshot = runs.size
            Thread.sleep(40)
            assertEquals(snapshot, runs.size)
        }
    }
}
