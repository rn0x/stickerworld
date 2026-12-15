package com.stickerworld.core.model

enum class FitMode {
    /** Fill the square canvas (center crop). */
    FILL,

    /** Keep the whole source visible inside the square canvas. */
    FIT,
}

data class StickerTransform(
    val userScale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val displaySizePx: Int,
    val fitMode: FitMode = FitMode.FILL,
)
