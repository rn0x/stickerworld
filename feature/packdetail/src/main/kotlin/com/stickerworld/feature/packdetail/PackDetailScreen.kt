package com.stickerworld.feature.packdetail

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Whatsapp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import com.stickerworld.core.designsystem.component.BrandGradientButton
import com.stickerworld.core.designsystem.component.BrandMark
import com.stickerworld.core.designsystem.error.ErrorReportDialog
import com.stickerworld.core.designsystem.error.causeOrNull
import com.stickerworld.core.designsystem.error.collectErrorReport
import com.stickerworld.core.designsystem.error.describe
import com.stickerworld.core.media.audio.OpusFilePlayer
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import com.stickerworld.core.whatsapp.WhatsAppTarget
import com.stickerworld.core.whatsapp.WhitelistStatus
import com.stickerworld.domain.PackDetail
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackText
import com.stickerworld.domain.STICKPACK_MIME
import com.stickerworld.domain.StickerItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.stickerworld.core.designsystem.R as DesignR

@Suppress("LongMethod", "CyclomaticComplexMethod") // Screen-level effects, dialogs and layout share one state owner.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDetailScreen(
    onBack: () -> Unit,
    onAddStickers: (String, Boolean, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PackDetailViewModel = hiltViewModel(),
) {
    val pack by viewModel.pack.collectAsStateWithLifecycle()
    val whitelist by viewModel.whitelist.collectAsStateWithLifecycle()
    val soundSupported by viewModel.soundSupported.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appVersion =
        remember(context) {
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty()
        }
    val whatsAppLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            viewModel.refreshWhitelist()
            // WhatsApp reports a rejected pack through this extra instead of
            // failing visibly, so surface it rather than claiming success.
            if (result.data?.getStringExtra(EXTRA_VALIDATION_ERROR) != null) {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.pack_rejected))
                }
            } else {
                viewModel.onAddedToWhatsApp()
            }
        }

    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    var reportTitle by remember { mutableStateOf<String?>(null) }
    var reportLog by remember { mutableStateOf("") }
    var whatsAppChoices by remember { mutableStateOf<List<WhatsAppTarget>?>(null) }
    val exportSaved = stringResource(R.string.pack_export_saved)
    val exportSaveFailed = stringResource(R.string.pack_export_save_failed)
    val shareLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) {
            viewModel.onShareDone()
        }
    val saveLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument(STICKPACK_MIME),
        ) { uri ->
            val file = pendingExportPath?.let(::File)
            pendingExportPath = null
            if (uri != null && file != null) {
                scope.launch {
                    val saved =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri)?.use { output ->
                                    file.inputStream().use { input -> input.copyTo(output) }
                                } != null
                            }.getOrDefault(false)
                        }
                    snackbarHostState.showSnackbar(if (saved) exportSaved else exportSaveFailed)
                    if (saved) viewModel.onExportSaved()
                }
            }
        }

    val messages =
        PackMessages(
            needsMore = stringResource(R.string.pack_needs_more),
            whatsAppMissing = stringResource(R.string.pack_whatsapp_missing),
            sent = stringResource(R.string.pack_sent),
            failed = stringResource(R.string.pack_failed),
            exportFailed = stringResource(R.string.pack_export_failed),
            renamed = stringResource(R.string.pack_renamed),
            renameFailed = stringResource(R.string.pack_rename_failed),
            deleteFailed = stringResource(R.string.pack_delete_failed),
            stickerDeleted = stringResource(R.string.pack_sticker_deleted),
            stickerDeleteFailed = stringResource(R.string.pack_delete_sticker_failed),
        )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message =
                when (event) {
                    is PackEvent.NeedsMoreStickers -> messages.needsMore.format(event.missing)
                    PackEvent.WhatsAppMissing -> messages.whatsAppMissing
                    PackEvent.SentToWhatsApp -> messages.sent
                    is PackEvent.ChooseWhatsAppApp -> {
                        whatsAppChoices = event.targets
                        null
                    }
                    is PackEvent.Failed -> messages.failed
                    is PackEvent.ExportFailed -> messages.exportFailed
                    is PackEvent.LaunchWhatsApp -> {
                        // The target can disappear between the choice and the tap.
                        val launched = runCatching { whatsAppLauncher.launch(event.intent) }.isSuccess
                        if (launched) messages.sent else messages.failed
                    }
                    is PackEvent.ShareFile -> {
                        runCatching { shareLauncher.launch(shareChooser(context, event.file)) }
                        null
                    }
                    is PackEvent.ExportReady -> {
                        pendingExportPath = event.file.absolutePath
                        saveLauncher.launch(event.file.name)
                        null
                    }
                    PackEvent.Renamed -> messages.renamed
                    is PackEvent.RenameFailed -> messages.renameFailed
                    is PackEvent.DeleteFailed -> messages.deleteFailed
                    PackEvent.StickerDeleted -> messages.stickerDeleted
                    is PackEvent.StickerDeleteFailed -> messages.stickerDeleteFailed
                    PackEvent.Deleted -> {
                        onBack()
                        null
                    }
                }
            val failure =
                when (event) {
                    is PackEvent.Failed -> event.error
                    is PackEvent.ExportFailed -> event.error
                    is PackEvent.RenameFailed -> event.error
                    is PackEvent.DeleteFailed -> event.error
                    is PackEvent.StickerDeleteFailed -> event.error
                    else -> null
                }
            if (message == null) return@collect
            if (failure == null) {
                scope.launch { snackbarHostState.showSnackbar(message) }
                return@collect
            }
            scope.launch {
                val action =
                    snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = context.getString(DesignR.string.error_report_action),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                if (action == SnackbarResult.ActionPerformed) {
                    reportLog =
                        collectErrorReport(
                            context = context,
                            screen = "pack_detail",
                            issue = event.code(),
                            detail = failure.describe(),
                            cause = failure.causeOrNull(),
                        )
                    reportTitle = message
                }
            }
        }
    }

    reportTitle?.let { title ->
        ErrorReportDialog(
            title = title,
            log = reportLog,
            onDismiss = { reportTitle = null },
        )
    }

    whatsAppChoices?.let { targets ->
        WhatsAppTargetDialog(
            targets = targets,
            onSelect = { target ->
                whatsAppChoices = null
                viewModel.addToWhatsApp(target)
            },
            onDismiss = { whatsAppChoices = null },
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshWhitelist()
        viewModel.onPackResumed()
    }

    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = pack?.name ?: stringResource(R.string.pack_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.pack_back),
                        )
                    }
                },
                actions = {
                    val origin = pack?.origin
                    if (origin != null && origin != PackOrigin.BUNDLED) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(R.string.pack_menu),
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                if (!origin.isReadOnly) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pack_rename)) },
                                        onClick = {
                                            showMenu = false
                                            showRename = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pack_share)) },
                                        onClick = {
                                            showMenu = false
                                            viewModel.sharePack(appVersion)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.pack_delete)) },
                                    onClick = {
                                        showMenu = false
                                        showDelete = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val detail = pack
            if (detail != null) {
                PackBottomBar(
                    stickerCount = detail.stickers.size,
                    whitelisted = whitelist == WhitelistStatus.WHITELISTED,
                    onAddToWhatsApp = { viewModel.addToWhatsApp() },
                )
            }
        },
    ) { innerPadding ->
        val detail = pack
        if (detail == null) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            PackContent(
                pack = detail,
                soundSupported = soundSupported,
                onExport = { viewModel.exportPack(appVersion) },
                onShare = { viewModel.sharePack(appVersion) },
                onStickerClick = { previewSticker = it },
                onAddStickers = {
                    onAddStickers(detail.id, detail.animated, detail.stickers.isNotEmpty())
                },
                onUpdateWhatsApp = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                android.net.Uri.parse("market://details?id=com.whatsapp"),
                            ),
                        )
                    }.onFailure {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.whatsapp"),
                                ),
                            )
                        }
                    }
                },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            )
        }
    }

    previewSticker?.let { sticker ->
        StickerPreviewDialog(
            sticker = sticker,
            animated = pack?.animated == true,
            publisher = pack?.publisher.orEmpty(),
            canDelete = pack?.origin?.isReadOnly != true,
            onDelete = {
                viewModel.deleteSticker(sticker.id)
                previewSticker = null
            },
            onDismiss = { previewSticker = null },
        )
    }

    val detail = pack
    if (showRename && detail != null) {
        RenamePackDialog(
            initialName = detail.name,
            initialAuthor = detail.publisher,
            onDismiss = { showRename = false },
            onConfirm = { name, author ->
                viewModel.renamePack(name, author)
                showRename = false
            },
        )
    }

    if (showDelete && detail != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.pack_delete_title)) },
            text = { Text(stringResource(R.string.pack_delete_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePack()
                        showDelete = false
                    },
                ) {
                    Text(stringResource(R.string.pack_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(stringResource(R.string.pack_cancel))
                }
            },
        )
    }
}

