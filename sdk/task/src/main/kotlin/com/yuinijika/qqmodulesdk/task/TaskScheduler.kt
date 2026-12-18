package com.yuinijika.qqmodulesdk.task

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Handle for cancelling a scheduled task. Cancelling is idempotent. */
public fun interface TaskHandle {
    public fun cancel()
}

/**
 * Lightweight scheduler for module background work with per-task error isolation.
 * Tasks run on daemon threads so they never keep the host process alive.
 */
public class TaskScheduler(
    private val errorHandler: (taskName: String, error: Throwable) -> Unit = { _, _ -> },
    private val executor: ScheduledExecutorService = Executors.newScheduledThreadPool(1) { runnable ->
        Thread(runnable, "qq-module-sdk-task-${THREAD_IDS.incrementAndGet()}").apply { isDaemon = true }
    },
) : AutoCloseable {
    public fun schedule(name: String, delayMillis: Long, action: () -> Unit): TaskHandle {
        val future = executor.schedule(
            { runSafely(name, action) },
            delayMillis.coerceAtLeast(0L),
            TimeUnit.MILLISECONDS,
        )
        return TaskHandle { future.cancel(false) }
    }

    public fun scheduleAtFixedRate(
        name: String,
        initialDelayMillis: Long,
        periodMillis: Long,
        action: () -> Unit,
    ): TaskHandle {
        require(periodMillis > 0L) { "periodMillis must be positive" }
        val future = executor.scheduleAtFixedRate(
            { runSafely(name, action) },
            initialDelayMillis.coerceAtLeast(0L),
            periodMillis,
            TimeUnit.MILLISECONDS,
        )
        return TaskHandle { future.cancel(false) }
    }

    private fun runSafely(name: String, action: () -> Unit) {
        try {
            action()
        } catch (t: Throwable) {
            runCatching { errorHandler(name, t) }
        }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private companion object {
        val THREAD_IDS: AtomicInteger = AtomicInteger(1)
    }
}
