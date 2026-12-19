package com.yuinijika.qqmodulesdk.runtime

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.ViewTreeObserver
import com.yuinijika.qqmodulesdk.core.FirstFrameCompletion
import com.yuinijika.qqmodulesdk.core.FirstFrameGate
import com.yuinijika.qqmodulesdk.core.FirstFrameReason

/**
 * Observes the first draw of the given [Activity] and completes [gate] once.
 * Falls back to [FirstFrameReason.TIMEOUT] after [timeoutMillis] or
 * [FirstFrameReason.UNAVAILABLE] when the window is not ready yet.
 */
public class AndroidFirstFrameAwaiter(
    private val activity: Activity,
    private val gate: FirstFrameGate = FirstFrameGate(),
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    private val onComplete: (FirstFrameCompletion) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var drawListener: ViewTreeObserver.OnDrawListener? = null

    private val timeoutRunnable = Runnable { finish(FirstFrameReason.TIMEOUT) }

    public fun start() {
        if (gate.isCompleted) return
        val decorView = activity.window?.decorView
        if (decorView == null) {
            finish(FirstFrameReason.UNAVAILABLE)
            return
        }
        val listener = ViewTreeObserver.OnDrawListener { finish(FirstFrameReason.DRAW_COMPLETED) }
        drawListener = listener
        val attached = runCatching { decorView.viewTreeObserver.addOnDrawListener(listener) }.isSuccess
        if (!attached) {
            drawListener = null
            finish(FirstFrameReason.UNAVAILABLE)
            return
        }
        handler.postDelayed(timeoutRunnable, timeoutMillis.coerceAtLeast(0L))
    }

    public fun cancel() {
        handler.removeCallbacks(timeoutRunnable)
        removeDrawListener()
    }

    private fun finish(reason: FirstFrameReason) {
        if (!gate.complete(reason)) return
        handler.removeCallbacks(timeoutRunnable)
        removeDrawListener()
        gate.completion?.let { completion -> runCatching { onComplete(completion) } }
    }

    private fun removeDrawListener() {
        val listener = drawListener ?: return
        drawListener = null
        val decorView = activity.window?.decorView ?: return
        runCatching { decorView.viewTreeObserver.removeOnDrawListener(listener) }
    }

    public companion object {
        public const val DEFAULT_TIMEOUT_MILLIS: Long = 4_000L
    }
}
