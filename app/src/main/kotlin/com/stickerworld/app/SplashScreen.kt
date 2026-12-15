package com.stickerworld.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerworld.app.navigation.StickerWorldApp
import com.stickerworld.core.ads.AdUnits
import com.stickerworld.core.designsystem.component.BrandMark
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private const val SPLASH_DURATION_MS = 2_000L

/**
 * Shows the branded intro once per activity launch, then reveals the app.
 */
@Composable
fun StickerWorldRoot(
    appVersion: String,
    adUnits: AdUnits,
    showAds: Boolean,
) {
    var splashVisible by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (splashVisible) {
            delay(SPLASH_DURATION_MS)
            splashVisible = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        StickerWorldApp(
            appVersion = appVersion,
            adUnits = adUnits,
            showAds = showAds,
            exitGuardEnabled = !splashVisible,
        )
        AnimatedVisibility(
            visible = splashVisible,
            exit = fadeOut(animationSpec = tween(durationMillis = 520)),
        ) {
            BrandSplash()
        }
    }
}

@Suppress("LongMethod") // One full-screen intro: background, badges, logo and copy.
@Composable
private fun BrandSplash() {
    val transition = rememberInfiniteTransition(label = "splash")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1_800), RepeatMode.Reverse),
        label = "pulse",
    )
    val reveal by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_000), RepeatMode.Reverse),
        label = "reveal",
    )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF07070F), Color(0xFF120F2B), Color(0xFF071B21)),
                    ),
                ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.55f
            val first =
                Offset(
                    x = size.width * (0.22f + 0.12f * cos(drift * 2f * Math.PI.toFloat())),
                    y = size.height * 0.28f,
                )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(GradientStart.copy(alpha = 0.34f), Color.Transparent),
                        center = first,
                        radius = radius,
                    ),
                radius = radius,
                center = first,
            )
            val second =
                Offset(
                    x = size.width * (0.78f + 0.1f * sin(drift * 2f * Math.PI.toFloat())),
                    y = size.height * 0.72f,
                )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(GradientEnd.copy(alpha = 0.28f), Color.Transparent),
                        center = second,
                        radius = radius * 0.9f,
                    ),
                radius = radius * 0.9f,
                center = second,
            )
        }

        FloatingBadge(
            icon = Icons.Outlined.EmojiEmotions,
            tint = Color(0xFFFFC55C),
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .systemBarsPadding()
                    .padding(start = 30.dp, top = 56.dp)
                    .offset(y = (drift * 26f).dp),
        )
        FloatingBadge(
            icon = Icons.Outlined.Favorite,
            tint = Color(0xFFFF7A9B),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .systemBarsPadding()
                    .padding(end = 38.dp, top = 118.dp)
                    .offset(y = ((1f - drift) * 30f).dp),
        )
        FloatingBadge(
            icon = Icons.Outlined.GraphicEq,
            tint = Color(0xFF6FF3E4),
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 44.dp, bottom = 140.dp)
                    .offset(y = ((1f - drift) * 34f).dp),
        )
        FloatingBadge(
            icon = Icons.Outlined.AutoAwesome,
            tint = Color(0xFFB9A6FF),
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 34.dp, bottom = 190.dp)
                    .offset(y = (drift * 22f).dp),
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier =
                        Modifier
                            .size(184.dp)
                            .scale(pulse)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(GradientStart.copy(alpha = 0.32f), Color.Transparent),
                                ),
                            ),
                )
                Box(
                    modifier =
                        Modifier
                            .size(128.dp)
                            .clip(RoundedCornerShape(36.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)),
                                ),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    BrandMark(modifier = Modifier.size(104.dp))
                }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.app_name),
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.splash_tagline),
                color = Color.White.copy(alpha = 0.62f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.alpha(0.35f + reveal * 0.5f),
            ) {
                repeat(3) { index ->
                    Box(
                        modifier =
                            Modifier
                                .size(width = 26.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == 1) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.42f)
                                    },
                                ),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.splash_loading),
                color = Color.White.copy(alpha = 0.42f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun FloatingBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.07f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}
