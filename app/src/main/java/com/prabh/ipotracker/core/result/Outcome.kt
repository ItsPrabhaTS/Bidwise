package com.prabh.ipotracker.core.result

/** Result type for operations that can fail in a way the UI must understand. */
sealed class Outcome<out T> {

    data class Success<T>(val data: T) : Outcome<T>()

    data class Failure(val error: AppError) : Outcome<Nothing>()

    val getOrNull: T? get() = (this as? Success)?.data

    val errorOrNull: AppError? get() = (this as? Failure)?.error

    val isSuccess: Boolean get() = this is Success

    inline fun <R> map(transform: (T) -> R): Outcome<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    inline fun <R> flatMap(transform: (T) -> Outcome<R>): Outcome<R> = when (this) {
        is Success -> transform(data)
        is Failure -> this
    }

    inline fun onSuccess(action: (T) -> Unit): Outcome<T> = apply {
        if (this is Success) action(data)
    }

    inline fun onFailure(action: (AppError) -> Unit): Outcome<T> = apply {
        if (this is Failure) action(error)
    }

    companion object {
        fun <T> success(data: T): Outcome<T> = Success(data)
        fun failure(error: AppError): Outcome<Nothing> = Failure(error)
    }
}
