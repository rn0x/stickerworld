package com.stickerworld.core.media

import android.graphics.Bitmap
import com.stickerworld.core.nativecodec.WebpAnimationEncoder
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec

data class AnimatedFrame(
    val bitmap: Bitmap,
    val durationMs: Int,
)

/**
 * Streams frames into the native animated WebP encoder. The caller owns the
 * bitmaps; this class never keeps more than one frame referenced.
 */
object AnimatedStickerEncoder {
    fun encode(
        frames: List<AnimatedFrame>,
        quality: Int = 80,
    ): ByteArray? {
        if (frames.size < 2) return null
        if (frames.any { it.durationMs < WhatsAppStickerSpec.MIN_FRAME_DURATION_MS }) return null
        if (frames.sumOf { it.durationMs.toLong() } > WhatsAppStickerSpec.MAX_DURATION_MS) return null

        val encoder =
            WebpAnimationEncoder.create(
                width = WhatsAppStickerSpec.SIZE,
                height = WhatsAppStickerSpec.SIZE,
                quality = quality,
            ) ?: return null

        return encoder.use { animation ->
            var timestampMs = 0
            for (frame in frames) {
                if (!animation.addFrame(frame.bitmap, timestampMs)) {
                    return@use null
                }
                timestampMs += frame.durationMs
            }
            animation.assemble()
        }
    }
}
