package com.stickerworld.feature.editor

import androidx.compose.runtime.saveable.listSaver
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import java.util.Base64
import kotlin.math.abs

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
