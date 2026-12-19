package com.yuinijika.qqmodulesdk.qq.ui

import android.content.Context
import android.widget.Toast
import com.yuinijika.qqmodulesdk.core.HostReflection

/** Shows a toast through host `QQToastUtil` when available, falling back to system `Toast`. */
public object QqToast {
    public fun show(hostClassLoader: ClassLoader, context: Context, message: String, type: Int = 0): Boolean {
        val hostShown = runCatching {
            HostReflection.invokeStatic(
                hostClassLoader,
                "com.tencent.util.QQToastUtil",
                "showQQToastInUiThread",
                type,
                message,
            )
        }.isSuccess
        if (hostShown) return true
        return runCatching {
            Toast.makeText(context.applicationContext ?: context, message, Toast.LENGTH_SHORT).show()
            true
        }.getOrDefault(false)
    }
}
