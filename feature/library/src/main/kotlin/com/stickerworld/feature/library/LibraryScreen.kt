package com.stickerworld.feature.library

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.stickerworld.core.designsystem.component.BrandMark
import com.stickerworld.core.designsystem.component.EmptyState
import com.stickerworld.domain.DownloadError
import com.stickerworld.domain.InstalledRemotePack
import com.stickerworld.domain.PackCategory
import com.stickerworld.domain.PackOrigin
import com.stickerworld.domain.PackSummary
import com.stickerworld.domain.RemoteDownloadState
import com.stickerworld.domain.RemoteLibraryState
import com.stickerworld.domain.RemotePack
import com.stickerworld.domain.STICKPACK_MIME
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat

private enum class LibraryTab {
    MINE,
    PUBLIC,
}

private data class CategoryStyle(
    val category: PackCategory,
    val label: Int,
    val icon: ImageVector,
    val color: Color,
)

private val categoryStyles =
    listOf(
        CategoryStyle(
            PackCategory.FUNNY,
            R.string.library_category_funny,
            Icons.Outlined.EmojiEmotions,
            Color(0xFFFFB020),
        ),
        CategoryStyle(
            PackCategory.TEXT,
            R.string.library_category_text,
            Icons.Outlined.TextFields,
            Color(0xFF3B82F6),
        ),
        CategoryStyle(
            PackCategory.ISLAMIC,
            R.string.library_category_islamic,
            Icons.Outlined.Mosque,
            Color(0xFF10B981),
        ),
        CategoryStyle(
            PackCategory.LOVE,
            R.string.library_category_love,
            Icons.Outlined.Favorite,
            Color(0xFFEC4899),
        ),
        CategoryStyle(
            PackCategory.OTHER,
            R.string.library_category_other,
            Icons.Outlined.Category,
            Color(0xFFA78BFA),
        ),
    )

