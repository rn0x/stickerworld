package com.stickerworld.domain

/**
 * Shared rules for user-provided pack text. Kept small deliberately: WhatsApp
 * shows these names in the sticker picker, so control characters and path-like
 * punctuation are rejected.
 */
object PackText {
    const val MAX_NAME_LENGTH = 64
    const val MAX_AUTHOR_LENGTH = 64

    private val forbidden = setOf('<', '>', '/', '\\', ':', '*', '?', '"', '|')

    fun clean(value: String): String = value.trim().replace(Regex("\\s+"), " ")

    fun isValidName(value: String): Boolean = isValid(value, MAX_NAME_LENGTH)

    fun isValidAuthor(value: String): Boolean = isValid(value, MAX_AUTHOR_LENGTH)

    private fun isValid(
        value: String,
        maxLength: Int,
    ): Boolean {
        val cleaned = clean(value)
        if (cleaned.isEmpty() || cleaned.length > maxLength) return false
        return cleaned.none { character ->
            character.isISOControl() || character in forbidden
        }
    }
}
