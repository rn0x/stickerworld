package com.stickerworld.core.designsystem.error

import com.stickerworld.core.model.AppError

/** One-line, technical summary of a failure for the report log. */
fun AppError?.describe(): String? =
    when (this) {
        null -> null
        is AppError.Spec ->
            violations.joinToString(prefix = "Spec(", postfix = ")") { violation ->
                "${violation.code.name}:${violation.actual ?: "-"}/${violation.limit ?: "-"}"
            }
        is AppError.Storage -> "Storage(${cause?.javaClass?.simpleName}: ${cause?.message})"
        is AppError.Unexpected -> "Unexpected(${cause?.javaClass?.simpleName}: ${cause?.message})"
        is AppError.NotFound -> "NotFound($subject)"
    }

fun AppError?.causeOrNull(): Throwable? =
    when (this) {
        is AppError.Storage -> cause
        is AppError.Unexpected -> cause
        else -> null
    }
