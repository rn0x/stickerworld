package com.stickerworld.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.stickerworld.core.media.StickerCompositor
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Suppress("LongParameterList")
@Composable
fun StickerCanvas(
    frame: Bitmap?,
    transform: StickerTransform,
    layers: List<TextLayer>,
    layouts: StickerCompositor.TextLayouts,
    selectedLayer: TextLayer?,
    selectedBox: LayerBox?,
    onSizeChanged: (Int) -> Unit,
    onTap: (Offset) -> Unit,
    onGestureStart: (Offset) -> Unit,
    onGestureTransform: (centroid: Offset, pan: Offset, zoom: Float, rotation: Float) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnGestureStart by rememberUpdatedState(onGestureStart)
    val currentOnGestureTransform by rememberUpdatedState(onGestureTransform)
    val currentOnGestureEnd by rememberUpdatedState(onGestureEnd)
    val shape = RoundedCornerShape(28.dp)

    Box(
        modifier =
            modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = shape,
                ).onSizeChanged { onSizeChanged(it.width) }
                .pointerInput(Unit) {
                    detectCanvasGestures(
                        onGestureStart = { position -> currentOnGestureStart(position) },
                        onGestureTransform = { centroid, pan, zoom, rotation ->
                            currentOnGestureTransform(centroid, pan, zoom, rotation)
                        },
                        onGestureEnd = { currentOnGestureEnd() },
                        onTap = { position -> currentOnTap(position) },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        CheckerboardBackground(modifier = Modifier.fillMaxSize())
        if (frame == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale = size.width / CANVAS_SPACE
                val native = drawContext.canvas.nativeCanvas
                val checkpoint = native.save()
                native.scale(scale, scale)
                StickerCompositor.draw(
                    canvas = native,
                    source = frame,
                    transform = transform,
                    layouts = layouts,
                    layers = layers,
                )
                native.restoreToCount(checkpoint)
            }
        }
        if (selectedLayer != null && selectedBox != null) {
            SelectionOverlay(
                layer = selectedLayer,
                box = selectedBox,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SelectionOverlay(
    layer: TextLayer,
    box: LayerBox,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val scale = size.width / CANVAS_SPACE
        val center = Offset(layer.centerX * size.width, layer.centerY * size.height)
        val halfWidth = box.halfWidth * scale
        val halfHeight = box.halfHeight * scale
        val strokeWidth = 2.dp.toPx()
        val corner = 10.dp.toPx()
        val handleRadius = 6.dp.toPx()
        val topLeft = Offset(center.x - halfWidth, center.y - halfHeight)
        val boxSize = Size(halfWidth * 2f, halfHeight * 2f)

        rotate(degrees = layer.rotation, pivot = center) {
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = strokeWidth + 2.dp.toPx()),
            )
            drawRoundRect(
                color = primary,
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = strokeWidth),
            )
        }

        val radians = Math.toRadians(layer.rotation.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val corners =
            listOf(
                Offset(-halfWidth, -halfHeight),
                Offset(halfWidth, -halfHeight),
                Offset(halfWidth, halfHeight),
                Offset(-halfWidth, halfHeight),
            )
        corners.forEach { local ->
            val handleCenter =
                Offset(
                    center.x + local.x * cosValue - local.y * sinValue,
                    center.y + local.x * sinValue + local.y * cosValue,
                )
            drawCircle(color = primary, radius = handleRadius, center = handleCenter)
            drawCircle(color = Color.White, radius = handleRadius * 0.46f, center = handleCenter)
        }
    }
}

@Composable
private fun CheckerboardBackground(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.surfaceContainerLow
    val cellColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    Canvas(modifier = modifier) {
        drawRect(background)
        val cell = 18.dp.toPx()
        var row = 0
        var y = 0f
        while (y < size.height) {
            var column = 0
            var x = 0f
            while (x < size.width) {
                if ((row + column) % 2 == 0) {
                    drawRect(color = cellColor, topLeft = Offset(x, y), size = Size(cell, cell))
                }
                x += cell
                column++
            }
            y += cell
            row++
        }
    }
}

/**
 * Unified single/dual pointer recognizer. The gesture target is locked by
 * [onGestureStart] at pointer-down, and the slop distance is replayed on the
 * first transformed frame so the content tracks the finger without a gap.
 */
@Suppress("LoopWithTooManyJumpStatements") // Pointer loop has explicit cancel/up exits.
private suspend fun PointerInputScope.detectCanvasGestures(
    onGestureStart: (Offset) -> Unit,
    onGestureTransform: (centroid: Offset, pan: Offset, zoom: Float, rotation: Float) -> Unit,
    onGestureEnd: () -> Unit,
    onTap: (Offset) -> Unit,
) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onGestureStart(down.position)
        var pastSlop = false
        var moved = false
        var canceled = false
        var pendingPan = Offset.Zero
        var pendingZoom = 1f
        var pendingRotation = 0f
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) {
                canceled = true
                break
            }
            if (event.changes.none { it.pressed }) break
            val zoom = event.calculateZoom()
            val rotation = event.calculateRotation()
            val pan = event.calculatePan()
            val centroid = event.calculateCentroid(useCurrent = true)
            if (!pastSlop) {
                pendingPan += pan
                pendingZoom *= zoom
                pendingRotation += rotation
                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                val zoomMotion = abs(1f - pendingZoom) * centroidSize
                val rotationMotion = abs(pendingRotation) * (PI.toFloat() / 180f) * centroidSize
                if (
                    pendingPan.getDistance() > touchSlop ||
                    zoomMotion > touchSlop ||
                    rotationMotion > touchSlop
                ) {
                    pastSlop = true
                    moved = true
                    onGestureTransform(centroid, pendingPan, pendingZoom, pendingRotation)
                    event.changes.forEach { change ->
                        if (change.position != change.previousPosition) change.consume()
                    }
                    pendingPan = Offset.Zero
                    pendingZoom = 1f
                    pendingRotation = 0f
                }
            } else {
                if (pan != Offset.Zero || zoom != 1f || rotation != 0f) {
                    onGestureTransform(centroid, pan, zoom, rotation)
                }
                event.changes.forEach { change ->
                    if (change.position != change.previousPosition) change.consume()
                }
            }
        }
        onGestureEnd()
        if (!moved && !canceled) onTap(down.position)
    }
}
