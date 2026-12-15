package com.stickerworld.domain

import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextLayer
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec

enum class AnimatedSource {
    VIDEO,
    GIF,
}

data class AnimatedTrim(
    val startMs: Long = 0L,
    val endMs: Long = 0L,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)

    companion object {
        fun of(
            startMs: Long,
            endMs: Long,
        ): AnimatedTrim {
            val safeStart = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(safeStart)
            return AnimatedTrim(safeStart, safeEnd)
        }
    }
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
        trim: AnimatedTrim = AnimatedTrim(),
        layers: List<TextLayer> = emptyList(),
        onProgress: (Float) -> Unit = {},
    ): AppResult<BuiltAnimatedSticker>

    companion object {
        /** WhatsApp accepts up to ten seconds per animated sticker. */
        const val MAX_DURATION_MS = WhatsAppStickerSpec.MAX_DURATION_MS
    }
}
