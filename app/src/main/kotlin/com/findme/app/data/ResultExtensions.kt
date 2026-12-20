package com.findme.app.data

/** Invokes [action] with the value when this result is a success, then returns this result. */
inline fun <T> Result<T>.onSuccess(action: (T) -> Unit): Result<T> {
    if (isSuccess) action(getOrThrow())
    return this
}

/** Invokes [action] with the exception when this result is a failure, then returns this result. */
inline fun <T> Result<T>.onFailure(action: (Throwable) -> Unit): Result<T> {
    if (isFailure) action(exceptionOrNull()!!)
    return this
}
