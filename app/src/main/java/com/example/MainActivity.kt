package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.model.WallpaperItem
import com.example.ui.components.AuraSplashOverlay
import com.example.ui.components.PersistentTopAdBanner
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.PreviewOverlay
import com.example.ui.screens.SavedScreen
import com.example.ui.theme.AuraWallsTheme
import com.example.ui.viewmodel.AuraWallsViewModel
import kotlinx.coroutines.delay
import kotlin.math.hypot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AuraWallsApp).container

        setContent {
            val viewModel: AuraWallsViewModel = viewModel(
                factory = AuraWallsViewModel.factory(applicationContext, container)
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
                PixelleRoot(
                    viewModel = viewModel,
                    isDarkTheme = isDark,
                    onExitApp = { finish() }
                )
            }
        }
    }
}

@Composable
private fun PixelleRoot(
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

    var showSplash by remember { mutableStateOf(true) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var pendingOfflineGallery by remember { mutableStateOf<DownloadedWallpaper?>(null) }
    var pendingItemGallery by remember { mutableStateOf<WallpaperItem?>(null) }

    val pressBackMsg = stringResource(R.string.press_back_again_exit)

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingOff = pendingOfflineGallery
        val pendingItem = pendingItemGallery
        pendingOfflineGallery = null
        pendingItemGallery = null
        if (granted) {
            when {
                pendingOff != null -> viewModel.saveOfflineToGallery(pendingOff)
                pendingItem != null -> viewModel.saveItemToGallery(pendingItem)
            }
        } else {
            viewModel.showToast("Storage permission needed to save to Gallery")
        }
    }

    val requestSaveOfflineToGallery: (DownloadedWallpaper) -> Unit = { downloaded ->
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.saveOfflineToGallery(downloaded)
            } else {
                pendingOfflineGallery = downloaded
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.saveOfflineToGallery(downloaded)
        }
    }

    val requestSaveItemToGallery: (WallpaperItem) -> Unit = { item ->
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.saveItemToGallery(item)
            } else {
                pendingItemGallery = item
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.saveItemToGallery(item)
        }
    }

    // Brief clean splash reveal (strictly NO App Open Ad!)
    LaunchedEffect(Unit) {
        delay(850)
        showSplash = false
    }

    // Real Android Toast feedback strictly after completion or failure
    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // Observe AdMob interstitial triggers (every 5 downloads, >10 favorites, every 40 taps)
    LaunchedEffect(viewModel) {
        viewModel.showInterstitialEvents.collect {
            AdMobManager.showInterstitialIfReady(activity, context)
        }
    }

    // Double-back-to-exit (strictly NO Exit Ad!)
    BackHandler(enabled = uiState.previewIndex == null) {
        when {
            uiState.activeTab != AppTab.HOME -> {
                viewModel.selectTab(AppTab.HOME)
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
                    viewModel.showToast(pressBackMsg)
                }
            }
        }
    }

    val activeDownloadCount = uiState.activeDownloads.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Single persistent top-anchored AdMob Banner shared across Home, Saved, Download, AND Preview!
            // Never destroyed or hidden during tab navigation or wallpaper previews.
            PersistentTopAdBanner(
                modifier = Modifier.fillMaxWidth()
            )

            // Main content area containing tabs and Preview overlay underneath the persistent banner
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 720.dp

                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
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
                                            label = {
                                                Text(
                                                    text = tab.label,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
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
                                    AppTab.HOME -> ExploreScreen(
                                        uiState = uiState,
                                        savedIds = savedIds,
                                        downloadedIds = downloadedIds,
                                        isDarkTheme = isDarkTheme,
                                        onToggleTheme = { viewModel.toggleDarkTheme(isDarkTheme) },
                                        onToggleSearch = viewModel::toggleSearchBar,
                                        onSearchInputChange = viewModel::onSearchInputChange,
                                        onSubmitSearch = viewModel::submitSearch,
                                        onClearSearch = viewModel::clearSearch,
                                        onSelectCategory = viewModel::selectCategory,
                                        onSelectOrientation = viewModel::selectOrientation,
                                        onResetFilters = viewModel::resetFilters,
                                        onRetry = viewModel::retryFeed,
                                        onRefresh = viewModel::refreshFeed,
                                        onLoadMore = viewModel::loadNextPage,
                                        onCardClick = { list, index -> viewModel.openPreview(list, index) },
                                        onToggleSave = viewModel::toggleSave,
                                        onDownloadClick = viewModel::downloadWallpaper,
                                        onOpenUrl = viewModel::openExternalUrl
                                    )

                                    AppTab.SAVED -> SavedScreen(
                                        savedItems = savedItems,
                                        downloadedIds = downloadedIds,
                                        activeDownloads = uiState.activeDownloads,
                                        onCardClick = { index -> viewModel.openPreview(savedItems, index) },
                                        onToggleSave = viewModel::toggleSave,
                                        onDownloadClick = viewModel::downloadWallpaper,
                                        onExploreClick = { viewModel.selectTab(AppTab.HOME) }
                                    )

                                    AppTab.DOWNLOAD -> DownloadsScreen(
                                        activeDownloads = uiState.activeDownloads,
                                        downloadedItems = downloadedItems,
                                        savingToGalleryIds = uiState.savingToGalleryIds,
                                        applyingWallpaperId = uiState.applyingWallpaperId,
                                        onPreviewOffline = viewModel::openPreview,
                                        onSaveToGallery = requestSaveOfflineToGallery,
                                        onApplyWallpaper = viewModel::applyWallpaper,
                                        onDeleteDownloaded = viewModel::deleteDownloaded,
                                        onExploreClick = { viewModel.selectTab(AppTab.HOME) }
                                    )
                                }
                            }
                        }

                        if (!useRail) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .navigationBarsPadding()
                            ) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                PixelleBottomNavBar(
                                    activeTab = uiState.activeTab,
                                    savedCount = savedItems.size,
                                    activeDownloadsCount = activeDownloadCount,
                                    totalDownloadsCount = downloadedItems.size,
                                    onSelectTab = viewModel::selectTab
                                )
                            }
                        }
                    }
                }

                // Preview Overlay sits inside the content Box directly BELOW the persistent top AdMob Banner
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.previewIndex != null && uiState.previewItems.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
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
                        onSaveToGallery = requestSaveItemToGallery,
                        onApplyWallpaper = viewModel::applyWallpaper,
                        onShare = viewModel::shareWallpaper
                    )
                }
            }
        }

        // Clean brand splash overlay (no ads)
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
private fun PixelleBottomNavBar(
    activeTab: AppTab,
    savedCount: Int,
    activeDownloadsCount: Int,
    totalDownloadsCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.height(64.dp)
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
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant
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
        AppTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        AppTab.SAVED -> if (selected) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder
        AppTab.DOWNLOAD -> if (selected) Icons.Rounded.DownloadForOffline else Icons.Outlined.DownloadForOffline
    }

    val badgeCount = when (tab) {
        AppTab.SAVED -> savedCount
        AppTab.DOWNLOAD -> if (activeDownloadsCount > 0) activeDownloadsCount else totalDownloadsCount
        else -> 0
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (tab == AppTab.DOWNLOAD && activeDownloadsCount > 0) {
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
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                modifier = Modifier.size(20.dp)
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            modifier = Modifier.size(20.dp)
        )
    }
}
