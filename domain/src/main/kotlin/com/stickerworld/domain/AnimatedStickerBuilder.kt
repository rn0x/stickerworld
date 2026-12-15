package com.stickerworld.domain

import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.StickerTransform

enum class AnimatedSource {
    VIDEO,
    GIF,
}

data class BuiltAnimatedSticker(
    val webpBytes: ByteArray,
    val frameCount: Int,
    val durationMs: Long,
)

interface AnimatedStickerBuilder {
    suspend fun build(
        uri: String,
        source: AnimatedSource,
        transform: StickerTransform,
        onProgress: (Float) -> Unit = {},
    ): AppResult<BuiltAnimatedSticker>

    companion object {
        /**
         * WhatsApp accepts ten seconds, but longer loops turn heavy at 500 KB.
         * The app keeps animated stickers within seven seconds.
         */
        const val MAX_DURATION_MS = 7_000L
    }
}
