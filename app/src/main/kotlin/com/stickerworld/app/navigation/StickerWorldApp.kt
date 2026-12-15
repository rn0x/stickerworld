package com.stickerworld.app.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.stickerworld.app.BuildConfig
import com.stickerworld.app.R
import com.stickerworld.app.ui.about.AboutScreen
import com.stickerworld.app.ui.about.LicensesScreen
import com.stickerworld.app.ui.openPlayStore
import com.stickerworld.core.ads.AdUnits
import com.stickerworld.core.ads.ui.BannerAdSlot
import com.stickerworld.core.designsystem.component.ExitConfirmationDialog
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart
import com.stickerworld.feature.audio.SoundStudioScreen
import com.stickerworld.feature.editor.CreateSourceScreen
import com.stickerworld.feature.editor.EditorScreen
import com.stickerworld.feature.home.CreatePackScreen
import com.stickerworld.feature.home.HomeScreen
import com.stickerworld.feature.library.LibraryScreen
import com.stickerworld.feature.packdetail.PackDetailScreen
import com.stickerworld.feature.settings.SettingsScreen

private val topLevelRoutes = listOf<Any>(HomeRoute, LibraryRoute, SettingsRoute)

@Composable
fun StickerWorldApp(
    appVersion: String,
    adUnits: AdUnits,
    showAds: Boolean,
    modifier: Modifier = Modifier,
    exitGuardEnabled: Boolean = true,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = topLevelRoutes.any { route -> currentDestination.isOnRoute(route) }
    // The banner belongs to the browsing tabs only; settings and detail screens stay clean.
    val showBanner =
        showAds &&
            (currentDestination.isOnRoute(HomeRoute) || currentDestination.isOnRoute(LibraryRoute))
    val context = LocalContext.current
    val activity = LocalActivity.current
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    // Only the very first entry leaves the app; anything deeper pops normally.
    val atRoot = backStackEntry != null && navController.previousBackStackEntry == null

    BackHandler(enabled = exitGuardEnabled && atRoot && !showExitDialog) {
        showExitDialog = true
    }

    if (showExitDialog) {
        ExitConfirmationDialog(
            onExit = {
                showExitDialog = false
                activity?.finish()
            },
            onRate = {
                showExitDialog = false
                openPlayStore(context, BuildConfig.STORE_APP_ID)
            },
            onDismiss = { showExitDialog = false },
        )
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.weight(1f),
        ) {
            topLevelGraph(navController, appVersion)
            detailGraph(navController, appVersion)
        }

        if (showBanner) {
            BannerAdSlot(units = adUnits)
        }

        if (showBottomBar) {
            FloatingBottomBar(
                currentDestination = currentDestination,
                onNavigate = { route -> navController.navigateToTopLevel(route) },
            )
        }
    }
}

@Composable
private fun FloatingBottomBar(
    currentDestination: NavDestination?,
    onNavigate: (Any) -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        // Elevation layers could keep a stale display list after returning
        // from a detail screen on some OEM ROMs, leaving the bar flat.
        border =
            BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomBarItem(
                label = stringResource(R.string.nav_library),
                icon = Icons.Outlined.CollectionsBookmark,
                selected = currentDestination.isOnRoute(LibraryRoute),
                onClick = { onNavigate(LibraryRoute) },
                modifier = Modifier.weight(1f),
            )
            CenterCreateItem(
                selected = currentDestination.isOnRoute(HomeRoute),
                onClick = { onNavigate(HomeRoute) },
                modifier = Modifier.weight(1.1f),
            )
            BottomBarItem(
                label = stringResource(R.string.nav_settings),
                icon = Icons.Outlined.Settings,
                selected = currentDestination.isOnRoute(SettingsRoute),
                onClick = { onNavigate(SettingsRoute) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 38.dp, height = 28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            Color.Transparent
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = tint,
        )
    }
}

@Composable
private fun CenterCreateItem(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(GradientStart, GradientEnd)))
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.nav_create),
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 7.dp)
                        .size(width = 14.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun NavGraphBuilder.topLevelGraph(
    navController: NavHostController,
    appVersion: String,
) {
    composable<HomeRoute> {
        HomeScreen(
            onCreatePack = { animated -> navController.navigate(CreatePackRoute(animated)) },
            onLibraryClick = { navController.navigateToTopLevel(LibraryRoute) },
            onPackClick = { packId -> navController.navigate(PackDetailRoute(packId)) },
        )
    }
    composable<LibraryRoute> {
        LibraryScreen(
            onPackClick = { packId -> navController.navigate(PackDetailRoute(packId)) },
            onCreateClick = { navController.navigateToTopLevel(HomeRoute) },
        )
    }
    composable<SettingsRoute> {
        SettingsScreen(
            appVersion = appVersion,
            onAboutClick = { navController.navigate(AboutRoute) },
            onLicensesClick = { navController.navigate(LicensesRoute) },
        )
    }
}

private fun NavGraphBuilder.detailGraph(
    navController: NavHostController,
    appVersion: String,
) {
    composable<CreatePackRoute> {
        CreatePackScreen(
            onBack = { navController.popBackStack() },
            onCreated = { packId ->
                navController.navigate(PackDetailRoute(packId)) {
                    popUpTo(HomeRoute)
                }
            },
        )
    }
    composable<CreateSourceRoute> { entry ->
        val targetPackId = entry.arguments?.getString("targetPackId")
        val targetAnimated = entry.arguments?.getBoolean("targetAnimated") ?: false
        CreateSourceScreen(
            animated = targetAnimated,
            onMediaPicked = { uri, mediaType ->
                navController.navigate(EditorRoute(uri.toString(), mediaType, targetPackId)) {
                    popUpTo(CreateSourceRoute()) { inclusive = true }
                }
            },
            onOpenSound = {
                navController.navigate(SoundStudioRoute(packId = targetPackId)) {
                    popUpTo(CreateSourceRoute()) { inclusive = true }
                }
            },
            onOpenVoice = {
                navController.navigate(SoundStudioRoute(packId = targetPackId, record = true)) {
                    popUpTo(CreateSourceRoute()) { inclusive = true }
                }
            },
            onBack = { navController.popBackStack() },
        )
    }
    composable<EditorRoute> {
        EditorScreen(
            onBack = { navController.popBackStack() },
            onSaved = {
                // Editor is opened from the pack, so popping returns to it.
                navController.popBackStack()
            },
        )
    }
    composable<SoundStudioRoute> {
        SoundStudioScreen(
            onSaved = { navController.popBackStack() },
            onBack = { navController.popBackStack() },
        )
    }
    composable<PackDetailRoute> {
        PackDetailScreen(
            onBack = { navController.popBackStack() },
            onAddStickers = { packId, animated, _ ->
                navController.navigate(
                    CreateSourceRoute(
                        targetPackId = packId,
                        targetAnimated = animated,
                    ),
                )
            },
        )
    }
    composable<AboutRoute> {
        AboutScreen(
            appVersion = appVersion,
            onBack = { navController.popBackStack() },
            onLicensesClick = { navController.navigate(LicensesRoute) },
        )
    }
    composable<LicensesRoute> {
        LicensesScreen(onBack = { navController.popBackStack() })
    }
}

private fun NavDestination?.isOnRoute(route: Any): Boolean =
    this
        ?.hierarchy
        ?.any { destination -> destination.hasRoute(route::class) }
        ?: false

private fun NavHostController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
