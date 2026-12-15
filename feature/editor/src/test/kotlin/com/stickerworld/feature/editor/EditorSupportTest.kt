package com.stickerworld.feature.editor

import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorSupportTest {
    @Test
    fun `trim window slides and stays within the ten second sticker limit`() {
        val range =
            TrimLimits.constrain(
                oldStartMs = 0,
                oldEndMs = 10_000,
                newStartMs = 0,
                newEndMs = 12_000,
                durationMs = 20_000,
            )

        assertEquals(10_000L, range.last - range.first)
        assertEquals(2_000L, range.first)
        assertEquals(12_000L, range.last)
    }

    @Test
    fun `moving the start thumb keeps the window under ten seconds`() {
        val range =
            TrimLimits.constrain(
                oldStartMs = 0,
                oldEndMs = 10_000,
                newStartMs = 4_000,
                newEndMs = 10_000,
                durationMs = 20_000,
            )

        assertEquals(4_000L, range.first)
        assertEquals(10_000L, range.last)
    }

    @Test
    fun `trim window never drops below the minimum span`() {
        val range =
            TrimLimits.constrain(
                oldStartMs = 2_000,
                oldEndMs = 5_000,
                newStartMs = 5_000,
                newEndMs = 5_100,
                durationMs = 10_000,
            )

        assertTrue(range.last - range.first >= TrimLimits.MIN_SPAN_MS)
    }

    @Test
    fun `trim handles zero duration safely`() {
        val range = TrimLimits.constrain(0, 0, 0, 0, 0)

        assertEquals(0L, range.first)
        assertEquals(0L, range.last)
    }

    @Test
    fun `text layers survive save and restore encoding`() {
        val layers =
            listOf(
                TextLayer(
                    id = "one",
                    text = "مرحبا بالعالم\nHello, world! | 100%",
                    font = StickerFont.ARABIC_AMIRI,
                    size = 44f,
                    color = 0xFFFFCC00.toInt(),
                    strokeWidth = 7f,
                    direction = TextDirection.RTL,
                    centerX = 0.25f,
                    centerY = 0.75f,
                    rotation = -12f,
                ),
            )

        val restored = TextLayerCodec.decode(TextLayerCodec.encode(layers))

        assertEquals(layers, restored)
    }

    @Test
    fun `corrupt text layer state falls back to empty`() {
        assertTrue(TextLayerCodec.decode("not-a-valid-layer").isEmpty())
    }
}