@Suppress("LongMethod", "CyclomaticComplexMethod") // Library sections, dialogs and import/export events.
@Composable
fun LibraryScreen(
    onPackClick: (String) -> Unit,
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val packs by viewModel.packs.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val remoteState by viewModel.remoteState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val installs by viewModel.installs.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.MINE) }
    var selectedCategory by rememberSaveable { mutableStateOf<PackCategory?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val mineScroll = rememberScrollState()
    val publicScroll = rememberScrollState()
    var showExportPicker by rememberSaveable { mutableStateOf(false) }
    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val importFailed = stringResource(R.string.library_import_failed)
    val exportEmpty = stringResource(R.string.library_export_empty)
    val exportFailed = stringResource(R.string.library_export_failed)
    val exportSaved = stringResource(R.string.library_export_saved)
    val exportSaveFailed = stringResource(R.string.library_export_save_failed)

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importPacks(uris.map { it.toString() })
            }
        }

    val saveLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            val file = pendingExportPath?.let(::File)
            pendingExportPath = null
            if (uri != null && file != null) {
                scope.launch {
                    val saved =
                        withContext(Dispatchers.IO) {
                            copyToUri(context, file, uri)
                        }
                    snackbarHostState.showSnackbar(if (saved) exportSaved else exportSaveFailed)
                    if (saved) viewModel.onExportSaved()
                }
            }
        }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryEvent.Imported -> onPackClick(event.packId)
                LibraryEvent.ImportFailed ->
                    scope.launch { snackbarHostState.showSnackbar(importFailed) }
                is LibraryEvent.ImportedMany -> {
                    val message =
                        if (event.imported == 0) {
                            importFailed
                        } else {
                            context.getString(R.string.library_imported_many, event.imported) +
                                if (event.failed > 0) " · $importFailed" else ""
                        }
                    scope.launch { snackbarHostState.showSnackbar(message) }
                }
                is LibraryEvent.ExportReady -> {
                    pendingExportPath = event.file.absolutePath
                    saveLauncher.launch(event.file.name)
                }
                LibraryEvent.ExportEmpty ->
                    scope.launch { snackbarHostState.showSnackbar(exportEmpty) }
                LibraryEvent.ExportFailed ->
                    scope.launch { snackbarHostState.showSnackbar(exportFailed) }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshCatalog()
    }

    val remotePacks =
        when (val state = remoteState) {
            is RemoteLibraryState.Online -> state.packs
            is RemoteLibraryState.Offline -> state.packs
            RemoteLibraryState.Checking -> emptyList()
        }
    val offline = remoteState is RemoteLibraryState.Offline
    val showPublicTab = remotePacks.isNotEmpty() || remoteState is RemoteLibraryState.Online
    val localPackIds = remember(packs) { packs.mapTo(mutableSetOf()) { it.id } }
    val installedByRemote =
        remember(installs, localPackIds) {
            installs.filterValues { install -> install.packId in localPackIds }
        }
    val mine = packs.filter { it.origin != PackOrigin.BUNDLED }
    val exportable = packs.filter { it.stickerCount > 0 && !it.origin.isReadOnly }
    val filteredMine =
        mine.filter { pack ->
            query.isBlank() || pack.name.contains(query, ignoreCase = true)
        }
    val filteredRemote =
        remotePacks.filter { pack ->
            (selectedCategory == null || pack.category == selectedCategory) &&
                (query.isBlank() || pack.name.contains(query, ignoreCase = true))
        }

    LaunchedEffect(showPublicTab) {
        if (!showPublicTab) selectedTab = LibraryTab.MINE
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.library_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (importing || exporting) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp))
            } else {
                HeaderAction(
                    icon = Icons.Outlined.FileOpen,
                    label = stringResource(R.string.library_import_packs),
                    enabled = true,
                    onClick = {
                        importLauncher.launch(
                            arrayOf(STICKPACK_MIME, "application/zip", "application/octet-stream", "*/*"),
                        )
                    },
                )
                Spacer(Modifier.width(10.dp))
                HeaderAction(
                    icon = Icons.Outlined.SaveAlt,
                    label = stringResource(R.string.library_export_packs),
                    enabled = exportable.isNotEmpty(),
                    onClick = { showExportPicker = true },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (showPublicTab) {
            LibraryTabs(
                selected = selectedTab,
                mineCount = mine.size,
                publicCount = remotePacks.size,
                onSelect = { selectedTab = it },
            )
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text(stringResource(R.string.library_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon =
                if (query.isEmpty()) {
                    null
                } else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.library_search_clear),
                            )
                        }
                    }
                },
        )
        Spacer(Modifier.height(12.dp))

        when (if (showPublicTab) selectedTab else LibraryTab.MINE) {
            LibraryTab.MINE -> {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(mineScroll)
                            .padding(bottom = 24.dp),
                ) {
                    when {
                        filteredMine.isNotEmpty() -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                filteredMine.forEachIndexed { index, pack ->
                                    key(pack.id) {
                                        MyPackRow(
                                            pack = pack,
                                            index = index,
                                            onClick = { onPackClick(pack.id) },
                                            onExport = { viewModel.exportPack(pack.id) },
                                        )
                                    }
                                }
                            }
                        }
                        query.isNotBlank() -> {
                            EmptyState(
                                title = stringResource(R.string.library_empty_search_title),
                                message = stringResource(R.string.library_empty_search_message),
                            )
                        }
                        else -> EmptyMyPacks(onCreateClick = onCreateClick)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            LibraryTab.PUBLIC -> {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(publicScroll)
                            .padding(bottom = 24.dp),
                ) {
                    if (offline) {
                        OfflineCatalogBanner()
                        Spacer(Modifier.height(10.dp))
                    }
                    CategoryChips(
                        selected = selectedCategory,
                        onSelect = { selectedCategory = it },
                    )
                    Spacer(Modifier.height(12.dp))
                    when {
                        filteredRemote.isNotEmpty() -> {
                            RemotePackGrid(
                                packs = filteredRemote,
                                installedByRemote = installedByRemote,
                                downloads = downloads,
                                offline = offline,
                                onOpenPack = onPackClick,
                                onDownload = { viewModel.downloadRemotePack(it) },
                                onPause = { viewModel.pauseRemoteDownload(it) },
                                onCancel = { viewModel.cancelRemoteDownload(it) },
                            )
                        }
                        query.isNotBlank() -> {
                            EmptyState(
                                title = stringResource(R.string.library_empty_search_title),
                                message = stringResource(R.string.library_empty_search_message),
                            )
                        }
                        else -> {
                            EmptyState(
                                title = stringResource(R.string.library_empty_bundled_title),
                                message = stringResource(R.string.library_empty_bundled_message),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState)
    }

    if (showExportPicker) {
        ExportPackDialog(
            packs = exportable,
            onDismiss = { showExportPicker = false },
            onSelect = { pack ->
                showExportPicker = false
                viewModel.exportPack(pack.id)
            },
        )
    }
}

@Composable
private fun HeaderAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = if (enabled) 1f else 0.45f,
                        ),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint =
                    if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            maxLines = 1,
            color =
                if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
        )
    }
}

