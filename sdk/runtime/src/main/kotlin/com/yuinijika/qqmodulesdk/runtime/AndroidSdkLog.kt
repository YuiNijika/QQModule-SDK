package com.yuinijika.qqmodulesdk.runtime

import android.util.Log
import com.yuinijika.qqmodulesdk.api.LogLevel
import com.yuinijika.qqmodulesdk.api.SdkLog

/** [SdkLog] backed by `android.util.Log`. */
public class AndroidSdkLog(
    private val defaultTag: String = "QQModuleSdk",
) : SdkLog {
    override fun log(level: LogLevel, tag: String, message: String, error: Throwable?) {
        val actualTag = tag.ifEmpty { defaultTag }
        when (level) {
            LogLevel.VERBOSE -> if (error == null) Log.v(actualTag, message) else Log.v(actualTag, message, error)
            LogLevel.DEBUG -> if (error == null) Log.d(actualTag, message) else Log.d(actualTag, message, error)
            LogLevel.INFO -> if (error == null) Log.i(actualTag, message) else Log.i(actualTag, message, error)
            LogLevel.WARN -> if (error == null) Log.w(actualTag, message) else Log.w(actualTag, message, error)
            LogLevel.ERROR -> if (error == null) Log.e(actualTag, message) else Log.e(actualTag, message, error)
        }
    }
}
