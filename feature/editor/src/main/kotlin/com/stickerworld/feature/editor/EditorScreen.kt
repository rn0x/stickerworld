package com.stickerworld.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickerworld.core.designsystem.component.BrandGradientButton
import com.stickerworld.core.designsystem.error.ErrorReportDialog
import com.stickerworld.core.designsystem.error.causeOrNull
import com.stickerworld.core.designsystem.error.collectErrorReport
import com.stickerworld.core.designsystem.error.describe
import com.stickerworld.core.media.video.GifFrameExtractor
import com.stickerworld.core.media.video.VideoFrameExtractor
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import androidx.compose.foundation.Canvas as ComposeCanvas
import com.stickerworld.core.designsystem.R as DesignR

@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = state.busy && viewModel.mediaType != EditorViewModel.MEDIA_TYPE_IMAGE) {
        viewModel.cancelAnimatedSave()
    }

    val sourceBitmap by produceState<Bitmap?>(initialValue = null, viewModel.imageUri) {
        value =
            withContext(Dispatchers.IO) {
                when (viewModel.mediaType) {
                    EditorViewModel.MEDIA_TYPE_VIDEO ->
                        VideoFrameExtractor(context, Uri.parse(viewModel.imageUri)).use { it.firstFrame() }
                    EditorViewModel.MEDIA_TYPE_GIF ->
                        GifFrameExtractor(context, Uri.parse(viewModel.imageUri)).use { it.firstFrame() }
                    else -> decodeBitmap(context, Uri.parse(viewModel.imageUri))
                }
            }
    }

    var userScale by rememberSaveable { mutableFloatStateOf(1f) }
    var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable { mutableFloatStateOf(0f) }
    var boxSizePx by remember { mutableIntStateOf(1) }
    var showPackPicker by remember { mutableStateOf(false) }
    var reportTitle by remember { mutableStateOf<String?>(null) }
    var reportLog by remember { mutableStateOf("") }

    LaunchedEffect(state.savedPackId) {
        state.savedPackId?.let { packId ->
            viewModel.consumeSavedPack()
            onSaved(packId)
        }
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val text = context.getString(message.stringRes())
        if (message.isReportable()) {
            val action =
                snackbarHostState.showSnackbar(
                    message = text,
                    actionLabel = context.getString(DesignR.string.error_report_action),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
            if (action == SnackbarResult.ActionPerformed) {
                reportLog =
                    collectErrorReport(
                        context = context,
                        screen = "editor",
                        issue = message.code(),
                        detail = state.failure.describe(),
                        cause = state.failure.causeOrNull(),
                    )
                reportTitle = text
            }
        } else {
            snackbarHostState.showSnackbar(text)
        }
        viewModel.consumeMessage()
    }

    reportTitle?.let { title ->
        ErrorReportDialog(
            title = title,
            log = reportLog,
            onDismiss = { reportTitle = null },
        )
    }

    val wantsAnimated = viewModel.mediaType != EditorViewModel.MEDIA_TYPE_IMAGE
    val targetPack = state.targetPack
    val compatiblePacks = state.packs.filter { it.stickerCount == 0 || it.animated == wantsAnimated }
    var showTypeMismatch by remember { mutableStateOf(false) }

    fun saveTo(
        packId: String?,
        newPackName: String,
        newPackPublisher: String,
    ) {
        val bitmap = sourceBitmap ?: return
        if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_IMAGE) {
            val sticker =
                renderSticker(
                    source = bitmap,
                    displaySizePx = boxSizePx,
                    userScale = userScale,
                    offset = Offset(offsetX, offsetY),
                )
            viewModel.saveSticker(sticker, packId, newPackName, newPackPublisher)
        } else {
            viewModel.saveAnimatedSticker(
                uri = viewModel.imageUri,
                source =
                    if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_VIDEO) {
                        AnimatedSource.VIDEO
                    } else {
                        AnimatedSource.GIF
                    },
                transform =
                    StickerTransform(
                        userScale = userScale,
                        offsetX = offsetX,
                        offsetY = offsetY,
                        displaySizePx = boxSizePx,
                    ),
                packId = packId,
                newPackName = newPackName,
                newPackPublisher = newPackPublisher,
            )
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.editor_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            BrandGradientButton(
                text =
                    if (state.busy) {
                        stringResource(R.string.editor_saving)
                    } else {
                        stringResource(R.string.editor_save)
                    },
                onClick = {
                    val target = targetPack
                    when {
                        viewModel.initialPackId == null -> showPackPicker = true
                        target == null -> Unit
                        target.accepts(wantsAnimated) -> saveTo(target.id, "", "")
                        else -> showTypeMismatch = true
                    }
                },
                enabled =
                    sourceBitmap != null &&
                        !state.busy &&
                        (viewModel.initialPackId == null || targetPack != null),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            EditorBody(
                bitmap = sourceBitmap,
                state = state,
                animated = wantsAnimated,
                userScale = userScale,
                offset = Offset(offsetX, offsetY),
                onTransform = { scale, offset ->
                    userScale = scale
                    offsetX = offset.x
                    offsetY = offset.y
                },
                onSizeChanged = { boxSizePx = it },
                onEmojiSelect = viewModel::selectEmoji,
            )
        }
    }

    if (showPackPicker) {
        SaveToPackDialog(
            packs = compatiblePacks,
            busy = state.busy,
            initialPackId = viewModel.initialPackId,
            onDismiss = { showPackPicker = false },
            onConfirm = { packId, newPackName, newPackPublisher ->
                saveTo(packId, newPackName, newPackPublisher)
                showPackPicker = false
            },
        )
    }

    if (showTypeMismatch) {
        AlertDialog(
            onDismissRequest = { showTypeMismatch = false },
            title = { Text(stringResource(R.string.editor_type_mismatch_title)) },
            text = { Text(stringResource(R.string.editor_type_mismatch_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTypeMismatch = false
                        showPackPicker = true
                    },
                ) {
                    Text(stringResource(R.string.editor_type_mismatch_new_pack))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTypeMismatch = false }) {
                    Text(stringResource(R.string.editor_cancel))
                }
            },
        )
    }

    if (state.busy) {
        ProcessingOverlay(
            progress = state.progress,
            onCancel =
                if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_IMAGE) {
                    null
                } else {
                    viewModel::cancelAnimatedSave
                },
        )
    }
}

