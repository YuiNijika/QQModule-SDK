package com.yuinijika.qqmodulesdk.runtime

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Process-local dispatchers and coroutine scope for module background work.
 * Exceptions in launched coroutines are isolated and forwarded to [errorHandler].
 */
public class ModuleScope(
    private val errorHandler: (String, Throwable) -> Unit = { _, _ -> },
    mainDispatcher: CoroutineDispatcher? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AutoCloseable {
    private val usesPlatformMain: Boolean = mainDispatcher == null
    public val main: CoroutineDispatcher = mainDispatcher ?: Dispatchers.Main.immediate
    private val job: Job = SupervisorJob()
    private val exceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { context, error ->
        runCatching { errorHandler(context[CoroutineName]?.name ?: "coroutine", error) }
    }
    public val scope: CoroutineScope = CoroutineScope(job + exceptionHandler + defaultDispatcher)
    private val mainHandler: Handler? by lazy {
        if (usesPlatformMain) Handler(Looper.getMainLooper()) else null
    }

    public fun launchMain(name: String = "main", block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(main + CoroutineName(name)) { block() }

    public fun launchIo(name: String = "io", block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(ioDispatcher + CoroutineName(name)) { block() }

    public fun launchDefault(name: String = "default", block: suspend CoroutineScope.() -> Unit): Job =
        scope.launch(defaultDispatcher + CoroutineName(name)) { block() }

    public fun postMain(block: () -> Unit): Boolean {
        if (!job.isActive) return false
        val handler = mainHandler
        if (handler != null) {
            return handler.post { runCatching(block) }
        }
        return runCatching {
            scope.launch(main) { block() }
            true
        }.getOrDefault(false)
    }

    public val isActive: Boolean get() = job.isActive

    override fun close() {
        job.cancel()
        mainHandler?.removeCallbacksAndMessages(null)
    }
}
