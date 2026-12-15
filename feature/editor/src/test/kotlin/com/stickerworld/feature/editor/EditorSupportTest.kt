package com.stickerworld.feature.editor

import com.stickerworld.core.model.FitMode
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `hit test uses rotated bounds in sticker coordinates`() {
        val layer =
            TextLayer(
                id = "rotated",
                text = "Hi",
                centerX = 0.5f,
                centerY = 0.5f,
                rotation = 90f,
            )
        val boxes = mapOf("rotated" to LayerBox(halfWidth = 100f, halfHeight = 40f))

        val insideAfterRotation =
            CanvasGestures.hitTestTextLayer(
                layers = listOf(layer),
                boxes = boxes,
                selectedLayerId = null,
                pointX = 256f,
                pointY = 336f,
                touchPadding = 0f,
            )
        val outsideAfterRotation =
            CanvasGestures.hitTestTextLayer(
                layers = listOf(layer),
                boxes = boxes,
                selectedLayerId = null,
                pointX = 336f,
                pointY = 256f,
                touchPadding = 0f,
            )

        assertEquals(layer, insideAfterRotation)
        assertNull(outsideAfterRotation)
    }

    @Test
    fun `hit test prefers the selected layer under the pointer`() {
        val top = TextLayer(id = "top", text = "Top", centerX = 0.5f, centerY = 0.5f)
        val bottom = TextLayer(id = "bottom", text = "Bottom", centerX = 0.5f, centerY = 0.5f)
        val boxes =
            mapOf(
                "top" to LayerBox(halfWidth = 120f, halfHeight = 60f),
                "bottom" to LayerBox(halfWidth = 120f, halfHeight = 60f),
            )

        val selectedHit =
            CanvasGestures.hitTestTextLayer(
                layers = listOf(bottom, top),
                boxes = boxes,
                selectedLayerId = "bottom",
                pointX = 256f,
                pointY = 256f,
            )
        val noSelectionHit =
            CanvasGestures.hitTestTextLayer(
                layers = listOf(bottom, top),
                boxes = boxes,
                selectedLayerId = null,
                pointX = 256f,
                pointY = 256f,
            )

        assertEquals(bottom, selectedHit)
        assertEquals(top, noSelectionHit)
    }

    @Test
    fun `text transform maps pointer pixels one to one and wraps rotation`() {
        val layer =
            TextLayer(
                id = "text",
                text = "Move me",
                centerX = 0.5f,
                centerY = 0.5f,
                size = 64f,
                rotation = 170f,
            )

        val updated =
            CanvasGestures.transformTextLayer(
                layer = layer,
                panX = 40f,
                panY = -20f,
                zoom = 1.25f,
                rotationDelta = 30f,
                boxSizePx = 400,
            )

        assertEquals(0.6f, updated.centerX, 0.0001f)
        assertEquals(0.45f, updated.centerY, 0.0001f)
        assertEquals(80f, updated.size, 0.0001f)
        assertEquals(-160f, updated.rotation, 0.0001f)
    }

    @Test
    fun `media zoom stays anchored at the gesture centroid`() {
        val updated =
            CanvasGestures.transformMedia(
                userScale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                panX = 0f,
                panY = 0f,
                zoom = 2f,
                centroidX = 300f,
                centroidY = 100f,
                boxSizePx = 400,
                sourceWidth = 400,
                sourceHeight = 400,
                fitMode = FitMode.FILL,
            )

        assertEquals(2f, updated.userScale, 0.0001f)
        assertEquals(-100f, updated.offsetX, 0.0001f)
        assertEquals(100f, updated.offsetY, 0.0001f)
    }

    @Test
    fun `media pan clamps so no empty gap appears`() {
        val filled =
            CanvasGestures.transformMedia(
                userScale = 2f,
                offsetX = 0f,
                offsetY = 0f,
                panX = 1000f,
                panY = -1000f,
                zoom = 1f,
                centroidX = 200f,
                centroidY = 200f,
                boxSizePx = 400,
                sourceWidth = 400,
                sourceHeight = 400,
                fitMode = FitMode.FILL,
            )
        val fitAtOneX =
            CanvasGestures.transformMedia(
                userScale = 1f,
                offsetX = 0f,
                offsetY = 0f,
                panX = 100f,
                panY = 0f,
                zoom = 1f,
                centroidX = 200f,
                centroidY = 200f,
                boxSizePx = 400,
                sourceWidth = 800,
                sourceHeight = 400,
                fitMode = FitMode.FIT,
            )

        assertEquals(200f, filled.offsetX, 0.0001f)
        assertEquals(-200f, filled.offsetY, 0.0001f)
        assertEquals(0f, fitAtOneX.offsetX, 0.0001f)
        assertEquals(0f, fitAtOneX.offsetY, 0.0001f)
    }

    @Test
    fun `rotation normalizes into minus half turn to plus half turn`() {
        assertEquals(0f, CanvasGestures.normalizeRotation(360f), 0.0001f)
        assertEquals(-90f, CanvasGestures.normalizeRotation(270f), 0.0001f)
        assertEquals(-180f, CanvasGestures.normalizeRotation(180f), 0.0001f)
        assertEquals(-10f, CanvasGestures.normalizeRotation(-370f), 0.0001f)
    }
}
