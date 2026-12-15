package com.stickerworld.core.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import kotlin.math.max

/**
 * Renders a source frame into the 512x512 sticker canvas using the same
 * cover-crop + pinch/pan transform the editor preview shows.
 */
object FrameRenderer {
    fun render(
        source: Bitmap,
        transform: StickerTransform,
    ): Bitmap {
        val size = WhatsAppStickerSpec.SIZE
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val target = size.toFloat()
        val factor = target / max(1, transform.displaySizePx)
        val baseScale = max(target / source.width, target / source.height)
        val totalScale = baseScale * transform.userScale
        val drawX = (target - source.width * totalScale) / 2f + transform.offsetX * factor
        val drawY = (target - source.height * totalScale) / 2f + transform.offsetY * factor

        canvas.save()
        canvas.translate(drawX, drawY)
        canvas.scale(totalScale, totalScale)
        canvas.drawBitmap(
            source,
            0f,
            0f,
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        canvas.restore()
        return output
    }
}
