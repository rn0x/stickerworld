package com.stickerworld.core.media

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.stickerworld.core.model.FitMode
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Single source of truth for turning a decoded source frame plus the editor's
 * transform and text layers into the final 512x512 sticker bitmap. The editor
 * preview and the encoder both call this, so what the user sees is exactly what
 * is saved.
 */
object StickerCompositor {
    private const val CANVAS_SIZE = WhatsAppStickerSpec.SIZE.toFloat()
    private const val MAX_TEXT_WIDTH = 472f
    private const val TEXT_HORIZONTAL_PADDING = 18f
    private const val TEXT_VERTICAL_PADDING = 10f
    private const val BACKGROUND_CORNER = 18f
    private const val MIN_USER_SCALE = 0.5f
    private const val MAX_USER_SCALE = 8f
    private const val SHADOW_COLOR = 0x99000000.toInt()

    fun render(
        source: Bitmap,
        transform: StickerTransform,
    ): Bitmap = render(resources = null, source = source, transform = transform, layers = emptyList())

    fun render(
        resources: Resources?,
        source: Bitmap,
        transform: StickerTransform,
        layers: List<TextLayer>,
        boundsOut: MutableMap<String, RectF>? = null,
    ): Bitmap {
        val prepared = if (resources != null && layers.isNotEmpty()) prepare(resources, layers) else emptyList()
        return renderPrepared(source, transform, prepared, boundsOut)
    }

    fun measureLayers(
        resources: Resources,
        layers: List<TextLayer>,
    ): Map<String, RectF> {
        val bounds = LinkedHashMap<String, RectF>()
        val prepared = prepare(resources, layers)
        val canvas = Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
        drawTextLayers(canvas, prepared, bounds)
        return bounds
    }

    internal fun prepare(
        resources: Resources,
        layers: List<TextLayer>,
    ): List<PreparedTextLayer> =
        layers.mapNotNull { layer ->
            val text = layer.text.trimEnd()
            if (text.isEmpty()) return@mapNotNull null
            val typeface = StickerFonts.typeface(resources, layer.font)
            val textSize = layer.size.coerceIn(TextLayer.MIN_SIZE, TextLayer.MAX_SIZE)
            val layoutWidth = ceil(min(MAX_TEXT_WIDTH, CANVAS_SIZE)).toInt()

            val fillPaint =
                TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    this.textSize = textSize
                    color = layer.color
                    this.typeface = typeface
                    isFilterBitmap = true
                    if (layer.shadow) {
                        val radius = max(2f, textSize * 0.07f)
                        val dy = max(1.5f, textSize * 0.035f)
                        setShadowLayer(radius, 0f, dy, SHADOW_COLOR)
                    }
                }
            val fillLayout = buildLayout(text, fillPaint, layoutWidth, layer.direction)

