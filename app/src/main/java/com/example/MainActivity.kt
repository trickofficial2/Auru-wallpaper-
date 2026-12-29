package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.example.ui.components.AdMobBannerCard
import kotlin.math.hypot
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdMobManager
import com.example.data.model.AppTab
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.OrientationFilter
import com.example.data.model.WallpaperCategory
import com.example.ui.components.AuraSplashOverlay
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PreviewOverlay
import com.example.ui.screens.SavedScreen
import com.example.ui.theme.AuraWallsTheme
import com.example.ui.viewmodel.AuraWallsViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AuraWallsApp).container

        setContent {
            val viewModel: AuraWallsViewModel = viewModel(
                factory = AuraWallsViewModel.factory(container)
            )
            val darkPref by viewModel.darkThemePreference.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = darkPref ?: systemDark

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            AuraWallsTheme(darkTheme = isDark) {
                AuraWallsRoot(
                    viewModel = viewModel,
                    isDarkTheme = isDark,
                    onExitApp = { finish() }
                )
            }
        }
    }
}

@Composable
private fun AuraWallsRoot(
    viewModel: AuraWallsViewModel,
    isDarkTheme: Boolean,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedItems.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedIds.collectAsStateWithLifecycle()
    val downloadedItems by viewModel.downloadedItems.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by remember { mutableStateOf(true) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var pendingGalleryExport by remember { mutableStateOf<DownloadedWallpaper?>(null) }

    val pressBackMsg = stringResource(R.string.press_back_again_exit)

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingGalleryExport
        pendingGalleryExport = null
        if (granted && pending != null) {
            viewModel.saveOfflineToGallery(pending)
        } else {
            viewModel.emitMessage("Storage permission is needed to save to Gallery")
        }
    }

    val requestSaveToGallery: (DownloadedWallpaper) -> Unit = { downloaded ->
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.saveOfflineToGallery(downloaded)
            } else {
                pendingGalleryExport = downloaded
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.saveOfflineToGallery(downloaded)
        }
    }

    // Brief polished splash reveal (strictly NO App Open Ad!)
    LaunchedEffect(Unit) {
        delay(1000)
        showSplash = false
    }

    // Observe transient messages from ViewModel
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // Observe AdMob interstitial triggers from persistent background counters (every 5 downloads, >10 favorites)
    LaunchedEffect(viewModel) {
        viewModel.showInterstitialEvents.collect {
            AdMobManager.showInterstitialIfReady(activity, context)
        }
    }

    // Double-Back-to-Exit (strictly NO Exit Ad!)
    BackHandler(enabled = uiState.previewIndex == null) {
        when {
            uiState.activeTab != AppTab.EXPLORE -> {
                viewModel.selectTab(AppTab.EXPLORE)
            }

            uiState.query.isNotBlank() ||
                uiState.searchInput.isNotBlank() ||
                uiState.category != WallpaperCategory.All ||
                uiState.orientation != OrientationFilter.ALL -> {
                viewModel.resetFilters()
            }

            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2200L) {
                    onExitApp()
                } else {
                    lastBackPressMs = now
                    viewModel.emitMessage(pressBackMsg)
                }
            }
        }
    }

    val activeDownloadCount = uiState.activeDownloads.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitPointerEventScope {
                    var downPos: androidx.compose.ui.geometry.Offset? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull() ?: continue
                        if (change.pressed && !change.previousPressed) {
                            downPos = change.position
                        } else if (!change.pressed && change.previousPressed) {
                            val start = downPos
                            downPos = null
                            if (start != null) {
                                val dist = hypot(
                                    (change.position.x - start.x).toDouble(),
                                    (change.position.y - start.y).toDouble()
                                )
                                if (dist < slop) {
                                    viewModel.recordGlobalClick()
                                }
                            }
                        }
                    }
                }
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 720.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        if (!useRail) {
                            AuraBottomNavBar(
                                activeTab = uiState.activeTab,
                                savedCount = savedItems.size,
                                activeDownloadsCount = activeDownloadCount,
                                totalDownloadsCount = downloadedItems.size,
                                onSelectTab = viewModel::selectTab
                            )
                        }
                        // Sticky AdMob Banner anchored at the very bottom of the app
                        AdMobBannerCard(
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = uiState.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        TabIcon(
                                            tab = tab,
                                            selected = selected,
                                            savedCount = savedItems.size,
                                            activeDownloadsCount = activeDownloadCount,
                                            totalDownloadsCount = downloadedItems.size
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.activeTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab_content",
                        modifier = Modifier.weight(1f)
                    ) { tab ->
                        when (tab) {
                            AppTab.EXPLORE -> ExploreScreen(
                                uiState = uiState,
                                savedIds = savedIds,
                                downloadedIds = downloadedIds,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = { viewModel.toggleDarkTheme(isDarkTheme) },
                                onSearchInputChange = viewModel::onSearchInputChange,
                                onSubmitSearch = viewModel::submitSearch,
                                onClearSearch = viewModel::clearSearch,
                                onSelectCategory = viewModel::selectCategory,
                                onSelectOrientation = viewModel::selectOrientation,
                                onResetFilters = viewModel::resetFilters,
                                onRefresh = viewModel::refreshFeed,
                                onLoadMore = viewModel::loadNextPage,
                                onCardClick = { index -> viewModel.openPreview(uiState.wallpapers, index) },
                                onToggleSave = viewModel::toggleSave,
                                onDownloadClick = viewModel::downloadWallpaper
                            )

                            AppTab.SAVED -> SavedScreen(
                                savedItems = savedItems,
                                downloadedIds = downloadedIds,
                                activeDownloads = uiState.activeDownloads,
                                onCardClick = { index -> viewModel.openPreview(savedItems, index) },
                                onToggleSave = viewModel::toggleSave,
                                onDownloadClick = viewModel::downloadWallpaper,
                                onExploreClick = { viewModel.selectTab(AppTab.EXPLORE) }
                            )

                            AppTab.DOWNLOADS -> DownloadsScreen(
                                activeDownloads = uiState.activeDownloads,
                                downloadedItems = downloadedItems,
                                savingToGalleryIds = uiState.savingToGalleryIds,
                                applyingWallpaperId = uiState.applyingWallpaperId,
                                onPreviewOffline = viewModel::openPreview,
                                onSaveToGallery = requestSaveToGallery,
                                onApplyWallpaper = viewModel::applyWallpaper,
                                onDeleteDownloaded = viewModel::deleteDownloaded,
                                onExploreClick = { viewModel.selectTab(AppTab.EXPLORE) }
                            )

                            AppTab.MORE -> MoreScreen(
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = { viewModel.toggleDarkTheme(isDarkTheme) },
                                onOpenUrl = viewModel::openExternalUrl
                            )
                        }
                    }
                }
            }
        }

        // Full-Screen Swipeable Preview Overlay
        AnimatedVisibility(
            visible = uiState.previewIndex != null && uiState.previewItems.isNotEmpty(),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 14 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 14 })
        ) {
            PreviewOverlay(
                items = uiState.previewItems,
                initialIndex = uiState.previewIndex ?: 0,
                savedIds = savedIds,
                downloadedIds = downloadedIds,
                activeDownloads = uiState.activeDownloads,
                savingToGalleryIds = uiState.savingToGalleryIds,
                applyingWallpaperId = uiState.applyingWallpaperId,
                onIndexChanged = viewModel::updatePreviewIndex,
                onClose = viewModel::closePreview,
                onToggleSave = viewModel::toggleSave,
                onDownload = viewModel::downloadWallpaper,
                onSaveToGallery = { item ->
                    val existing = downloadedItems.firstOrNull { it.id == item.id }
                    if (existing != null) {
                        requestSaveToGallery(existing)
                    } else {
                        viewModel.saveItemToGalleryIfDownloaded(item.id)
                    }
                },
                onApplyWallpaper = viewModel::applyWallpaper,
                onShare = viewModel::shareWallpaper,
                onOpenUrl = viewModel::openExternalUrl
            )
        }

        // Animated Brand Splash Loading Overlay (no ads)
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AuraSplashOverlay()
        }
    }
}

@Composable
private fun AuraBottomNavBar(
    activeTab: AppTab,
    savedCount: Int,
    activeDownloadsCount: Int,
    totalDownloadsCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    TabIcon(
                        tab = tab,
                        selected = selected,
                        savedCount = savedCount,
                        activeDownloadsCount = activeDownloadsCount,
                        totalDownloadsCount = totalDownloadsCount
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun TabIcon(
    tab: AppTab,
    selected: Boolean,
    savedCount: Int,
    activeDownloadsCount: Int,
    totalDownloadsCount: Int
) {
    val icon = when (tab) {
        AppTab.EXPLORE -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
        AppTab.SAVED -> if (selected) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder
        AppTab.DOWNLOADS -> if (selected) Icons.Rounded.DownloadForOffline else Icons.Outlined.DownloadForOffline
        AppTab.MORE -> if (selected) Icons.Rounded.MoreHoriz else Icons.Outlined.MoreHoriz
    }

    val badgeCount = when (tab) {
        AppTab.SAVED -> savedCount
        AppTab.DOWNLOADS -> if (activeDownloadsCount > 0) activeDownloadsCount else totalDownloadsCount
        else -> 0
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (tab == AppTab.DOWNLOADS && activeDownloadsCount > 0) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(text = if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
