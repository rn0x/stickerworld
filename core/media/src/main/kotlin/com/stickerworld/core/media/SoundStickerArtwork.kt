package com.stickerworld.core.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.ColorInt
import kotlin.math.sin

/**
 * Renders the branded artwork used by the sound-sticker flow. The card carries
 * the pack name, its publisher, the app icon and app signature so a sound
 * sticker is still recognisable in the WhatsApp picker.
 *
 * Callers render several [phase] values and encode them as an animated WebP:
 * WhatsApp does not allow mixing static images into an animated pack, so the
 * "static-looking" card still needs a subtle loop.
 */
object SoundStickerArtwork {
    const val SIZE = 512
    const val FRAME_COUNT = 12
    const val FRAME_DURATION_MS = 80

    private const val MARGIN = 10f
    private const val CORNER = 108f
    private const val TEXT_MARGIN = 62f
    private const val TEXT_WIDTH = SIZE - TEXT_MARGIN * 2

    @Suppress("LongParameterList") // Artwork needs all four brand strings.
    fun render(
        title: String,
        author: String,
        brand: String,
        @ColorInt colorStart: Int = DEFAULT_COLOR_START,
        @ColorInt colorEnd: Int = DEFAULT_COLOR_END,
    ): Bitmap = renderFrame(title, author, brand, 0f, colorStart, colorEnd)

    @Suppress("LongParameterList") // Artwork needs all four brand strings plus the animation phase.
    fun renderFrame(
        title: String,
        author: String,
        brand: String,
        phase: Float,
        @ColorInt colorStart: Int = DEFAULT_COLOR_START,
        @ColorInt colorEnd: Int = DEFAULT_COLOR_END,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bounds = RectF(MARGIN, MARGIN, SIZE - MARGIN, SIZE - MARGIN)

        drawCard(canvas, bounds, colorStart, colorEnd)
        drawAppIcon(canvas, phase)

        val titleLayout =
            textLayout(
                text = title,
                textSize = 44f,
                bold = true,
                width = TEXT_WIDTH.toInt(),
                maxLines = 2,
            )
        canvas.save()
        canvas.translate(TEXT_MARGIN, 292f)
        titleLayout.draw(canvas)
        canvas.restore()

        val titleHeight = titleLayout.height
        val authorLayout =
            textLayout(
                text = author,
                textSize = 27f,
                bold = false,
                width = TEXT_WIDTH.toInt(),
                maxLines = 1,
            )
        canvas.save()
        canvas.translate(TEXT_MARGIN, (292f + titleHeight + 10f).coerceAtMost(404f))
        authorLayout.draw(canvas)
        canvas.restore()

        val brandLayout =
            if (brand == author) {
                null
            } else {
                textLayout(
                    text = brand,
                    textSize = 22f,
                    bold = false,
                    width = SIZE,
                    maxLines = 1,
                    alpha = 210,
                )
            }
        if (brandLayout != null) {
            canvas.save()
            canvas.translate(0f, 444f)
            brandLayout.draw(canvas)
            canvas.restore()
        }

        return bitmap
    }

    private fun drawCard(
        canvas: Canvas,
        bounds: RectF,
        @ColorInt colorStart: Int,
        @ColorInt colorEnd: Int,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader =
            LinearGradient(
                bounds.left,
                bounds.top,
                bounds.right,
                bounds.bottom,
                colorStart,
                colorEnd,
                Shader.TileMode.CLAMP,
            )
        canvas.drawRoundRect(bounds, CORNER, CORNER, paint)
    }

    /** Draws the app icon: a rounded bubble with equalizer bars and a tail. */
    private fun drawAppIcon(
        canvas: Canvas,
        phase: Float,
    ) {
        val centerX = SIZE / 2f
        val centerY = 164f
        val side = 148f

        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.shader =
            RadialGradient(
                centerX,
                centerY,
                side * 0.9f,
                intArrayOf(0x55FFFFFF, 0x00FFFFFF),
                null,
                Shader.TileMode.CLAMP,
            )
        canvas.drawCircle(centerX, centerY, side * 0.9f, glow)

        val iconBounds = RectF(centerX - side / 2f, centerY - side / 2f, centerX + side / 2f, centerY + side / 2f)
        val icon = Paint(Paint.ANTI_ALIAS_FLAG)
        icon.color = 0x2EFFFFFF
        canvas.drawRoundRect(iconBounds, 36f, 36f, icon)

        val border = Paint(Paint.ANTI_ALIAS_FLAG)
        border.style = Paint.Style.STROKE
        border.strokeWidth = 3f
        border.color = 0x66FFFFFF
        canvas.drawRoundRect(iconBounds, 36f, 36f, border)

        drawTail(canvas, centerX, centerY, side)

        val bars = listOf(0.42f, 0.72f, 1f, 0.72f, 0.42f)
        val barWidth = 14f
        val gap = 12f
        val total = bars.size * barWidth + (bars.size - 1) * gap
        var left = centerX - total / 2f
        val maxHalf = side * 0.32f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFFFFFFF.toInt()
        bars.forEachIndexed { index, weight ->
            val pulse = 0.82f + 0.18f * sin(phase + index * 0.7f)
            val half = maxHalf * weight * pulse
            val rect = RectF(left, centerY - half, left + barWidth, centerY + half)
            canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint)
            left += barWidth + gap
        }
    }

    private fun drawTail(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        side: Float,
    ) {
        val tail =
            Path().apply {
                val left = centerX - side / 2f + 20f
                val bottom = centerY + side / 2f - 6f
                moveTo(left, bottom)
                lineTo(left - 14f, bottom + 52f)
                lineTo(left + 62f, bottom - 12f)
                close()
            }
        canvas.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF })
    }

    private fun textLayout(
        text: String,
        textSize: Float,
        bold: Boolean,
        width: Int,
        maxLines: Int,
        alpha: Int = 255,
    ): StaticLayout {
        val paint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.textSize = textSize
                color = 0xFFFFFF or (alpha shl 24)
                typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
            }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
    }

    private const val DEFAULT_COLOR_START = 0xFF6C4DF6.toInt()
    private const val DEFAULT_COLOR_END = 0xFF00D4C8.toInt()
}