@Composable
private fun RenamePackDialog(
    initialName: String,
    initialAuthor: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var author by remember { mutableStateOf(initialAuthor) }
    val valid = PackText.isValidName(name) && PackText.isValidAuthor(author)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pack_rename)) },
        text = {
            Column {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.pack_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text(stringResource(R.string.pack_author_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.pack_text_invalid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, author) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.pack_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pack_cancel))
            }
        },
    )
}

private data class PackMessages(
    val needsMore: String,
    val whatsAppMissing: String,
    val sent: String,
    val failed: String,
    val exportFailed: String,
    val renamed: String,
    val renameFailed: String,
    val deleteFailed: String,
    val stickerDeleted: String,
    val stickerDeleteFailed: String,
)

@Suppress("LongMethod", "LongParameterList") // Header, actions and grid share one pack payload.
@Composable
private fun PackContent(
    pack: PackDetail,
    soundSupported: Boolean,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onStickerClick: (StickerItem) -> Unit,
    onAddStickers: () -> Unit,
    onUpdateWhatsApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val soundCount = pack.stickers.count { it.soundFileName != null }
    val hasStickers = pack.stickers.isNotEmpty()
    val readOnly = pack.origin.isReadOnly

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
            PackHero(pack = pack, soundCount = soundCount)
        }
        item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
            if (readOnly) {
                BundledPackNote(modifier = Modifier.padding(top = 12.dp))
            } else {
                PackActionStrip(
                    actionsEnabled = hasStickers,
                    onAddStickers = onAddStickers,
                    onExport = onExport,
                    onShare = onShare,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        if (soundCount > 0 && !soundSupported) {
            item(key = "sound-support", span = { GridItemSpan(maxLineSpan) }) {
                SoundSupportBanner(
                    onUpdate = onUpdateWhatsApp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        item(key = "section", span = { GridItemSpan(maxLineSpan) }) {
            StickerSectionTitle(count = pack.stickers.size)
        }
        if (hasStickers) {
            items(pack.stickers, key = { it.id }) { sticker ->
                StickerCell(sticker = sticker, onClick = { onStickerClick(sticker) })
            }
            if (!readOnly && pack.stickers.size < WhatsAppStickerSpec.MAX_STICKERS) {
                item(key = "add-tile") {
                    AddStickerTile(onClick = onAddStickers)
                }
            }
        } else {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyPack(animated = pack.animated, onAddStickers = onAddStickers, readOnly = readOnly)
            }
        }
    }
}

@Composable
private fun PackHero(
    pack: PackDetail,
    soundCount: Int,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier =
            Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(26.dp),
                ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            PackIdentity(pack = pack)
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Spacer(Modifier.height(12.dp))
            PackStatsRow(
                animated = pack.animated,
                stickerCount = pack.stickers.size,
                soundCount = soundCount,
            )
        }
    }
}