@Suppress("LongParameterList") // Mirrors the editor state passed down to the canvas.
@Composable
private fun EditorBody(
    bitmap: Bitmap?,
    state: EditorUiState,
    animated: Boolean,
    userScale: Float,
    offset: Offset,
    onTransform: (Float, Offset) -> Unit,
    onSizeChanged: (Int) -> Unit,
    onEmojiSelect: (String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StickerCanvas(
            bitmap = bitmap,
            userScale = userScale,
            offset = offset,
            onTransform = onTransform,
            onSizeChanged = onSizeChanged,
        )
        if (animated) {
            Spacer(Modifier.height(12.dp))
            ClipLimitHint()
        }
        Spacer(Modifier.height(14.dp))
        EmojiRow(selected = state.emoji, onSelect = onEmojiSelect)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ClipLimitHint() {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(primary.copy(alpha = 0.10f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Timer,
            contentDescription = null,
            tint = primary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text =
                stringResource(
                    R.string.editor_clip_limit_hint,
                    (AnimatedStickerBuilder.MAX_DURATION_MS / 1_000).toInt(),
                ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StickerCanvas(
    bitmap: Bitmap?,
    userScale: Float,
    offset: Offset,
    onTransform: (Float, Offset) -> Unit,
    onSizeChanged: (Int) -> Unit,
) {
    val currentScale by rememberUpdatedState(userScale)
    val currentOffset by rememberUpdatedState(offset)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .onSizeChanged { onSizeChanged(it.width) }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val newScale = (currentScale * zoom).coerceIn(1f, 6f)
                        val scaleChange = newScale / currentScale
                        val center = Offset(size.width / 2f, size.height / 2f)
                        var newOffset =
                            currentOffset + pan +
                                (centroid - center - currentOffset) * (1f - scaleChange)
                        val maxX = (newScale - 1f) * size.width / 2f
                        val maxY = (newScale - 1f) * size.height / 2f
                        newOffset =
                            Offset(
                                newOffset.x.coerceIn(-maxX, maxX),
                                newOffset.y.coerceIn(-maxY, maxY),
                            )
                        onTransform(newScale, newOffset)
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        CheckerboardBackground()
        if (bitmap == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = userScale
                            scaleY = userScale
                            translationX = offset.x
                            translationY = offset.y
                        },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun CheckerboardBackground() {
    val cellColor = MaterialTheme.colorScheme.surfaceVariant
    val backgroundColor = MaterialTheme.colorScheme.surface
    ComposeCanvas(modifier = Modifier.fillMaxSize()) {
        drawRect(backgroundColor)
        val cell = 20.dp.toPx()
        var row = 0
        var y = 0f
        while (y < size.height) {
            var column = 0
            var x = 0f
            while (x < size.width) {
                if ((row + column) % 2 == 0) {
                    drawRect(cellColor, topLeft = Offset(x, y), size = Size(cell, cell))
                }
                x += cell
                column++
            }
            y += cell
            row++
        }
    }
}

@Composable
private fun ProcessingOverlay(
    progress: Float?,
    onCancel: (() -> Unit)? = null,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.editor_processing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val value = progress
                if (value != null) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { value },
                        modifier = Modifier.width(200.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${(value * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onCancel != null) {
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.editor_stop_processing))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiRow(
    selected: String,
    onSelect: (String) -> Unit,
) {
    val emojis =
        listOf(
            "😀", "😂", "😍", "😘", "😎", "😢", "😡",
            "👍", "👏", "🔥", "❤️", "💔", "🥰", "🤔",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        emojis.forEach { emoji ->
            Box(
                modifier =
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (emoji == selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable { onSelect(emoji) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = 22.sp)
            }
        }
    }
}

@Suppress("UnusedPrivateMember") // Reused by the upcoming dedicated sound-sticker flow.
@Composable
private fun SoundRow(
    durationMs: Long,
    hasSound: Boolean,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.GraphicEq,
            contentDescription = null,
            tint = if (hasSound) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.editor_sound_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text =
                    if (hasSound) {
                        stringResource(R.string.editor_sound_attached, durationMs / 1000f)
                    } else {
                        stringResource(R.string.editor_sound_none)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onOpen) {
            Text(stringResource(R.string.editor_manage_sound))
        }
    }
}

@Suppress("LongMethod") // Dialog with two validated fields and a dynamic list.
@Composable
private fun SaveToPackDialog(
    packs: List<PackSummary>,
    busy: Boolean,
    initialPackId: String?,
    onDismiss: () -> Unit,
    onConfirm: (packId: String?, newPackName: String, newPackPublisher: String) -> Unit,
) {
    var selectedIndex by remember(packs, initialPackId) {
        val initial = packs.indexOfFirst { it.id == initialPackId }
        mutableIntStateOf(if (initial >= 0) initial + 1 else 0)
    }
    var newPackName by remember { mutableStateOf("") }
    var newPackPublisher by remember { mutableStateOf("") }
    val createNew = selectedIndex == 0
    val defaultPackName = stringResource(R.string.editor_default_pack_name)
    val defaultPublisher = stringResource(R.string.editor_default_pack_author)
    val effectiveName = newPackName.ifBlank { defaultPackName }
    val effectiveAuthor = newPackPublisher.ifBlank { defaultPublisher }
    val validText =
        PackText.isValidName(effectiveName) && PackText.isValidAuthor(effectiveAuthor)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_pick_pack_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                PackOption(
                    label = stringResource(R.string.editor_new_pack),
                    selected = createNew,
                    onClick = { selectedIndex = 0 },
                )
                packs.forEachIndexed { index, pack ->
                    PackOption(
                        label = "${pack.name} (${pack.stickerCount})",
                        selected = selectedIndex == index + 1,
                        onClick = { selectedIndex = index + 1 },
                    )
                }
                if (createNew) {
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = newPackName,
                        onValueChange = { newPackName = it },
                        label = { Text(stringResource(R.string.editor_new_pack_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = newPackPublisher,
                        onValueChange = { newPackPublisher = it },
                        label = { Text(stringResource(R.string.editor_new_pack_author)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!validText) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.editor_pack_text_invalid),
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
                    if (createNew) {
                        onConfirm(
                            null,
                            newPackName.ifBlank { defaultPackName },
                            newPackPublisher.ifBlank { defaultPublisher },
                        )
                    } else {
                        onConfirm(packs[selectedIndex - 1].id, "", "")
                    }
                },
                enabled = !busy && (!createNew || validText),
            ) {
                Text(
                    if (busy) stringResource(R.string.editor_saving) else stringResource(R.string.editor_save),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_cancel))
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
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                )
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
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

@Suppress("UnusedPrivateMember") // Reused by the upcoming dedicated sound-sticker flow.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoundSheet(
    state: EditorUiState,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onImport: () -> Unit,
    onClear: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_sound_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.editor_sound_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))

            if (state.recording) {
                Text(
                    text = stringResource(R.string.editor_recording, state.recordingMs / 1000f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (state.recordingMs / 10_000f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                    Icon(imageVector = Icons.Outlined.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.editor_stop_recording))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onStart, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Outlined.Mic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.editor_record))
                    }
                    OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Outlined.LibraryMusic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.editor_import))
                    }
                }
                if (state.soundBytes != null) {
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text =
                                stringResource(
                                    R.string.editor_sound_attached,
                                    state.soundDurationMs / 1000f,
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.editor_remove_sound),
                            )
                        }
                    }
                }
            }
        }
    }
}

