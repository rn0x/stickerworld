package com.stickerworld.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Stop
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickerworld.core.designsystem.component.BrandGradientButton
import com.stickerworld.core.designsystem.error.ErrorReportDialog
import com.stickerworld.core.designsystem.error.causeOrNull
import com.stickerworld.core.designsystem.error.collectErrorReport
import com.stickerworld.core.designsystem.error.describe
import com.stickerworld.core.media.StickerCompositor
import com.stickerworld.core.media.video.GifFrameExtractor
import com.stickerworld.core.media.video.VideoFrameExtractor
import com.stickerworld.core.model.FitMode
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.model.TextLayer
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedTrim
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.PackText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import com.stickerworld.core.designsystem.R as DesignR

private const val PREVIEW_FRAME_DELAY_MS = 110L
private const val MAX_PREVIEW_STILL_SIZE = 1024
private const val PLAYBACK_FRAME_MAX_SIZE = 768

@Suppress("LongMethod", "CyclomaticComplexMethod", "LongParameterList")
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
    val resources = context.resources
    val layoutDirection = LocalLayoutDirection.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animated = viewModel.mediaType != EditorViewModel.MEDIA_TYPE_IMAGE
    val defaultTool = if (animated) EditorTool.TRIM else EditorTool.FRAME

    BackHandler(enabled = state.busy && animated) {
        viewModel.cancelAnimatedSave()
    }

    val imageBitmap by produceState<Bitmap?>(initialValue = null, viewModel.imageUri, viewModel.mediaType) {
        value =
            if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_IMAGE) {
                withContext(Dispatchers.IO) {
                    runCatching { decodeBitmap(context, Uri.parse(viewModel.imageUri)) }
                        .onFailure { error -> android.util.Log.w("EditorScreen", "decode failed", error) }
                        .getOrNull()
                }
            } else {
                null
            }
    }

    var userScale by rememberSaveable { mutableStateOf(1f) }
    var offsetX by rememberSaveable { mutableStateOf(0f) }
    var offsetY by rememberSaveable { mutableStateOf(0f) }
    var fitModeName by rememberSaveable { mutableStateOf(FitMode.FIT.name) }
    val fitMode = remember(fitModeName) { runCatching { FitMode.valueOf(fitModeName) }.getOrDefault(FitMode.FIT) }
    var boxSizePx by remember { mutableIntStateOf(1) }
    var layers by rememberSaveable(stateSaver = TextLayersSaver) { mutableStateOf(emptyList<TextLayer>()) }
    var selectedLayerId by rememberSaveable { mutableStateOf<String?>(null) }
    var trimStartMs by rememberSaveable { mutableLongStateOf(0L) }
    var trimEndMs by rememberSaveable { mutableLongStateOf(0L) }
    var clipDurationMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var previewFrame by remember { mutableStateOf<Bitmap?>(null) }
    var activeToolName by rememberSaveable { mutableStateOf(defaultTool.name) }
    var showPackPicker by remember { mutableStateOf(false) }
    var reportTitle by remember { mutableStateOf<String?>(null) }
    var reportLog by remember { mutableStateOf("") }
    val gestureSession = remember { GestureSession() }
    val panelScrollState = rememberScrollState()

    val restoredTool = runCatching { EditorTool.valueOf(activeToolName) }.getOrDefault(defaultTool)
    val activeTool =
        if (restoredTool == EditorTool.TRIM && !animated) EditorTool.FRAME else restoredTool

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

    LaunchedEffect(viewModel.imageUri, viewModel.mediaType) {
        if (animated) {
            val duration =
                withContext(
                    Dispatchers.IO,
                ) { probeDurationMs(context, Uri.parse(viewModel.imageUri), viewModel.mediaType) }
            clipDurationMs = duration.coerceAtLeast(0L)
            if (clipDurationMs > 0L) {
                val maxEnd = clipDurationMs.coerceAtMost(TrimLimits.MAX_SPAN_MS)
                if (trimEndMs <= trimStartMs || trimEndMs > clipDurationMs) {
                    trimStartMs = 0L
                    trimEndMs = maxEnd
                }
            }
        }
    }

    LaunchedEffect(animated, trimStartMs, trimEndMs, playing, viewModel.imageUri, viewModel.mediaType) {
        if (!animated || playing) return@LaunchedEffect
        val uri = Uri.parse(viewModel.imageUri)
        previewFrame =
            withContext(Dispatchers.IO) {
                extractPreviewFrame(
                    context = context,
                    uri = uri,
                    mediaType = viewModel.mediaType,
                    positionMs = trimStartMs,
                    maxSize = MAX_PREVIEW_STILL_SIZE,
                )
            }
    }

    LaunchedEffect(playing, trimStartMs, trimEndMs, clipDurationMs, viewModel.imageUri, viewModel.mediaType) {
        if (!playing || !animated) return@LaunchedEffect
        val uri = Uri.parse(viewModel.imageUri)
        val startMs = trimStartMs.coerceAtLeast(0L)
        val endMs = (if (trimEndMs > trimStartMs) trimEndMs else clipDurationMs).coerceAtLeast(startMs + 1L)
        val span = (endMs - startMs).coerceAtLeast(1L)
        val gif =
            if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_GIF) {
                withContext(Dispatchers.IO) { runCatching { GifFrameExtractor(context, uri) }.getOrNull() }
            } else {
                null
            }
        val video =
            if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_VIDEO) {
                withContext(Dispatchers.IO) { runCatching { VideoFrameExtractor(context, uri) }.getOrNull() }
            } else {
                null
            }
        if (gif == null && video == null) {
            playing = false
            return@LaunchedEffect
        }
        try {
            val origin = SystemClock.elapsedRealtime()
            while (isActive && playing) {
                val elapsed = (SystemClock.elapsedRealtime() - origin) % span
                val position = startMs + elapsed
                val frame =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            video?.previewFrameAt(position, PLAYBACK_FRAME_MAX_SIZE)
                                ?: gif?.frameAt(position)
                        }.getOrNull()
                    }
                if (frame != null) previewFrame = frame
                delay(PREVIEW_FRAME_DELAY_MS)
            }
        } finally {
            withContext(Dispatchers.IO) {
                runCatching { video?.close() }
                runCatching { gif?.close() }
            }
        }
    }

    val canvasFrame = if (animated) previewFrame else imageBitmap
    val sourceWidth = canvasFrame?.width ?: 1
    val sourceHeight = canvasFrame?.height ?: 1

    val transform =
        remember(userScale, offsetX, offsetY, boxSizePx, fitMode) {
            StickerTransform(
                userScale = userScale,
                offsetX = offsetX,
                offsetY = offsetY,
                displaySizePx = boxSizePx,
                fitMode = fitMode,
            )
        }

    // Position and rotation are applied live at draw time; only style changes
    // invalidate the cached text layouts.
    val layerStyleKey =
        remember(layers) {
            layers.map { it.copy(centerX = 0.5f, centerY = 0.5f, rotation = 0f) }
        }
    val textLayouts =
        remember(resources, layerStyleKey) {
            StickerCompositor.prepareTextLayouts(resources, layers)
        }
    val layerBounds =
        remember(textLayouts, layers) {
            textLayouts.bounds(layers)
        }
    val layerBoxes =
        remember(layerBounds) {
            layerBounds.mapValues { (_, rect) -> LayerBox(rect.width() / 2f, rect.height() / 2f) }
        }
    val selectedLayer = layers.firstOrNull { it.id == selectedLayerId }
    val selectedBox = selectedLayer?.let { layerBoxes[it.id] }

    fun toStickerPoint(position: Offset): Offset {
        val factor = CANVAS_SPACE / boxSizePx.coerceAtLeast(1)
        return Offset(position.x * factor, position.y * factor)
    }

    fun updateLayer(updated: TextLayer) {
        layers = layers.map { if (it.id == updated.id) updated else it }
    }

    fun selectFitMode(mode: FitMode) {
        fitModeName = mode.name
        userScale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    fun resetFrame() {
        userScale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    val wantsAnimated = animated
    val targetPack = state.targetPack
    val compatiblePacks = state.packs.filter { it.stickerCount == 0 || it.animated == wantsAnimated }
    var showTypeMismatch by remember { mutableStateOf(false) }
    val sourceReady =
        if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_IMAGE) {
            imageBitmap != null
        } else {
            true
        }

    fun saveTo(
        packId: String?,
        newPackName: String,
        newPackPublisher: String,
    ) {
        if (!sourceReady) return
        if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_IMAGE) {
            val bitmap = imageBitmap ?: return
            viewModel.saveSticker(
                bitmap = bitmap,
                transform = transform,
                layers = layers,
                packId = packId,
                newPackName = newPackName,
                newPackPublisher = newPackPublisher,
            )
        } else {
            val trim =
                if (trimEndMs > trimStartMs) {
                    AnimatedTrim.of(trimStartMs, trimEndMs)
                } else {
                    AnimatedTrim()
                }
            viewModel.saveAnimatedSticker(
                uri = viewModel.imageUri,
                source =
                    if (viewModel.mediaType == EditorViewModel.MEDIA_TYPE_VIDEO) {
                        AnimatedSource.VIDEO
                    } else {
                        AnimatedSource.GIF
                    },
                transform = transform,
                trim = trim,
                layers = layers,
                packId = packId,
                newPackName = newPackName,
                newPackPublisher = newPackPublisher,
            )
        }
    }

    val defaultText = stringResource(R.string.editor_text_default)
    val defaultFont = if (layoutDirection == LayoutDirection.Rtl) StickerFont.ARABIC_PLEX else StickerFont.LATIN_INTER
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val canvasWeight = if (imeVisible) 0.32f else 0.52f
    val panelWeight = 1f - canvasWeight
    val canResetFrame =
        abs(userScale - 1f) > 0.001f || abs(offsetX) > 0.5f || abs(offsetY) > 0.5f

    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.editor_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text =
                                stringResource(
                                    if (animated) {
                                        R.string.editor_subtitle_animated
                                    } else {
                                        R.string.editor_subtitle_static
                                    },
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.editor_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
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
                icon = Icons.Outlined.SaveAlt,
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
                    sourceReady &&
                        !state.busy &&
                        (viewModel.initialPackId == null || targetPack != null),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(canvasWeight)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val side = minOf(maxWidth.value, maxHeight.value).dp
                    StickerCanvas(
                        frame = canvasFrame,
                        transform = transform,
                        layers = layers,
                        layouts = textLayouts,
                        selectedLayer = selectedLayer,
                        selectedBox = selectedBox,
                        modifier = Modifier.size(side),
                        onSizeChanged = { boxSizePx = it },
                        onTap = { position ->
                            if (boxSizePx > 1) {
                                val point = toStickerPoint(position)
                                val hit =
                                    CanvasGestures.hitTestTextLayer(
                                        layers = layers,
                                        boxes = layerBoxes,
                                        selectedLayerId = selectedLayerId,
                                        pointX = point.x,
                                        pointY = point.y,
                                    )
                                selectedLayerId = hit?.id
                                if (hit != null) activeToolName = EditorTool.TEXT.name
                            }
                        },
                        onGestureStart = { position ->
                            if (boxSizePx > 1) {
                                val point = toStickerPoint(position)
                                val hit =
                                    CanvasGestures.hitTestTextLayer(
                                        layers = layers,
                                        boxes = layerBoxes,
                                        selectedLayerId = selectedLayerId,
                                        pointX = point.x,
                                        pointY = point.y,
                                    )
                                if (hit != null) {
                                    selectedLayerId = hit.id
                                    activeToolName = EditorTool.TEXT.name
                                    gestureSession.target =
                                        CanvasGestureTarget.TextLayerTarget(hit.id)
                                } else {
                                    gestureSession.target = CanvasGestureTarget.Media
                                }
                            }
                        },
                        onGestureTransform = { centroid, pan, zoom, rotation ->
                            when (val target = gestureSession.target) {
                                is CanvasGestureTarget.TextLayerTarget -> {
                                    val current = layers.firstOrNull { it.id == target.layerId }
                                    if (current != null) {
                                        val updated =
                                            CanvasGestures.transformTextLayer(
                                                layer = current,
                                                panX = pan.x,
                                                panY = pan.y,
                                                zoom = zoom,
                                                rotationDelta = rotation,
                                                boxSizePx = boxSizePx,
                                            )
                                        if (updated != current) updateLayer(updated)
                                    }
                                }
                                CanvasGestureTarget.Media -> {
                                    val updated =
                                        CanvasGestures.transformMedia(
                                            userScale = userScale,
                                            offsetX = offsetX,
                                            offsetY = offsetY,
                                            panX = pan.x,
                                            panY = pan.y,
                                            zoom = zoom,
                                            centroidX = centroid.x,
                                            centroidY = centroid.y,
                                            boxSizePx = boxSizePx,
                                            sourceWidth = sourceWidth,
                                            sourceHeight = sourceHeight,
                                            fitMode = fitMode,
                                        )
                                    userScale = updated.userScale
                                    offsetX = updated.offsetX
                                    offsetY = updated.offsetY
                                }
                            }
                        },
                        onGestureEnd = {
                            gestureSession.target = CanvasGestureTarget.Media
                        },
                    )
                }

                CanvasToolbar(
                    animated = animated,
                    playing = playing,
                    onTogglePlay = { playing = !playing },
                    fitMode = fitMode,
                    onFitModeChange = ::selectFitMode,
                    canResetFrame = canResetFrame,
                    onResetFrame = ::resetFrame,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                EditorToolTabs(
                    active = activeTool,
                    showTrim = animated,
                    onSelect = { tool -> activeToolName = tool.name },
                )

                Surface(
                    modifier = Modifier.fillMaxWidth().weight(panelWeight),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(panelScrollState)
                                .padding(horizontal = 16.dp)
                                .padding(top = 14.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (activeTool) {
                            EditorTool.FRAME -> {
                                FrameToolPanel(
                                    userScale = userScale,
                                    canResetFrame = canResetFrame,
                                    onScaleChange = { newScale ->
                                        val updated =
                                            CanvasGestures.transformMedia(
                                                userScale = userScale,
                                                offsetX = offsetX,
                                                offsetY = offsetY,
                                                panX = 0f,
                                                panY = 0f,
                                                zoom = newScale / userScale,
                                                centroidX = boxSizePx / 2f,
                                                centroidY = boxSizePx / 2f,
                                                boxSizePx = boxSizePx,
                                                sourceWidth = sourceWidth,
                                                sourceHeight = sourceHeight,
                                                fitMode = fitMode,
                                            )
                                        userScale = updated.userScale
                                        offsetX = updated.offsetX
                                        offsetY = updated.offsetY
                                    },
                                    onResetFrame = ::resetFrame,
                                )
                            }
                            EditorTool.TEXT -> {
                                TextLayersBar(
                                    layers = layers,
                                    selectedLayerId = selectedLayerId,
                                    defaultText = defaultText,
                                    defaultFont = defaultFont,
                                    onSelect = { id ->
                                        selectedLayerId = id
                                        activeToolName = EditorTool.TEXT.name
                                    },
                                    onAdd = { layer ->
                                        if (layers.size < TextLayer.MAX_LAYERS) {
                                            layers = layers + layer
                                        }
                                    },
                                )
                                if (selectedLayer != null) {
                                    TextLayerEditor(
                                        layer = selectedLayer,
                                        onUpdate = ::updateLayer,
                                        onDelete = {
                                            layers = layers.filterNot { it.id == selectedLayer.id }
                                            selectedLayerId = null
                                        },
                                    )
                                } else if (layers.isEmpty()) {
                                    TextEmptyHint()
                                } else {
                                    Text(
                                        text = stringResource(R.string.editor_text_select_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                            EditorTool.TRIM -> {
                                if (clipDurationMs > 0L) {
                                    TrimToolPanel(
                                        durationMs = clipDurationMs,
                                        startMs = trimStartMs,
                                        endMs = trimEndMs,
                                        onRangeChange = { newStart, newEnd ->
                                            val range =
                                                TrimLimits.constrain(
                                                    oldStartMs = trimStartMs,
                                                    oldEndMs = trimEndMs,
                                                    newStartMs = newStart,
                                                    newEndMs = newEnd,
                                                    durationMs = clipDurationMs,
                                                )
                                            trimStartMs = range.first
                                            trimEndMs = range.last
                                            playing = false
                                        },
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                            EditorTool.EMOJI -> {
                                EmojiToolPanel(
                                    selected = state.emoji,
                                    onSelect = viewModel::selectEmoji,
                                )
                            }
                        }
                    }
                }
            }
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
            onCancel = if (animated) viewModel::cancelAnimatedSave else null,
        )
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
                .padding(vertical = 4.dp)
                .clickable(onClick = onClick),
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

@Suppress("unused") // Kept for the dedicated sound-sticker flow.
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

private class GestureSession {
    var target: CanvasGestureTarget = CanvasGestureTarget.Media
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

@Suppress("TooGenericExceptionCaught")
private fun probeDurationMs(
    context: Context,
    uri: Uri,
    mediaType: String,
): Long {
    if (mediaType == EditorViewModel.MEDIA_TYPE_GIF) {
        return runCatching { GifFrameExtractor(context, uri).use { it.durationMs() } }.getOrDefault(0L)
    }
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (error: Exception) {
        android.util.Log.w("EditorScreen", "duration probe failed", error)
        0L
    } finally {
        runCatching { retriever.release() }
    }
}

private fun extractPreviewFrame(
    context: Context,
    uri: Uri,
    mediaType: String,
    positionMs: Long,
    maxSize: Int,
): Bitmap? =
    runCatching {
        when (mediaType) {
            EditorViewModel.MEDIA_TYPE_VIDEO ->
                VideoFrameExtractor(context, uri).use { it.previewFrameAt(positionMs, maxSize) }
            EditorViewModel.MEDIA_TYPE_GIF ->
                GifFrameExtractor(context, uri).use { it.frameAt(positionMs) }
            else -> decodeBitmap(context, uri)
        }
    }.getOrNull()
