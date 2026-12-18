package com.yuinijika.qqmodulesdk.api

/** Stable error codes returned by SDK services. */
public enum class ErrorCode {
    INVALID_ARGUMENT,
    UNSUPPORTED,
    NOT_READY,
    HOST_UNSUPPORTED,
    CAPABILITY_MISSING,
    SYMBOL_NOT_FOUND,
    TIMEOUT,
    INTERNAL,
}

/** Result of an SDK operation that may fail on a specific host. */
public sealed class SdkResult<out T> {
    public data class Success<out T>(public val value: T) : SdkResult<T>()

    public data class Failure(
        public val code: ErrorCode,
        public val message: String,
        public val cause: Throwable? = null,
        public val detail: String? = null,
    ) : SdkResult<Nothing>()

    public val isSuccess: Boolean get() = this is Success
    public val isFailure: Boolean get() = this is Failure

    public fun getOrNull(): T? = (this as? Success)?.value

    public fun getOrDefault(default: @UnsafeVariance T): T = (this as? Success)?.value ?: default

    public fun errorOrNull(): Failure? = this as? Failure

    public fun <R> map(transform: (T) -> R): SdkResult<R> = when (this) {
        is Success -> Success(transform(value))
        is Failure -> this
    }

    public companion object {
        public fun <T> ok(value: T): SdkResult<T> = Success(value)

        public fun <T> fail(
            code: ErrorCode,
            message: String,
            cause: Throwable? = null,
            detail: String? = null,
        ): SdkResult<T> = Failure(code, message, cause, detail)
    }
}
