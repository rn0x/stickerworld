package com.stickerworld.core.model

/**
 * A single rule broken by a pack or sticker. Codes are stable so the UI can map
 * them to localized messages, while [actual] and [limit] give the user a reason.
 */
data class SpecViolation(
    val code: Code,
    val actual: Long? = null,
    val limit: Long? = null,
) {
    enum class Code {
        PACK_TOO_SMALL,
        PACK_TOO_LARGE,
        MIXED_STICKER_TYPES,
        WRONG_DIMENSIONS,
        STATIC_TOO_LARGE,
        ANIMATED_TOO_LARGE,
        DURATION_TOO_LONG,
        FRAME_TOO_SHORT,
        EMPTY_ANIMATION,
        TRAY_WRONG_DIMENSIONS,
        TRAY_TOO_LARGE,
        SOUND_TOO_LARGE,
        SOUND_TOO_LONG,
        TOO_MANY_EMOJIS,
        NAME_TOO_LONG,
        ACCESSIBILITY_TOO_LONG,
    }
}