@Composable
private fun CategoryChips(
    selected: PackCategory?,
    onSelect: (PackCategory?) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CategoryChip(
            label = stringResource(R.string.library_category_all),
            icon = Icons.Outlined.AutoAwesome,
            color = MaterialTheme.colorScheme.primary,
            selected = selected == null,
            onClick = { onSelect(null) },
        )
        categoryStyles.forEach { style ->
            CategoryChip(
                label = stringResource(style.label),
                icon = style.icon,
                color = style.color,
                selected = selected == style.category,
                onClick = { onSelect(style.category) },
            )
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    icon: ImageVector,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (selected) {
                        Brush.linearGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0.14f)))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        )
                    },
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryTabs(
    selected: LibraryTab,
    mineCount: Int,
    publicCount: Int,
    onSelect: (LibraryTab) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                .padding(4.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LibraryTabItem(
            label = stringResource(R.string.library_my_packs),
            count = mineCount,
            icon = Icons.Outlined.Layers,
            selected = selected == LibraryTab.MINE,
            onClick = { onSelect(LibraryTab.MINE) },
            modifier = Modifier.weight(1f),
        )
        LibraryTabItem(
            label = stringResource(R.string.library_public_packs),
            count = publicCount,
            icon = Icons.Outlined.AutoAwesome,
            selected = selected == LibraryTab.PUBLIC,
            onClick = { onSelect(LibraryTab.PUBLIC) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LibraryTabItem(
    label: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.surface
            } else {
                Color.Transparent
            },
        animationSpec = tween(durationMillis = 180),
        label = "libraryTabBackground",
    )
    val contentColor by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        animationSpec = tween(durationMillis = 180),
        label = "libraryTabContent",
    )
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    onClick = onClick,
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = remember(count) { NumberFormat.getIntegerInstance().format(count) },
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.8f),
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                        },
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyMyPacks(onCreateClick: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(24.dp),
                )
                .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                            ),
                        ),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.library_empty_mine_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.library_empty_mine_message),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onCreateClick) {
            Text(stringResource(R.string.library_create_pack))
        }
    }
}

@Suppress("LongMethod") // Thumbnail, badges, export action and chevron share one row.
@Composable
private fun MyPackRow(
    pack: PackSummary,
    index: Int,
    onClick: () -> Unit,
    onExport: () -> Unit,
) {
    val tint =
        if (pack.animated) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.976f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "packRowScale",
    )
    val borderColor by animateColorAsState(
        targetValue = tint.copy(alpha = if (pressed) 0.45f else 0.18f),
        animationSpec = tween(durationMillis = 180),
        label = "packRowBorder",
    )
    var entered by remember(pack.id) { mutableStateOf(false) }
    LaunchedEffect(pack.id) {
        delay(45L * index.coerceAtMost(8))
        entered = true
    }
    val appear by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = LinearOutSlowInEasing),
        label = "packRowAppear",
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        interactionSource = interaction,
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = appear
                    scaleX = scale
                    scaleY = scale
                    translationY = (1f - appear) * 18.dp.toPx()
                },
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PackThumbnail(pack = pack, tint = tint)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pack.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeBadge(animated = pack.animated)
                    Spacer(Modifier.width(6.dp))
                    PackCountPill(count = pack.stickerCount)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (!pack.origin.isReadOnly) {
                ExportAction(
                    packName = pack.name,
                    tint = tint,
                    enabled = pack.stickerCount > 0,
                    onExport = onExport,
                )
            }
            Spacer(Modifier.width(2.dp))
            RowChevron(tint = tint, active = pressed)
        }
    }
}

@Composable
private fun PackThumbnail(
    pack: PackSummary,
    tint: Color,
) {
    Box(
        modifier =
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(17.dp)),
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
            BrandMark(
                modifier =
                    Modifier
                        .size(34.dp)
                        .align(Alignment.Center),
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.22f),
                        ),
                    ),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(tint)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
        )
    }
}

