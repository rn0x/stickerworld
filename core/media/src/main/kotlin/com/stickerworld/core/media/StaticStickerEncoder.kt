package com.stickerworld.core.media

import android.graphics.Bitmap
import com.stickerworld.core.nativecodec.NativeCodec
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec

/**
 * Encodes a 512x512 bitmap as a static WebP that fits the WhatsApp budget.
 * Lossless is tried first, then decreasing quality levels.
 */
object StaticStickerEncoder {
    private data class Attempt(val quality: Int, val lossless: Boolean)

    private val attempts =
        listOf(
            Attempt(quality = 100, lossless = true),
            Attempt(quality = 90, lossless = false),
            Attempt(quality = 80, lossless = false),
            Attempt(quality = 70, lossless = false),
            Attempt(quality = 60, lossless = false),
            Attempt(quality = 50, lossless = false),
        )

    fun encode(bitmap: Bitmap): ByteArray? {
        require(bitmap.width == WhatsAppStickerSpec.SIZE && bitmap.height == WhatsAppStickerSpec.SIZE) {
            "Sticker bitmaps must be ${WhatsAppStickerSpec.SIZE}x${WhatsAppStickerSpec.SIZE}"
        }

        for (attempt in attempts) {
            val encoded =
                NativeCodec.encodeStaticWebp(
                    bitmap = bitmap,
                    quality = attempt.quality,
                    lossless = attempt.lossless,
                ) ?: continue
            if (encoded.size <= WhatsAppStickerSpec.STATIC_MAX_BYTES) {
                return encoded
            }
        }
        return null
    }
}
