package com.stickerworld.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart

/**
 * The Sticker World mark: a rounded speech bubble whose lower edge turns into a
 * sound wave. Scales cleanly from 16 dp to the splash screen.
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val semanticsModifier =
        if (contentDescription == null) {
            Modifier
        } else {
            Modifier.semantics { this.contentDescription = contentDescription }
        }

    Canvas(modifier = modifier.then(semanticsModifier)) {
        val unit = size.minDimension / 512f
        val brush =
            Brush.linearGradient(
                colors = listOf(GradientStart, GradientEnd),
                start = Offset(56f * unit, 56f * unit),
                end = Offset(456f * unit, 456f * unit),
            )

        drawRoundRect(
            brush = brush,
            topLeft = Offset(56f * unit, 56f * unit),
            size = Size(400f * unit, 400f * unit),
            cornerRadius = CornerRadius(104f * unit, 104f * unit),
        )

        val tail =
            Path().apply {
                moveTo(132f * unit, 428f * unit)
                lineTo(132f * unit, 486f * unit)
                cubicTo(
                    132f * unit,
                    502f * unit,
                    149f * unit,
                    512f * unit,
                    163f * unit,
                    504f * unit,
                )
                lineTo(221f * unit, 470f * unit)
                close()
            }
        drawPath(path = tail, brush = brush)

        val bars =
            listOf(
                floatArrayOf(156f, 224f, 24f, 64f),
                floatArrayOf(200f, 192f, 24f, 128f),
                floatArrayOf(244f, 164f, 24f, 184f),
                floatArrayOf(288f, 192f, 24f, 128f),
                floatArrayOf(332f, 224f, 24f, 64f),
            )
        bars.forEach { bar ->
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(bar[0] * unit, bar[1] * unit),
                size = Size(bar[2] * unit, bar[3] * unit),
                cornerRadius = CornerRadius(12f * unit, 12f * unit),
            )
        }
    }
}