@Composable
private fun PackCountPill(count: Int) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Layers,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.size(10.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = stringResource(R.string.library_pack_count, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ExportAction(
    packName: String,
    tint: Color,
    enabled: Boolean,
    onExport: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "packExportScale",
    )
    val background by animateColorAsState(
        targetValue =
            when {
                !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                pressed -> tint.copy(alpha = 0.26f)
                else -> tint.copy(alpha = 0.12f)
            },
        animationSpec = tween(durationMillis = 160),
        label = "packExportBackground",
    )
    Box(
        modifier =
            Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(13.dp))
                .background(background)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onExport,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.FileDownload,
            contentDescription = stringResource(R.string.library_export_row, packName),
            tint =
                if (enabled) {
                    tint
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun RowChevron(
    tint: Color,
    active: Boolean,
) {
    val background by animateColorAsState(
        targetValue = if (active) tint.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "packChevronBackground",
    )
    val iconTint by animateColorAsState(
        targetValue =
            if (active) {
                tint
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            },
        animationSpec = tween(durationMillis = 180),
        label = "packChevronTint",
    )
    Box(
        modifier =
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Suppress("LongParameterList")
@Composable
private fun RemotePackGrid(
    packs: List<RemotePack>,
    installedByRemote: Map<String, InstalledRemotePack>,
    downloads: Map<String, RemoteDownloadState>,
    offline: Boolean,
    onOpenPack: (String) -> Unit,
    onDownload: (RemotePack) -> Unit,
    onPause: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        packs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { pack ->
                    val install = installedByRemote[pack.id]
                    RemotePackCard(
                        pack = pack,
                        install = install,
                        download = downloads[pack.id],
                        offline = offline,
                        onOpen = {
                            install?.let { onOpenPack(it.packId) }
                        },
                        onDownload = { onDownload(pack) },
                        onPause = { onPause(pack.id) },
                        onCancel = { onCancel(pack.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun OfflineCatalogBanner() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = stringResource(R.string.library_offline_cached),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Suppress("LongMethod", "LongParameterList") // Image, gradient, badges, labels and download action share one card.
@Composable
private fun RemotePackCard(
    pack: RemotePack,
    install: InstalledRemotePack?,
    download: RemoteDownloadState?,
    offline: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent =
        categoryStyles.firstOrNull { it.category == pack.category }?.color
            ?: MaterialTheme.colorScheme.primary
    val busy = download is RemoteDownloadState.Downloading || download is RemoteDownloadState.Verifying
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "remoteCardScale",
    )
    val borderAccent by animateColorAsState(
        targetValue = accent.copy(alpha = if (pressed) 0.55f else 0.24f),
        animationSpec = tween(durationMillis = 200),
        label = "remoteCardBorder",
    )
    val cardClickable = install != null || (!offline && !busy && download == null)

    Surface(
        onClick = if (install != null) onOpen else onDownload,
        enabled = cardClickable,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderAccent),
        interactionSource = interaction,
        modifier =
            modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Column(modifier = Modifier.animateContentSize(animationSpec = tween(durationMillis = 220))) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                BrandMark(
                    modifier =
                        Modifier
                            .size(56.dp)
                            .align(Alignment.Center),
                )
                AsyncImage(
                    model = pack.coverUrl,
                    contentDescription = pack.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.62f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.38f),
                                ),
                            ),
                )
                Row(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TypeBadge(animated = pack.animated, onImage = true)
                    if (pack.hasSound) {
                        SoundBadge()
                    }
                }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(
                    text = pack.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text =
                        stringResource(R.string.library_pack_count, pack.stickerCount) +
                            " • " +
                            Formatter.formatShortFileSize(context, pack.bytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(7.dp))
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    RemotePackAction(
                        pack = pack,
                        install = install,
                        download = download,
                        offline = offline,
                        onOpen = onOpen,
                        onDownload = onDownload,
                        onPause = onPause,
                        onCancel = onCancel,
                    )
                }
            }
        }
    }
}

@Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")
@Composable
private fun RemotePackAction(
    pack: RemotePack,
    install: InstalledRemotePack?,
    download: RemoteDownloadState?,
    offline: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
) {
    val upToDate = install != null && install.version >= pack.version
    when {
        download is RemoteDownloadState.Downloading -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${(download.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.library_remaining,
                                formatRemaining(pack.bytes - download.bytesDone),
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(5.dp))
                GradientProgressBar(progress = download.progress)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundActionButton(
                        icon = Icons.Outlined.Pause,
                        contentDescription = stringResource(R.string.library_pause),
                        onClick = onPause,
                    )
                    Spacer(Modifier.width(10.dp))
                    RoundActionButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.library_cancel),
                        onClick = onCancel,
                    )
                }
            }
        }
        download is RemoteDownloadState.Paused -> {
            val progress =
                if (download.totalBytes > 0) download.bytesDone.toFloat() / download.totalBytes.toFloat() else 0f
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.library_remaining,
                                formatRemaining(download.totalBytes - download.bytesDone),
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(5.dp))
                GradientProgressBar(progress = progress)
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(11.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = stringResource(R.string.library_resume),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    RoundActionButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.library_cancel),
                        onClick = onCancel,
                    )
                }
            }
        }
        download is RemoteDownloadState.Verifying -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.library_verifying),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        download is RemoteDownloadState.Failed -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = downloadErrorText(download.error),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f).height(36.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(11.dp),
                    ) {
                        Icon(
                            imageVector =
                                if (download.bytesDone > 0) Icons.Outlined.PlayArrow else Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text =
                                stringResource(
                                    if (download.bytesDone > 0) {
                                        R.string.library_resume
                                    } else {
                                        R.string.library_retry
                                    },
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    RoundActionButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.library_cancel),
                        onClick = onCancel,
                    )
                }
            }
        }
        upToDate -> {
            Surface(
                onClick = onOpen,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.library_installed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        offline -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.library_offline_action),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        else -> {
            Button(
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = if (install != null) Icons.Outlined.Refresh else Icons.Outlined.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text =
                        stringResource(
                            if (install != null) R.string.library_update else R.string.library_download,
                        ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RoundActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun GradientProgressBar(progress: Float) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "downloadProgress",
    )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF6C4DF6), Color(0xFF00D4C8)),
                        ),
                    ),
        )
    }
}

