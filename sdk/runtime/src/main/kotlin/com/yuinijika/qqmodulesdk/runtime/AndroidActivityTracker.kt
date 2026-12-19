package com.yuinijika.qqmodulesdk.runtime

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tracks resumed activities through public [Application.ActivityLifecycleCallbacks]
 * instead of hooking framework methods. Used to obtain the first activity for
 * [AndroidFirstFrameAwaiter] and the current top activity for host UI helpers.
 */
public class AndroidActivityTracker(
    private val application: Application,
) : Application.ActivityLifecycleCallbacks {
    @Volatile
    private var top: Activity? = null

    @Volatile
    private var first: Activity? = null

    private val firstListeners = CopyOnWriteArrayList<(Activity) -> Unit>()

    public fun install(): Boolean = runCatching {
        application.registerActivityLifecycleCallbacks(this)
        true
    }.getOrDefault(false)

    public fun topActivity(): Activity? = top

    public fun firstActivity(): Activity? = first

    /** Invokes [onFirst] immediately when an activity was already resumed, otherwise on the first resume. */
    public fun awaitFirstResumed(onFirst: (Activity) -> Unit) {
        val existing = first
        if (existing != null) {
            runCatching { onFirst(existing) }
            return
        }
        firstListeners += onFirst
        val raced = first
        if (raced != null && firstListeners.remove(onFirst)) {
            runCatching { onFirst(raced) }
        }
    }

    override fun onActivityResumed(activity: Activity) {
        top = activity
        if (first == null) {
            first = activity
            val listeners = firstListeners.toList()
            firstListeners.clear()
            listeners.forEach { listener -> runCatching { listener(activity) } }
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (top === activity) top = null
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (top === activity) top = null
        if (first === activity) first = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