@Composable
private fun PackIdentity(pack: PackDetail) {
    Row {
        Box(
            modifier =
                Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val trayPath = pack.trayPath
            if (trayPath != null) {
                AsyncImage(
                    model = File(trayPath),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                BrandMark(modifier = Modifier.size(46.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            TypeBadge(animated = pack.animated)
            Spacer(Modifier.height(6.dp))
            Text(
                text = pack.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.PersonOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = pack.publisher.ifBlank { stringResource(R.string.pack_no_author) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PackStatsRow(
    animated: Boolean,
    stickerCount: Int,
    soundCount: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PackStat(
            icon = Icons.Outlined.Layers,
            tint = MaterialTheme.colorScheme.primary,
            value = stringResource(R.string.pack_count_single, stickerCount),
            label = stringResource(R.string.pack_stat_count, WhatsAppStickerSpec.MAX_STICKERS),
            modifier = Modifier.weight(1f),
        )
        StatDivider()
        PackStat(
            icon = if (animated) Icons.Outlined.Animation else Icons.Outlined.Image,
            tint = MaterialTheme.colorScheme.secondary,
            value =
                stringResource(
                    if (animated) R.string.pack_badge_animated else R.string.pack_badge_static,
                ),
            label = stringResource(R.string.pack_stat_type),
            modifier = Modifier.weight(1f),
        )
        StatDivider()
        PackStat(
            icon = Icons.Outlined.GraphicEq,
            tint = MaterialTheme.colorScheme.tertiary,
            value =
                if (soundCount > 0) {
                    stringResource(R.string.pack_count_single, soundCount)
                } else {
                    stringResource(R.string.pack_stat_none)
                },
            label = stringResource(R.string.pack_stat_sound),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PackStat(
    icon: ImageVector,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier =
            Modifier
                .width(1.dp)
                .height(28.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    )
}

@Composable
private fun PackActionStrip(
    actionsEnabled: Boolean,
    onAddStickers: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PackActionTile(
                icon = Icons.Outlined.AddPhotoAlternate,
                label = stringResource(R.string.pack_add_stickers),
                tint = MaterialTheme.colorScheme.primary,
                onClick = onAddStickers,
                modifier = Modifier.weight(1f),
            )
            PackActionTile(
                icon = Icons.Outlined.SaveAlt,
                label = stringResource(R.string.pack_export),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                enabled = actionsEnabled,
                onClick = onExport,
                modifier = Modifier.weight(1f),
            )
            PackActionTile(
                icon = Icons.Outlined.Share,
                label = stringResource(R.string.pack_action_share),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                enabled = actionsEnabled,
                onClick = onShare,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Bundled packs ship inside the app, so the screen states why editing is gone. */
@Composable
private fun BundledPackNote(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(R.string.pack_bundled_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PackActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = if (enabled) 0.14f else 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else tint.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color =
                if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
        )
    }
}

@Composable
private fun StickerSectionTitle(count: Int) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.pack_section_stickers),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.pack_count_single, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyPack(
    animated: Boolean,
    onAddStickers: () -> Unit,
    readOnly: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                                ),
                            ),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AddPhotoAlternate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.pack_empty_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        if (animated) {
                            R.string.pack_empty_message_animated
                        } else {
                            R.string.pack_empty_message
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            if (!readOnly) {
                OutlinedButton(onClick = onAddStickers) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (animated) {
                                R.string.pack_empty_action_animated
                            } else {
                                R.string.pack_empty_action
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddStickerTile(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), shape)
                .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.pack_add_tile),
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun PackBottomBar(
    stickerCount: Int,
    whitelisted: Boolean,
    onAddToWhatsApp: () -> Unit,
) {
    val min = WhatsAppStickerSpec.MIN_STICKERS
    val enabled = stickerCount in min..WhatsAppStickerSpec.MAX_STICKERS
    val added = whitelisted && enabled
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
                Modifier
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
        ) {
            when {
                stickerCount < min ->
                    StatusHint(
                        text =
                            stringResource(
                                R.string.pack_needs_more_hint,
                                min - stickerCount,
                            ),
                        positive = false,
                    )
                added ->
                    StatusHint(
                        text = stringResource(R.string.pack_added_status),
                        positive = true,
                    )
            }
            BrandGradientButton(
                text = stringResource(R.string.pack_add_to_whatsapp),
                icon = Icons.Outlined.Whatsapp,
                onClick = onAddToWhatsApp,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StatusHint(
    text: String,
    positive: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector =
                if (positive) {
                    Icons.Outlined.CheckCircleOutline
                } else {
                    Icons.Outlined.Info
                },
            contentDescription = null,
            tint =
                if (positive) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeBadge(
    animated: Boolean,
    modifier: Modifier = Modifier,
    onImage: Boolean = false,
) {
    val tint =
        if (animated) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (onImage) {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    } else {
                        tint.copy(alpha = 0.14f)
                    },
                ).padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (animated) Icons.Outlined.Animation else Icons.Outlined.Image,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.size(4.dp))
        Text(
            text =
                stringResource(
                    if (animated) R.string.pack_badge_animated else R.string.pack_badge_static,
                ),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
        )
    }
}

@Composable
private fun DurationBadge(
    seconds: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.size(4.dp))
        Text(
            text = stringResource(R.string.pack_preview_duration, seconds),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SoundSupportBanner(
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.pack_sound_needs_update),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            TextButton(onClick = onUpdate, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.pack_update_whatsapp))
            }
        }
    }
}

/** Stable ids for support tickets, independent of the visible wording. */
private fun PackEvent.code(): String =
    when (this) {
        is PackEvent.Failed -> "add_failed"
        is PackEvent.ExportFailed -> "export_failed"
        is PackEvent.RenameFailed -> "rename_failed"
        is PackEvent.DeleteFailed -> "delete_failed"
        is PackEvent.StickerDeleteFailed -> "sticker_delete_failed"
        else -> "pack_event"
    }

private fun shareChooser(
    context: Context,
    file: File,
): Intent {
    val uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = STICKPACK_MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(intent, context.getString(R.string.pack_share_title))
}

@Suppress("LongMethod", "LongParameterList") // Player, media, info and actions share one dialog.
@Composable
private fun StickerPreviewDialog(
    sticker: StickerItem,
    animated: Boolean,
    publisher: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val player = remember { OpusFilePlayer() }
    val imageLoader =
        remember(context) {
            ImageLoader
                .Builder(context)
                .components {
                    // AnimatedImageDecoder relies on ImageDecoder, available from API 28.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(AnimatedImageDecoder.Factory())
                    }
                }.build()
        }
    val soundFile = remember(sticker.id) { sticker.soundPath?.let(::File) }
    var muted by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    // The animated WebP is decoded asynchronously; starting the sound before the
    // first frame is on screen was what made the preview look out of sync.
    var mediaReady by remember(sticker.id) { mutableStateOf(false) }
    var replayKey by remember(sticker.id) { mutableIntStateOf(0) }
    val pulse = rememberInfiniteTransition(label = "previewSoundPulse")
    val pulseAlpha by
        pulse.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 850), RepeatMode.Reverse),
            label = "previewSoundPulseAlpha",
        )

    LaunchedEffect(soundFile, mediaReady, replayKey, muted) {
        val file = soundFile
        if (file == null || !mediaReady || muted) return@LaunchedEffect
        isPlaying = true
        player.play(file) { isPlaying = false }
    }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    Dialog(onDismissRequest = {
        player.stop()
        onDismiss()
    }) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    ),
                                ),
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(24.dp),
                            ),
                ) {
                    key(replayKey) {
                        AsyncImage(
                            imageLoader = imageLoader,
                            model = File(sticker.filePath),
                            contentDescription = sticker.accessibilityText,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            onLoading = { mediaReady = false },
                            onSuccess = { mediaReady = true },
                            onError = { mediaReady = false },
                        )
                    }
                    TypeBadge(
                        animated = animated,
                        onImage = true,
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp),
                    )
                    if (sticker.durationMs > 0) {
                        DurationBadge(
                            seconds = sticker.durationMs / 1_000f,
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                        )
                    }
                    if (soundFile != null) {
                        Row(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                                    .clickable(role = Role.Button) {
                                        val restart = muted || !isPlaying
                                        if (restart) {
                                            // Replay picture and sound from the first frame together.
                                            muted = false
                                            mediaReady = false
                                            replayKey++
                                        } else {
                                            player.stop()
                                            isPlaying = false
                                            muted = true
                                        }
                                    }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector =
                                    if (muted || !isPlaying) {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    },
                                contentDescription = null,
                                tint =
                                    MaterialTheme.colorScheme.primary.copy(
                                        alpha = if (muted) 0.6f else pulseAlpha,
                                    ),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text =
                                    stringResource(
                                        if (muted || !isPlaying) {
                                            R.string.pack_preview_unmute
                                        } else {
                                            R.string.pack_preview_mute
                                        },
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Row(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.VolumeOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.pack_preview_silent),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pack_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = publisher.ifBlank { stringResource(R.string.pack_no_author) },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canDelete) {
                        OutlinedButton(
                            onClick = { showDelete = true },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.pack_preview_delete),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            player.stop()
                            onDismiss()
                        },
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(48.dp),
                        shape = RoundedCornerShape(15.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.pack_close))
                    }
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(stringResource(R.string.pack_delete_sticker_title)) },
            text = { Text(stringResource(R.string.pack_delete_sticker_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDelete = false
                        player.stop()
                        onDelete()
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pack_delete_sticker_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text(stringResource(R.string.pack_cancel))
                }
            },
        )
    }
}

