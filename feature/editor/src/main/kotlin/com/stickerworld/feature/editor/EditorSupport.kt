package com.stickerworld.feature.editor

import androidx.compose.runtime.saveable.listSaver
import com.stickerworld.core.model.FitMode
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import java.util.Base64
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val CANVAS_SPACE = 512f
const val MIN_USER_SCALE = 1f
const val MAX_USER_SCALE = 6f
const val SELECTION_TOUCH_PADDING = 18f

/** Half extents of a measured text layer in 512-unit sticker coordinates. */
data class LayerBox(
    val halfWidth: Float,
    val halfHeight: Float,
)

/** Explicit gesture ownership, decided once at pointer-down. */
sealed interface CanvasGestureTarget {
    data class TextLayerTarget(val layerId: String) : CanvasGestureTarget

    data object Media : CanvasGestureTarget
}

data class MediaTransform(
    val userScale: Float,
    val offsetX: Float,
    val offsetY: Float,
)

object CanvasGestures {
    /**
     * Returns the layer touched at [pointX]/[pointY] (512-unit coordinates).
     * The selected layer wins when touched so a selected text never becomes
     * impossible to move because of another overlapping layer.
     */
    fun hitTestTextLayer(
        layers: List<TextLayer>,
        boxes: Map<String, LayerBox>,
        selectedLayerId: String?,
        pointX: Float,
        pointY: Float,
        touchPadding: Float = SELECTION_TOUCH_PADDING,
    ): TextLayer? {
        val selected = selectedLayerId?.let { id -> layers.firstOrNull { it.id == id } }
        if (selected != null && contains(selected, boxes[selected.id], pointX, pointY, touchPadding)) {
            return selected
        }
        for (index in layers.indices.reversed()) {
            val layer = layers[index]
            if (contains(layer, boxes[layer.id], pointX, pointY, touchPadding)) return layer
        }
        return null
    }

    fun transformTextLayer(
        layer: TextLayer,
        panX: Float,
        panY: Float,
        zoom: Float,
        rotationDelta: Float,
        boxSizePx: Int,
    ): TextLayer {
        val box = boxSizePx.coerceAtLeast(1).toFloat()
        return layer.copy(
            centerX = (layer.centerX + panX / box).coerceIn(0f, 1f),
            centerY = (layer.centerY + panY / box).coerceIn(0f, 1f),
            size = (layer.size * zoom).coerceIn(TextLayer.MIN_SIZE, TextLayer.MAX_SIZE),
            rotation = normalizeRotation(layer.rotation + rotationDelta),
        )
    }

    @Suppress("LongParameterList") // Allocation-free hot path for every pointer event.
    fun transformMedia(
        userScale: Float,
        offsetX: Float,
        offsetY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        centroidX: Float,
        centroidY: Float,
        boxSizePx: Int,
        sourceWidth: Int,
        sourceHeight: Int,
        fitMode: FitMode,
    ): MediaTransform {
        val box = boxSizePx.coerceAtLeast(1).toFloat()
        val newScale = (userScale * zoom).coerceIn(MIN_USER_SCALE, MAX_USER_SCALE)
        val scaleChange = newScale / userScale
        val center = box / 2f
        val rawX = offsetX + panX + (centroidX - center - offsetX) * (1f - scaleChange)
        val rawY = offsetY + panY + (centroidY - center - offsetY) * (1f - scaleChange)
        val limits = panLimits(newScale, box, sourceWidth, sourceHeight, fitMode)
        return MediaTransform(
            userScale = newScale,
            offsetX = rawX.coerceIn(-limits.first, limits.first),
            offsetY = rawY.coerceIn(-limits.second, limits.second),
        )
    }

    fun normalizeRotation(degrees: Float): Float {
        val wrapped = ((degrees + 180f) % 360f + 360f) % 360f - 180f
        return if (abs(wrapped) < 0.0001f) 0f else wrapped
    }

