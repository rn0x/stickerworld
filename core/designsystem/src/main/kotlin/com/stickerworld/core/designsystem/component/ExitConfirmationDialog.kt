package com.stickerworld.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stickerworld.core.designsystem.R
import com.stickerworld.core.designsystem.theme.BrandAmber
import com.stickerworld.core.designsystem.theme.BrandAmberLight
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val STAR_COUNT = 5

/**
 * Last screen before the app closes: confirm the exit and offer a Play Store
 * rating, since leaving is when a happy user is most likely to write one.
 */
@Composable
fun ExitConfirmationDialog(
    onExit: () -> Unit,
    onRate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val scale = remember { Animatable(0.92f) }
        val alpha = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { alpha.animateTo(1f, tween(durationMillis = 160)) }
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
            )
        }

        val shape = RoundedCornerShape(32.dp)
        Column(
            modifier =
                modifier
                    .padding(horizontal = 26.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        this.alpha = alpha.value
                    }.clip(shape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = shape,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExitHeader()
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.exit_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.exit_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                StarRow()
                Spacer(Modifier.height(20.dp))
                BrandGradientButton(
                    text = stringResource(R.string.exit_rate),
                    icon = Icons.Rounded.Star,
                    onClick = onRate,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp),
                )
                Spacer(Modifier.height(10.dp))
                ExitButton(onClick = onExit)
            }
        }
    }
}

@Composable
private fun ExitHeader() {
    val glow = rememberInfiniteTransition(label = "exit-glow")
    val pulse by glow.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(2_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "exit-pulse",
    )
    val drift by glow.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_600, easing = LinearEasing), RepeatMode.Reverse),
        label = "exit-drift",
    )

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(154.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            GradientStart.copy(alpha = 0.26f),
                            GradientEnd.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                    ),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(150.dp)
                    .scale(pulse)
                    .background(
                        Brush.radialGradient(
                            listOf(GradientEnd.copy(alpha = 0.28f), Color.Transparent),
                        ),
                    ),
        )
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = GradientStart.copy(alpha = 0.35f),
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 38.dp, top = 30.dp)
                    .offset(y = (drift * 6f).dp)
                    .size(20.dp),
        )
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = GradientEnd.copy(alpha = 0.35f),
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 44.dp, bottom = 26.dp)
                    .offset(y = ((1f - drift) * 6f).dp)
                    .size(16.dp),
        )
        ExitHeaderLogo()
    }
}

@Composable
private fun ExitHeaderLogo() {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier =
            Modifier
                .size(86.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
                        ),
                    ),
                ).border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = shape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        BrandMark(modifier = Modifier.size(58.dp))
    }
}

/** Five stars with a slow shimmer, hinting at the rating without asking for it twice. */
@Composable
private fun StarRow() {
    val transition = rememberInfiniteTransition(label = "exit-stars")
    val head by transition.animateFloat(
        initialValue = -1.6f,
        targetValue = STAR_COUNT + 0.6f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = LinearEasing), RepeatMode.Restart),
        label = "exit-shimmer",
    )

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(STAR_COUNT) { index ->
            val light = (1f - abs(index - head) / 1.5f).coerceIn(0f, 1f)
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = lerp(BrandAmber, BrandAmberLight, light),
                modifier =
                    Modifier
                        .size(28.dp)
                        .scale(1f + light * 0.14f),
            )
        }
    }
}

@Composable
private fun ExitButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    val tint = MaterialTheme.colorScheme.error
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(shape)
                .background(tint.copy(alpha = 0.07f))
                .border(width = 1.dp, color = tint.copy(alpha = 0.28f), shape = shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Logout,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.exit_confirm),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
        )
    }
}
