package com.stickerworld.feature.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickerworld.core.designsystem.component.BrandGradientButton
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Suppress("LongMethod", "CyclomaticComplexMethod") // One screen owns its preview, recorder, picker and save bar.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundStudioScreen(
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SoundStudioViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showPackPicker by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var autoRecordStarted by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.startRecording() else viewModel.reportPermissionDenied()
        }

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importSound(uri.toString())
        }

    LaunchedEffect(state.savedPackId) {
        state.savedPackId?.let { packId ->
            viewModel.consumeSavedPack()
            onSaved(packId)
        }
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(context.getString(message.stringRes()))
        viewModel.consumeMessage()
    }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
            viewModel.cancelRecording()
        }
    }

    fun requestRecording() {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startRecording() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(viewModel.autoRecord, state.selectedPackId) {
        if (viewModel.autoRecord && !autoRecordStarted && state.selectedPackId != null) {
            autoRecordStarted = true
            requestRecording()
        }
    }

    fun togglePlayback() {
        val bytes = state.soundBytes ?: return
        player?.release()
        player = null
        if (playing) {
            playing = false
            return
        }
        scope.launch {
            val file = writePreview(context, bytes)
            if (file == null) return@launch
            val mediaPlayer =
                withContext(Dispatchers.Main) {
                    runCatching {
                        MediaPlayer().apply {
                            setDataSource(file.path)
                            setOnCompletionListener { playing = false }
                            prepare()
                            start()
                        }
                    }.getOrNull()
                }
            if (mediaPlayer == null) {
                playing = false
            } else {
                player = mediaPlayer
                playing = true
            }
        }
    }

    val selectedPack = state.packs.firstOrNull { it.id == state.selectedPackId }
    val previewName =
        selectedPack?.name
            ?: state.newPackName.ifBlank { stringResource(R.string.sound_default_pack_name) }
    val previewAuthor =
        if (selectedPack != null) {
            stringResource(R.string.sound_pack_sticker_count, selectedPack.stickerCount)
        } else {
            state.newPackPublisher.ifBlank { stringResource(R.string.sound_default_pack_author) }
        }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sound_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.sound_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.sound_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                SoundPreview(
                    name = previewName,
                    author = previewAuthor,
                    recording = state.recording,
                    amplitude = state.amplitude,
                    hasSound = state.soundBytes != null,
                    playing = playing,
                    onPlay = ::togglePlayback,
                )
                Spacer(Modifier.height(18.dp))
                SoundStatus(
                    recording = state.recording,
                    recordingMs = state.recordingMs,
                    amplitude = state.amplitude,
                    durationMs = state.soundDurationMs,
                    hasSound = state.soundBytes != null,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.recording) {
                        OutlinedButton(
                            onClick = viewModel::stopRecording,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.sound_stop))
                        }
                    } else {
                        OutlinedButton(
                            onClick = ::requestRecording,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.sound_record))
                        }
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.recording && !state.busy,
                    ) {
                        Icon(Icons.Outlined.LibraryMusic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sound_import))
                    }
                }
                Spacer(Modifier.height(22.dp))
                TargetPackCard(
                    name = previewName,
                    author = previewAuthor,
                    showChange = state.selectedPackId == null,
                    onChange = { showPackPicker = true },
                )
                Spacer(Modifier.height(20.dp))
            }
            BrandGradientButton(
                text =
                    if (state.busy) {
                        stringResource(R.string.sound_saving)
                    } else {
                        stringResource(R.string.sound_save)
                    },
                onClick = viewModel::save,
                enabled = state.soundBytes != null && !state.recording && !state.busy,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
            )
        }
    }

    if (showPackPicker) {
        PackPickerDialog(
            packs = state.packs.filter { it.animated },
            initialPackId = state.selectedPackId,
            initialName = state.newPackName,
            initialAuthor = state.newPackPublisher,
            onDismiss = { showPackPicker = false },
            onConfirm = { packId, name, author ->
                viewModel.selectPack(packId)
                viewModel.updateNewPackName(name)
                viewModel.updateNewPackPublisher(author)
                showPackPicker = false
            },
        )
    }

    if (state.busy) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.sound_processing),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundPreview(
    name: String,
    author: String,
    recording: Boolean,
    amplitude: Float,
    hasSound: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(GradientStart, GradientEnd))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .size(128.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                WaveBars(
                    amplitude = if (recording) amplitude else 0.6f,
                    color = Color.White,
                    modifier = Modifier.size(width = 84.dp, height = 56.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = author,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
            )
        }
        if (hasSound && !recording) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f))
                        .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription =
                        stringResource(
                            if (playing) R.string.sound_stop_playback else R.string.sound_play,
                        ),
                    tint = GradientStart,
                )
            }
        }
    }
}