@StringRes
private fun EditorMessage.stringRes(): Int =
    when (this) {
        EditorMessage.RecordFailed -> R.string.editor_message_record_failed
        EditorMessage.RecordingEmpty -> R.string.editor_message_recording_empty
        EditorMessage.SoundEncodeFailed -> R.string.editor_message_sound_failed
        EditorMessage.SoundImportFailed -> R.string.editor_message_import_failed
        EditorMessage.EncodeFailed -> R.string.editor_message_encode_failed
        EditorMessage.SaveFailed -> R.string.editor_message_save_failed
        EditorMessage.PackFull -> R.string.editor_message_pack_full
        EditorMessage.MixedStickerTypes -> R.string.editor_message_mixed
        EditorMessage.MicrophoneDenied -> R.string.editor_message_mic_denied
        EditorMessage.ProcessingCancelled -> R.string.editor_message_cancelled
        EditorMessage.WrongPackType -> R.string.editor_message_wrong_pack_type
    }

/** Stable ids for support: they survive translations and UI rewording. */
private fun EditorMessage.code(): String =
    when (this) {
        EditorMessage.RecordFailed -> "record_failed"
        EditorMessage.RecordingEmpty -> "recording_empty"
        EditorMessage.SoundEncodeFailed -> "sound_encode_failed"
        EditorMessage.SoundImportFailed -> "sound_import_failed"
        EditorMessage.EncodeFailed -> "encode_failed"
        EditorMessage.SaveFailed -> "save_failed"
        EditorMessage.PackFull -> "pack_full"
        EditorMessage.MixedStickerTypes -> "mixed_types"
        EditorMessage.MicrophoneDenied -> "mic_denied"
        EditorMessage.ProcessingCancelled -> "cancelled"
        EditorMessage.WrongPackType -> "wrong_pack_type"
    }

