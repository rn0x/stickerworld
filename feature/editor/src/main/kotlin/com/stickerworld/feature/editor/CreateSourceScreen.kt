package com.stickerworld.feature.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File

private val RecordAccent = Color(0xFFEC4899)

@Suppress("LongMethod") // Pickers plus the static/animated card sets in one screen.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSourceScreen(
    animated: Boolean,
    onMediaPicked: (Uri, String) -> Unit,
    onOpenSound: () -> Unit,
    onOpenVoice: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            if (uri != null) {
                onMediaPicked(uri, EditorViewModel.MEDIA_TYPE_IMAGE)
            }
        }

    val videoPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            if (uri != null) {
                onMediaPicked(uri, EditorViewModel.MEDIA_TYPE_VIDEO)
            }
        }

    val gifPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                onMediaPicked(uri, EditorViewModel.MEDIA_TYPE_GIF)
            }
        }

    val cameraLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture(),
        ) { success ->
            if (success) {
                pendingCameraUri?.let { onMediaPicked(it, EditorViewModel.MEDIA_TYPE_IMAGE) }
            }
        }

    fun launchCamera() {
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        val photo = File(directory, "capture_${System.currentTimeMillis()}.jpg")
        val uri =
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photo,
            )
        pendingCameraUri = uri
        runCatching { cameraLauncher.launch(uri) }
    }

    val sources =
        if (animated) {
            listOf(
                SourceSpec(
                    icon = Icons.Outlined.Movie,
                    title = R.string.create_video_title,
                    subtitle = R.string.create_video_subtitle,
                    badge = R.string.create_badge_sound,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                        )
                    },
                ),
                SourceSpec(
                    icon = Icons.Outlined.Gif,
                    title = R.string.create_gif_title,
                    subtitle = R.string.create_gif_subtitle,
                    badge = R.string.create_badge_silent,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = { gifPicker.launch(arrayOf("image/gif")) },
                ),
                SourceSpec(
                    icon = Icons.Outlined.GraphicEq,
                    title = R.string.create_sound_title,
                    subtitle = R.string.create_sound_subtitle,
                    badge = R.string.create_badge_branded,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onClick = onOpenSound,
                ),
                SourceSpec(
                    icon = Icons.Outlined.Mic,
                    title = R.string.create_voice_title,
                    subtitle = R.string.create_voice_subtitle,
                    badge = R.string.create_badge_record,
                    accent = RecordAccent,
                    onClick = onOpenVoice,
                ),
            )
        } else {
            listOf(
                SourceSpec(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = R.string.create_gallery_title,
                    subtitle = R.string.create_gallery_subtitle,
                    badge = R.string.create_badge_png_jpeg,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                ),
                SourceSpec(
                    icon = Icons.Outlined.PhotoCamera,
                    title = R.string.create_camera_title,
                    subtitle = R.string.create_camera_subtitle,
                    badge = R.string.create_badge_photo,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = ::launchCamera,
                ),
            )
        }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.create_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.create_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
        ) {
            Spacer(Modifier.height(8.dp))
            SourceHero(animated = animated)
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.create_sources_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sources.forEachIndexed { index, source ->
                    SourceCard(index = index, source = source)
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

private data class SourceSpec(
    val icon: ImageVector,
    val title: Int,
    val subtitle: Int,
    val badge: Int,
    val accent: Color,
    val onClick: () -> Unit,
)

@Suppress("LongMethod") // Gradient badge and type copy share one hero.
@Composable
private fun SourceHero(animated: Boolean) {
    val accent =
        if (animated) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        }
    val shape = RoundedCornerShape(26.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.22f),
                                accent.copy(alpha = 0.06f),
                                Color.Transparent,
                            ),
                        ),
                    ),
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(accent, accent.copy(alpha = 0.62f)),
                                ),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector =
                            if (animated) {
                                Icons.Outlined.Animation
                            } else {
                                Icons.Outlined.Image
                            },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(27.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            stringResource(
                                if (animated) {
                                    R.string.create_pack_type_animated
                                } else {
                                    R.string.create_pack_type_static
                                },
                            ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text =
                            stringResource(
                                if (animated) {
                                    R.string.create_header_animated
                                } else {
                                    R.string.create_header_static
                                },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Suppress("LongMethod") // Icon, badge, copy and chevron share one card.
@Composable
private fun SourceCard(
    index: Int,
    source: SourceSpec,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.976f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sourceCardScale",
    )
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(45L * index.coerceAtMost(8))
        entered = true
    }
    val appear by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = LinearOutSlowInEasing),
        label = "sourceCardAppear",
    )

    Surface(
        onClick = source.onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border =
            BorderStroke(
                1.dp,
                source.accent.copy(alpha = if (pressed) 0.48f else 0.18f),
            ),
        interactionSource = interaction,
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = appear
                    scaleX = scale
                    scaleY = scale
                    translationY = (1f - appear) * 16.dp.toPx()
                },
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    source.accent.copy(alpha = 0.95f),
                                    source.accent.copy(alpha = 0.6f),
                                ),
                            ),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = source.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(source.title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(source.badge),
                        fontSize = 10.sp,
                        color = source.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(source.accent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(source.subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint =
                    if (pressed) {
                        source.accent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