@Composable
private fun WaveBars(
    amplitude: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val weights = listOf(0.32f, 0.62f, 1f, 0.62f, 0.32f)
        val gap = size.width * 0.07f
        val barWidth = (size.width - gap * (weights.size - 1)) / weights.size
        val boost = 0.35f + amplitude.coerceIn(0f, 1f) * 0.65f
        weights.forEachIndexed { index, weight ->
            val barHeight = (size.height * weight * boost).coerceIn(barWidth, size.height)
            val left = index * (barWidth + gap)
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun SoundStatus(
    recording: Boolean,
    recordingMs: Long,
    amplitude: Float,
    durationMs: Long,
    hasSound: Boolean,
) {
    val text =
        when {
            recording -> stringResource(R.string.sound_recording, recordingMs / 1000f)
            hasSound -> stringResource(R.string.sound_ready, durationMs / 1000f)
            else -> stringResource(R.string.sound_empty)
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.GraphicEq,
            contentDescription = null,
            tint =
                if (recording || hasSound) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (recording) {
            Spacer(Modifier.width(10.dp))
            LiveWave(amplitude = amplitude)
        }
    }
}

@Composable
private fun LiveWave(amplitude: Float) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.size(width = 56.dp, height = 18.dp)) {
        val count = 12
        val step = size.width / count
        repeat(count) { index ->
            val phase = sin((index / count.toFloat()) * 2f * PI.toFloat())
            val height = size.height * (0.35f + abs(phase) * 0.65f) * amplitude.coerceIn(0.2f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * step, (size.height - height) / 2f),
                size = Size(step * 0.55f, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(step / 4f, step / 4f),
            )
        }
    }
}

@Composable
private fun TargetPackCard(
    name: String,
    author: String,
    showChange: Boolean,
    onChange: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sound_target_pack),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.sound_target_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showChange) {
                TextButton(onClick = onChange) {
                    Text(stringResource(R.string.sound_change_pack))
                }
            }
        }
    }
}

@Suppress("LongMethod") // Pack list, new-pack fields and validation in one dialog.
@Composable
private fun PackPickerDialog(
    packs: List<PackSummary>,
    initialPackId: String?,
    initialName: String,
    initialAuthor: String,
    onDismiss: () -> Unit,
    onConfirm: (packId: String?, name: String, author: String) -> Unit,
) {
    var createNew by remember { mutableStateOf(initialPackId == null) }
    var newName by remember { mutableStateOf(initialName) }
    var newAuthor by remember { mutableStateOf(initialAuthor) }
    var chosenId by remember { mutableStateOf(initialPackId) }
    val effectiveName = newName.ifBlank { stringResource(R.string.sound_default_pack_name) }
    val effectiveAuthor = newAuthor.ifBlank { stringResource(R.string.sound_default_pack_author) }
    val validText = PackText.isValidName(effectiveName) && PackText.isValidAuthor(effectiveAuthor)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sound_pack_dialog_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.sound_existing_packs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                packs.forEach { pack ->
                    PackOption(
                        label = "${pack.name} (${pack.stickerCount})",
                        selected = !createNew && chosenId == pack.id,
                        onClick = {
                            createNew = false
                            chosenId = pack.id
                        },
                    )
                }
                Spacer(Modifier.height(6.dp))
                PackOption(
                    label = stringResource(R.string.sound_new_pack),
                    selected = createNew,
                    onClick = {
                        createNew = true
                        chosenId = null
                    },
                )
                if (createNew) {
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.sound_pack_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = newAuthor,
                        onValueChange = { newAuthor = it },
                        label = { Text(stringResource(R.string.sound_pack_author)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!validText) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.sound_pack_text_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        if (createNew) null else chosenId,
                        effectiveName,
                        effectiveAuthor,
                    )
                },
                enabled = !createNew || validText,
            ) {
                Text(stringResource(R.string.sound_choose))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sound_cancel))
            }
        },
    )
}

@Composable
private fun PackOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                )
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@StringRes
private fun SoundStudioMessage.stringRes(): Int =
    when (this) {
        SoundStudioMessage.RecordFailed -> R.string.sound_message_record_failed
        SoundStudioMessage.RecordingEmpty -> R.string.sound_message_recording_empty
        SoundStudioMessage.SoundEncodeFailed -> R.string.sound_message_encode_failed
        SoundStudioMessage.SoundImportFailed -> R.string.sound_message_import_failed
        SoundStudioMessage.ArtworkFailed -> R.string.sound_message_artwork_failed
        SoundStudioMessage.SaveFailed -> R.string.sound_message_save_failed
        SoundStudioMessage.PackFull -> R.string.sound_message_pack_full
        SoundStudioMessage.MixedStickerTypes -> R.string.sound_message_mixed
        SoundStudioMessage.MicrophoneDenied -> R.string.sound_message_mic_denied
    }

private suspend fun writePreview(
    context: Context,
    bytes: ByteArray,
): File? =
    withContext(Dispatchers.IO) {
        runCatching {
            val extension = if (bytes.isM4a()) "m4a" else "opus"
            File(context.cacheDir, "sound_preview.$extension").apply {
                writeBytes(bytes)
            }
        }.getOrNull()
    }

private fun ByteArray.isM4a(): Boolean =
    size > 8 &&
        this[4] == 'f'.code.toByte() &&
        this[5] == 't'.code.toByte() &&
        this[6] == 'y'.code.toByte() &&
        this[7] == 'p'.code.toByte()
