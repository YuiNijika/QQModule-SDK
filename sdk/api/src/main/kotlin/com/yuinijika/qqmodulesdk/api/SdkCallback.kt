package com.yuinijika.qqmodulesdk.api

/** Callback for SDK operations whose host implementation is asynchronous. */
public fun interface SdkCallback<T> {
    public fun onResult(result: SdkResult<T>)
}