    private fun contains(
        layer: TextLayer,
        box: LayerBox?,
        pointX: Float,
        pointY: Float,
        touchPadding: Float,
    ): Boolean {
        if (box == null) return false
        val dx = pointX - layer.centerX * CANVAS_SPACE
        val dy = pointY - layer.centerY * CANVAS_SPACE
        val radians = Math.toRadians(-layer.rotation.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val localX = dx * cosValue - dy * sinValue
        val localY = dx * sinValue + dy * cosValue
        return abs(localX) <= box.halfWidth + touchPadding &&
            abs(localY) <= box.halfHeight + touchPadding
    }

    private fun panLimits(
        userScale: Float,
        box: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        fitMode: FitMode,
    ): Pair<Float, Float> {
        val width = sourceWidth.coerceAtLeast(1).toFloat()
        val height = sourceHeight.coerceAtLeast(1).toFloat()
        val baseScale =
            when (fitMode) {
                FitMode.FILL -> max(box / width, box / height)
                FitMode.FIT -> min(box / width, box / height)
            }
        val maxX = max(0f, (width * baseScale * userScale - box) / 2f)
        val maxY = max(0f, (height * baseScale * userScale - box) / 2f)
        return maxX to maxY
    }
}

object TrimLimits {
    const val MAX_SPAN_MS = 10_000L
    const val MIN_SPAN_MS = 400L

    /**
     * Clamps a range-slider change so the selected window is always valid:
     * inside the clip, at least [MIN_SPAN_MS] and never longer than
     * [MAX_SPAN_MS]. Whichever thumb moved keeps its new position.
     */
    fun constrain(
        oldStartMs: Long,
        oldEndMs: Long,
        newStartMs: Long,
        newEndMs: Long,
        durationMs: Long,
    ): LongRange {
        val duration = durationMs.coerceAtLeast(0L)
        if (duration <= 0L) return 0L..0L
        val minSpan = MIN_SPAN_MS.coerceAtMost(duration)
        val maxSpan = MAX_SPAN_MS.coerceAtLeast(minSpan).coerceAtMost(duration)
        var start = newStartMs.coerceIn(0L, duration)
        var end = newEndMs.coerceIn(0L, duration)
        val startMoved =
            newStartMs != oldStartMs &&
                (newEndMs == oldEndMs || abs(newStartMs - oldStartMs) >= abs(newEndMs - oldEndMs))
        if (end < start) {
            if (startMoved) end = start else start = end
        }
        if (end - start < minSpan) {
            if (startMoved) {
                start = (end - minSpan).coerceAtLeast(0L)
            } else {
                end = (start + minSpan).coerceAtMost(duration)
            }
        }
        if (end - start > maxSpan) {
            if (startMoved) {
                end = (start + maxSpan).coerceAtMost(duration)
                start = (end - maxSpan).coerceAtLeast(0L)
            } else {
                start = (end - maxSpan).coerceAtLeast(0L)
                end = (start + maxSpan).coerceAtMost(duration)
            }
        }
        if (end - start > maxSpan) {
            end = start + maxSpan
        }
        return start..end
    }
}

object TextLayerCodec {
    private const val LAYER_SEPARATOR = "|"
    private const val FIELD_SEPARATOR = ","

    fun encode(layers: List<TextLayer>): String =
        layers.joinToString(LAYER_SEPARATOR) { layer ->
            listOf(
                layer.id,
                Base64.getEncoder().encodeToString(layer.text.toByteArray(Charsets.UTF_8)),
                layer.font.ordinal,
                layer.size,
                layer.color,
                layer.strokeColor,
                layer.strokeWidth,
                layer.shadow,
                layer.background,
                layer.backgroundColor,
                layer.direction.ordinal,
                layer.centerX,
                layer.centerY,
                layer.rotation,
            ).joinToString(FIELD_SEPARATOR)
        }

    fun decode(encoded: String): List<TextLayer> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(LAYER_SEPARATOR).mapNotNull { part ->
            runCatching {
                val f = part.split(FIELD_SEPARATOR)
                if (f.size < 14) return@runCatching null
                TextLayer(
                    id = f[0],
                    text = String(Base64.getDecoder().decode(f[1]), Charsets.UTF_8),
                    font = StickerFont.entries[f[2].toInt()],
                    size = f[3].toFloat(),
                    color = f[4].toInt(),
                    strokeColor = f[5].toInt(),
                    strokeWidth = f[6].toFloat(),
                    shadow = f[7].toBooleanStrict(),
                    background = f[8].toBooleanStrict(),
                    backgroundColor = f[9].toInt(),
                    direction = TextDirection.entries[f[10].toInt()],
                    centerX = f[11].toFloat(),
                    centerY = f[12].toFloat(),
                    rotation = f[13].toFloat(),
                )
            }.getOrNull()
        }
    }
}

val TextLayersSaver =
    listSaver<List<TextLayer>, String>(
        save = { layers -> listOf(TextLayerCodec.encode(layers)) },
        restore = { saved -> TextLayerCodec.decode(saved.firstOrNull().orEmpty()) },
    )