@Composable
private fun StickerCell(
    sticker: StickerItem,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), shape)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        AsyncImage(
            model = File(sticker.filePath),
            contentDescription = sticker.accessibilityText,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(2.dp),
            contentScale = ContentScale.Fit,
        )
        if (sticker.soundFileName != null) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                        .padding(5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = stringResource(R.string.pack_has_sound),
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private const val EXTRA_VALIDATION_ERROR = "validation_error"

/**
 * Shown only when both WhatsApp and WhatsApp Business are installed: a pack can
 * be added to one at a time, so the pick is the user's, not ours.
 */
@Composable
private fun WhatsAppTargetDialog(
    targets: List<WhatsAppTarget>,
    onSelect: (WhatsAppTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pack_choose_app_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.pack_choose_app_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                targets.forEach { target ->
                    WhatsAppTargetRow(
                        target = target,
                        onClick = { onSelect(target) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pack_cancel))
            }
        },
    )
}

@Composable
private fun WhatsAppTargetRow(
    target: WhatsAppTarget,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val icon = remember(target) { appIcon(context, target.packageName) }
    val version = remember(target) { appVersionName(context, target.packageName) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            androidx.compose.foundation.Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Whatsapp,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
        ) {
            Text(
                text = stringResource(target.labelRes()),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (version != null) {
                Text(
                    text = stringResource(R.string.pack_app_version, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@StringRes
private fun WhatsAppTarget.labelRes(): Int =
    when (this) {
        WhatsAppTarget.WHATSAPP -> R.string.pack_app_whatsapp
        WhatsAppTarget.BUSINESS -> R.string.pack_app_whatsapp_business
    }

private fun appIcon(
    context: Context,
    packageName: String,
): ImageBitmap? =
    runCatching {
        context.packageManager
            .getApplicationIcon(packageName)
            .toBitmap(width = 96, height = 96)
            .asImageBitmap()
    }.getOrNull()

private fun appVersionName(
    context: Context,
    packageName: String,
): String? =
    runCatching {
        context.packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() }