            val strokeLayout =
                if (layer.strokeWidth > 0f) {
                    val strokePaint =
                        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                            this.textSize = textSize
                            color = layer.strokeColor
                            this.typeface = typeface
                            style = Paint.Style.STROKE
                            strokeWidth = layer.strokeWidth
                            strokeJoin = Paint.Join.ROUND
                            strokeCap = Paint.Cap.ROUND
                            isFilterBitmap = true
                        }
                    buildLayout(text, strokePaint, layoutWidth, layer.direction)
                } else {
                    null
                }
            PreparedTextLayer(
                layer = layer,
                fillLayout = fillLayout,
                strokeLayout = strokeLayout,
                contentWidth = maxLineWidth(fillLayout).coerceAtLeast(1f),
                contentHeight = fillLayout.height.toFloat().coerceAtLeast(1f),
                layoutWidth = layoutWidth,
            )
        }

    internal fun renderPrepared(
        source: Bitmap,
        transform: StickerTransform,
        prepared: List<PreparedTextLayer>,
        boundsOut: MutableMap<String, RectF>? = null,
    ): Bitmap {
        val size = WhatsAppStickerSpec.SIZE
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        drawMedia(canvas, source, transform)
        if (prepared.isNotEmpty()) {
            drawTextLayers(canvas, prepared, boundsOut)
        } else {
            boundsOut?.clear()
        }
        return output
    }

    private fun drawMedia(
        canvas: Canvas,
        source: Bitmap,
        transform: StickerTransform,
    ) {
        val target = CANVAS_SIZE
        val factor = target / max(1, transform.displaySizePx)
        val baseScale =
            when (transform.fitMode) {
                FitMode.FILL -> max(target / source.width, target / source.height)
                FitMode.FIT -> min(target / source.width, target / source.height)
            }
        val userScale = transform.userScale.coerceIn(MIN_USER_SCALE, MAX_USER_SCALE)
        val totalScale = baseScale * userScale
        val drawX = (target - source.width * totalScale) / 2f + transform.offsetX * factor
        val drawY = (target - source.height * totalScale) / 2f + transform.offsetY * factor

        val paint =
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                isFilterBitmap = true
            }
        canvas.save()
        canvas.translate(drawX, drawY)
        canvas.scale(totalScale, totalScale)
        canvas.drawBitmap(source, 0f, 0f, paint)
        canvas.restore()
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod") // Text layout plus its three paint passes.
    private fun drawTextLayers(
        canvas: Canvas,
        prepared: List<PreparedTextLayer>,
        boundsOut: MutableMap<String, RectF>?,
    ) {
        for (item in prepared) {
            val layer = item.layer
            val centerX = layer.centerX * CANVAS_SIZE
            val centerY = layer.centerY * CANVAS_SIZE
            val boxLeft = centerX - item.contentWidth / 2f
            val boxTop = centerY - item.contentHeight / 2f
            val boxRight = centerX + item.contentWidth / 2f
            val boxBottom = centerY + item.contentHeight / 2f

            boundsOut?.put(
                layer.id,
                rotatedBounds(boxLeft, boxTop, boxRight, boxBottom, centerX, centerY, layer.rotation),
            )

            canvas.save()
            canvas.rotate(layer.rotation, centerX, centerY)

            if (layer.background) {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = layer.backgroundColor }
                val rect =
                    RectF(
                        boxLeft - TEXT_HORIZONTAL_PADDING,
                        boxTop - TEXT_VERTICAL_PADDING,
                        boxRight + TEXT_HORIZONTAL_PADDING,
                        boxBottom + TEXT_VERTICAL_PADDING,
                    )
                canvas.drawRoundRect(rect, BACKGROUND_CORNER, BACKGROUND_CORNER, bgPaint)
            }

            val translateX = centerX - item.layoutWidth / 2f
            val translateY = boxTop
            canvas.save()
            canvas.translate(translateX, translateY)
            item.strokeLayout?.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate(translateX, translateY)
            item.fillLayout.draw(canvas)
            canvas.restore()

            canvas.restore()
        }
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        direction: TextDirection,
    ): StaticLayout {
        val heuristic =
            when (direction) {
                TextDirection.AUTO -> TextDirectionHeuristics.FIRSTSTRONG_LTR
                TextDirection.RTL -> TextDirectionHeuristics.RTL
                TextDirection.LTR -> TextDirectionHeuristics.LTR
            }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(heuristic)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.08f)
            .build()
    }

    private fun maxLineWidth(layout: StaticLayout): Float {
        var width = 0f
        for (line in 0 until layout.lineCount) {
            width = max(width, layout.getLineWidth(line))
        }
        return width
    }

    private fun rotatedBounds(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        centerX: Float,
        centerY: Float,
        degrees: Float,
    ): RectF {
        if (degrees == 0f) return RectF(left, top, right, bottom)
        val radians = Math.toRadians(degrees.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val xs = floatArrayOf(left, right, right, left)
        val ys = floatArrayOf(top, top, bottom, bottom)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (index in xs.indices) {
            val dx = xs[index] - centerX
            val dy = ys[index] - centerY
            val rotatedX = centerX + dx * cosValue - dy * sinValue
            val rotatedY = centerY + dx * sinValue + dy * cosValue
            minX = min(minX, rotatedX)
            minY = min(minY, rotatedY)
            maxX = max(maxX, rotatedX)
            maxY = max(maxY, rotatedY)
        }
        return RectF(minX, minY, maxX, maxY)
    }

    internal data class PreparedTextLayer(
        val layer: TextLayer,
        val fillLayout: StaticLayout,
        val strokeLayout: StaticLayout?,
        val contentWidth: Float,
        val contentHeight: Float,
        val layoutWidth: Int,
    )

    /**
     * Reuses text layouts across all frames of an animation, avoiding rebuilding
     * StaticLayout for every frame.
     */
    class AnimationRenderer(
        resources: Resources?,
        private val transform: StickerTransform,
        layers: List<TextLayer>,
    ) {
        private val prepared: List<PreparedTextLayer> =
            if (resources != null && layers.isNotEmpty()) prepare(resources, layers) else emptyList()

        fun render(source: Bitmap): Bitmap = renderPrepared(source, transform, prepared)
    }
}
