package com.yuinijika.qqmodulesdk.runtime

import android.content.Context

/** Resolves host resources by name so modules avoid repeating `getIdentifier` boilerplate. */
public object HostResources {
    public fun string(context: Context, name: String): String? {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        if (id == 0) return null
        return runCatching { context.getString(id) }.getOrNull()
    }

    public fun drawableId(context: Context, name: String): Int =
        context.resources.getIdentifier(name, "drawable", context.packageName)

    public fun color(context: Context, name: String, fallback: Int = 0): Int {
        val id = context.resources.getIdentifier(name, "color", context.packageName)
        if (id == 0) return fallback
        return runCatching { context.getColor(id) }.getOrDefault(fallback)
    }

    public fun dp(context: Context, value: Float): Float = value * context.resources.displayMetrics.density
}
