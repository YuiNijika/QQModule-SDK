package com.yuinijika.qqmodulesdk.api

/** Severity levels used by the SDK logging facade. */
public enum class LogLevel {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
}

/** Logging facade so that core modules stay independent of Android logging. */
public interface SdkLog {
    public fun log(level: LogLevel, tag: String, message: String, error: Throwable? = null)
}

/** Default sink that drops every record. */
public object NoOpLog : SdkLog {
    override fun log(level: LogLevel, tag: String, message: String, error: Throwable?): Unit = Unit
}
