package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AuraWallsConfig
import com.example.data.model.FeedEntry
import com.example.data.model.OrientationFilter
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import com.example.ui.components.AuraBrandLogo
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExternalLinkCard
import com.example.ui.components.InFeedAdSlotCard
import com.example.ui.components.ShimmerSkeletonCard
import com.example.ui.components.TrendingWallpaperCard
import com.example.ui.components.WallpaperCard
import com.example.ui.viewmodel.AuraWallsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    uiState: AuraWallsUiState,
    savedIds: Set<String>,
    downloadedIds: Set<String>,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchInputChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectCategory: (WallpaperCategory) -> Unit,
    onSelectOrientation: (OrientationFilter) -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onCardClick: (List<WallpaperItem>, Int) -> Unit,
    onToggleSave: (WallpaperItem) -> Unit,
    onDownloadClick: (WallpaperItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val focusManager = LocalFocusManager.current
    var showMenuSheet by remember { mutableStateOf(false) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 6 && lastVisible >= totalItems - 7
        }
    }

    LaunchedEffect(shouldLoadMore, uiState.wallpapers.size, uiState.hasMore, uiState.isLoadingMore) {
        if (shouldLoadMore && uiState.hasMore && !uiState.isLoadingMore && !uiState.isLoadingInitial) {
            onLoadMore()
        }
    }

    LaunchedEffect(uiState.category, uiState.orientation, uiState.query) {
        if (gridState.firstVisibleItemIndex > 0) {
            gridState.scrollToItem(0)
        }
    }

    val cardAspectRatio = when (uiState.orientation) {
        OrientationFilter.PORTRAIT -> 9f / 15f
        OrientationFilter.LANDSCAPE -> 16f / 10f
        OrientationFilter.ALL -> 3f / 4.2f
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columnCount = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_wallpaper_grid")
            ) {
                item(
                    key = "home_header",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "header"
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Clean Compact Brand Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onResetFilters() }
                                    .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                AuraBrandLogo(size = 28.dp, cornerRadius = 7.dp)
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onToggleSearch(!uiState.isSearchVisible) },
                                    modifier = Modifier.testTag("toggle_search_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isSearchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = if (uiState.isSearchVisible) "Close search" else "Search wallpapers",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onToggleTheme,
                                    modifier = Modifier.testTag("theme_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = "Toggle theme",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showMenuSheet = true },
                                    modifier = Modifier.testTag("home_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Settings and links",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Collapsible Sleek Search Bar
                        AnimatedVisibility(visible = uiState.isSearchVisible || uiState.query.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 12.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (uiState.searchInput.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_placeholder),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = uiState.searchInput,
                                            onValueChange = onSearchInputChange,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    focusManager.clearFocus()
                                                    onSubmitSearch()
                                                }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("search_input")
                                        )
                                    }
                                    if (uiState.searchInput.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                focusManager.clearFocus()
                                                onClearSearch()
                                            },
                                            modifier = Modifier.testTag("clear_search_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Horizontal Scrollable Categories (15 rich categories)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(
                                items = WallpaperCategory.entries,
                                key = { _, cat -> cat.name }
                            ) { _, cat ->
                                val selected = uiState.category == cat && uiState.query.isBlank()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            focusManager.clearFocus()
                                            onSelectCategory(cat)
                                        }
                                        .testTag("category_chip_${cat.name.lowercase()}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        border = if (selected) null else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Text(
                                            text = cat.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Orientation Filter Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OrientationFilter.entries.forEach { orient ->
                                val selected = uiState.orientation == orient
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onSelectOrientation(orient) }
                                        .testTag("orientation_${orient.key}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        }
                                    ) {
                                        Text(
                                            text = orient.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            if (!uiState.isLoadingInitial && uiState.wallpapers.isNotEmpty()) {
                                Text(
                                    text = "${uiState.wallpapers.size} items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Percentage-based loading indicator during initial load
                        if (uiState.isLoadingInitial) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Loading wallpapers…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${uiState.loadingPercent.coerceIn(0, 100)}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (uiState.loadingPercent / 100f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }

                        // Popular & Trending Spotlight Carousel (shown at top of All feed)
                        if (uiState.category == WallpaperCategory.All &&
                            uiState.query.isBlank() &&
                            uiState.trendingItems.isNotEmpty()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Popular & Trending",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "See all",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSelectCategory(WallpaperCategory.Trending) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(
                                        items = uiState.trendingItems,
                                        key = { _, item -> "tr_${item.id}" }
                                    ) { idx, item ->
                                        TrendingWallpaperCard(
                                            item = item,
                                            onClick = { onCardClick(uiState.trendingItems, idx) }
                                        )
                                    }
                                }
                            }
                        }

                        // Section Heading
                        Text(
                            text = uiState.headingText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                when {
                    uiState.isLoadingInitial -> {
                        items(count = 8, key = { "skeleton_$it" }, contentType = { "skeleton" }) {
                            ShimmerSkeletonCard(aspectRatio = cardAspectRatio)
                        }
                    }

                    uiState.feedEntries.isEmpty() -> {
                        item(
                            key = "empty_state",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "empty"
                        ) {
                            val hasFilters = uiState.query.isNotBlank() ||
                                uiState.category != WallpaperCategory.All ||
                                uiState.orientation != OrientationFilter.ALL
                            EmptyStateView(
                                title = if (hasFilters) "No Wallpapers Found" else "Unable to Load Wallpapers",
                                subtitle = uiState.errorMessage
                                    ?: "Could not load wallpapers right now. Check your internet and tap Retry.",
                                actionLabel = if (hasFilters) "Reset Filters" else "Retry",
                                onActionClick = if (hasFilters) onResetFilters else onRetry,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    else -> {
                        items(
                            items = uiState.feedEntries,
                            key = { entry -> entry.stableKey },
                            span = { entry ->
                                when (entry) {
                                    is FeedEntry.AdSlotEntry -> GridItemSpan(maxLineSpan)
                                    is FeedEntry.WallpaperEntry -> GridItemSpan(1)
                                }
                            },
                            contentType = { entry ->
                                when (entry) {
                                    is FeedEntry.AdSlotEntry -> "ad_slot"
                                    is FeedEntry.WallpaperEntry -> if (entry.item.isLogo) "logo" else "photo"
                                }
                            }
                        ) { entry ->
                            when (entry) {
                                is FeedEntry.WallpaperEntry -> {
                                    val item = entry.item
                                    WallpaperCard(
                                        item = item,
                                        aspectRatio = cardAspectRatio,
                                        isSaved = item.id in savedIds,
                                        isDownloaded = item.id in downloadedIds,
                                        downloadProgress = uiState.activeDownloads[item.id],
                                        onCardClick = { onCardClick(uiState.wallpapers, entry.wallpaperIndex) },
                                        onToggleSave = { onToggleSave(item) },
                                        onDownloadClick = { onDownloadClick(item) }
                                    )
                                }

                                is FeedEntry.AdSlotEntry -> {
                                    InFeedAdSlotCard(
                                        slotIndex = entry.slotIndex,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        item(
                            key = "footer_sentinel",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "footer"
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    uiState.isLoadingMore -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(
                                                text = "Loading more…",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    !uiState.hasMore && uiState.wallpapers.isNotEmpty() -> {
                                        Text(
                                            text = "You're all caught up",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Compact Settings & Links Bottom Sheet (preserves Community, More Apps & Dark Theme)
    if (showMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AuraBrandLogo(size = 36.dp, cornerRadius = 9.dp)
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Version ${AuraWallsConfig.APP_VERSION}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dark AMOLED Theme",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isDarkTheme) "On" else "Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = { onToggleTheme() },
                            modifier = Modifier.testTag("sheet_theme_switch")
                        )
                    }
                }

                ExternalLinkCard(
                    title = stringResource(R.string.action_community),
                    subtitle = "Join UniOrbit on Telegram",
                    badge = "Telegram",
                    icon = Icons.Rounded.Groups,
                    testTagName = "community_link_card",
                    onClick = {
                        showMenuSheet = false
                        onOpenUrl(AuraWallsConfig.COMMUNITY_URL)
                    }
                )

                ExternalLinkCard(
                    title = stringResource(R.string.action_more_apps),
                    subtitle = "Explore more apps on TrickAppStor",
                    badge = "Apps",
                    icon = Icons.Rounded.Apps,
                    testTagName = "more_apps_link_card",
                    onClick = {
                        showMenuSheet = false
                        onOpenUrl(AuraWallsConfig.MORE_APPS_URL)
                    }
                )

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Sources: Lorem Picsum, Wikimedia Commons, Openverse & NASA Image Library.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
