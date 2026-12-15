package com.stickerworld.core.model

/** Available sticker fonts: four Arabic-first and four Latin-first families. */
enum class StickerFont {
    ARABIC_PLEX,
    ARABIC_TAJAWAL,
    ARABIC_AMIRI,
    ARABIC_DISPLAY,
    LATIN_INTER,
    LATIN_POPPINS,
    LATIN_BEBAS,
    LATIN_SCRIPT,
}

enum class TextDirection {
    AUTO,
    RTL,
    LTR,
}

/**
 * A single text overlay on the 512x512 sticker canvas. Positions are normalised
 * (0..1) and sizes are expressed in sticker pixels so the editor preview and
 * the encoder share the exact same layout.
 */
data class TextLayer(
    val id: String,
    val text: String = "",
    val font: StickerFont = StickerFont.ARABIC_PLEX,
    val size: Float = 64f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val strokeColor: Int = 0xFF000000.toInt(),
    val strokeWidth: Float = 6f,
    val shadow: Boolean = true,
    val background: Boolean = false,
    val backgroundColor: Int = 0xB3000000.toInt(),
    val direction: TextDirection = TextDirection.AUTO,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.78f,
    val rotation: Float = 0f,
) {
    companion object {
        const val MAX_LAYERS = 12
        const val MAX_TEXT_LENGTH = 240
        const val MIN_SIZE = 18f
        const val MAX_SIZE = 160f
    }
}