/** Only real failures offer the log; guidance and cancellations do not. */
private fun EditorMessage.isReportable(): Boolean =
    this in
        setOf(
            EditorMessage.RecordFailed,
            EditorMessage.SoundEncodeFailed,
            EditorMessage.SoundImportFailed,
            EditorMessage.EncodeFailed,
            EditorMessage.SaveFailed,
            EditorMessage.PackFull,
            EditorMessage.MixedStickerTypes,
            EditorMessage.WrongPackType,
        )

private fun PackSummary.accepts(animatedSticker: Boolean): Boolean = stickerCount == 0 || animated == animatedSticker

private fun renderSticker(
    source: Bitmap,
    displaySizePx: Int,
    userScale: Float,
    offset: Offset,
): Bitmap {
    val output =
        Bitmap.createBitmap(
            EditorViewModel.STICKER_SIZE,
            EditorViewModel.STICKER_SIZE,
            Bitmap.Config.ARGB_8888,
        )
    val canvas = Canvas(output)
    val target = EditorViewModel.STICKER_SIZE.toFloat()
    val factor = target / max(1, displaySizePx)
    val baseScale = max(target / source.width, target / source.height)
    val totalScale = baseScale * userScale
    val drawX = (target - source.width * totalScale) / 2f + offset.x * factor
    val drawY = (target - source.height * totalScale) / 2f + offset.y * factor
    canvas.save()
    canvas.translate(drawX, drawY)
    canvas.scale(totalScale, totalScale)
    canvas.drawBitmap(
        source,
        0f,
        0f,
        Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
    )
    canvas.restore()
    return output
}
