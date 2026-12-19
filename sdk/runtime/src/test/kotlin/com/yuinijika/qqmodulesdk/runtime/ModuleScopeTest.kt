package com.yuinijika.qqmodulesdk.runtime

import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ModuleScopeTest {
    @Test
    fun dispatchesWorkAndIsolatesFailures() {
        val errors = CopyOnWriteArrayList<String>()
        val scope = ModuleScope(
            errorHandler = { name, error -> errors += "$name:${error.message}" },
            mainDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
            defaultDispatcher = Dispatchers.Unconfined,
        )
        val latch = CountDownLatch(1)
        val order = CopyOnWriteArrayList<String>()
        scope.launchIo("io") {
            order += "io"
            latch.countDown()
        }
        assertTrue(latch.await(2, TimeUnit.SECONDS))
        scope.launchMain("boom") { throw IllegalStateException("bad") }
        scope.launchDefault("ok") { order += "default" }
        assertTrue(order.contains("io"))
        assertTrue(order.contains("default"))
        assertEquals(listOf("boom:bad"), errors.toList())
        assertTrue(scope.isActive)
        scope.close()
        assertFalse(scope.isActive)
        assertFalse(scope.postMain { order += "after-close" })
    }
}