@Composable
private fun downloadErrorText(error: DownloadError): String =
    stringResource(
        when (error) {
            DownloadError.NETWORK -> R.string.library_error_network
            DownloadError.SERVER -> R.string.library_error_server
            DownloadError.CHECKSUM -> R.string.library_error_checksum
            DownloadError.ARCHIVE -> R.string.library_error_archive
            DownloadError.STORAGE -> R.string.library_error_storage
            DownloadError.UNKNOWN -> R.string.library_error_unknown
        },
    )

private fun formatRemaining(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", safe / (1024f * 1024f))
        safe >= 1024L -> String.format(java.util.Locale.US, "%.0f KB", safe / 1024f)
        else -> "$safe B"
    }
}

@Composable
private fun SoundBadge() {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.GraphicEq,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(10.dp),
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
                .clip(RoundedCornerShape(7.dp))
                .background(
                    if (onImage) {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                    } else {
                        tint.copy(alpha = 0.12f)
                    },
                )
                .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (animated) Icons.Outlined.Animation else Icons.Outlined.Image,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(10.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text =
                stringResource(
                    if (animated) R.string.library_badge_animated else R.string.library_badge_static,
                ),
            fontSize = 9.sp,
            color = tint,
        )
    }
}

@Suppress("LongMethod") // Title, explanation, empty state and pack list share one dialog.
@Composable
private fun ExportPackDialog(
    packs: List<PackSummary>,
    onDismiss: () -> Unit,
    onSelect: (PackSummary) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp)) {
                Text(
                    text = stringResource(R.string.library_export_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.library_export_dialog_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(10.dp))
                if (packs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.library_export_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .heightIn(max = 430.dp)
                                .padding(horizontal = 10.dp),
                    ) {
                        items(packs, key = { it.id }) { pack ->
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onSelect(pack) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val trayPath = pack.trayPath
                                if (trayPath != null) {
                                    AsyncImage(
                                        model = File(trayPath),
                                        contentDescription = null,
                                        modifier =
                                            Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    BrandMark(modifier = Modifier.size(42.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pack.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                if (pack.animated) {
                                                    R.string.library_badge_animated
                                                } else {
                                                    R.string.library_badge_static
                                                },
                                            ) + " · " + stringResource(R.string.library_pack_count, pack.stickerCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.SaveAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End).padding(end = 12.dp),
                ) {
                    Text(stringResource(R.string.library_dialog_cancel))
                }
            }
        }
    }
}

private fun copyToUri(
    context: Context,
    file: File,
    uri: Uri,
): Boolean =
    runCatching {
        val output = context.contentResolver.openOutputStream(uri) ?: return false
        output.use { stream ->
            file.inputStream().use { input ->
                input.copyTo(stream)
            }
        }
        true
    }.getOrDefault(false)
