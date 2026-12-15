package com.stickerworld.core.model

/**
 * Result of an operation that can fail in expected ways. Errors carry enough
 * detail for the UI to explain what happened without leaking stack traces.
 */
sealed interface AppResult<out T> {
    data class Success<out T>(val value: T) : AppResult<T>

    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    data class Unexpected(val cause: Throwable? = null) : AppError

    data class Spec(val violations: List<SpecViolation>) : AppError

    data class Storage(val cause: Throwable? = null) : AppError

    data class NotFound(val subject: String) : AppError
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> =
    when (this) {
        is AppResult.Success -> AppResult.Success(transform(value))
        is AppResult.Failure -> this
    }

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value
