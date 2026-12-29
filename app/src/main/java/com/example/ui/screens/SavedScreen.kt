package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadProgress
import com.example.data.model.WallpaperItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.WallpaperCard

@Composable
fun SavedScreen(
    savedItems: List<WallpaperItem>,
    downloadedIds: Set<String>,
    activeDownloads: Map<String, DownloadProgress>,
    onCardClick: (Int) -> Unit,
    onToggleSave: (WallpaperItem) -> Unit,
    onDownloadClick: (WallpaperItem) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columnCount = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("saved_wallpaper_grid")
        ) {
            item(
                key = "saved_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Saved Wallpapers",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Stored offline on your device",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${savedItems.size} saved",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (savedItems.isEmpty()) {
                item(
                    key = "saved_empty",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    EmptyStateView(
                        title = "No Saved Wallpapers Yet",
                        subtitle = "Tap the heart icon on any wallpaper or logo to keep it in your offline collection.",
                        icon = Icons.Rounded.FavoriteBorder,
                        actionLabel = "Explore Wallpapers",
                        onActionClick = onExploreClick,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = savedItems,
                    key = { _, item -> item.id },
                    contentType = { _, item -> if (item.isLogo) "logo" else "photo" }
                ) { index, item ->
                    WallpaperCard(
                        item = item,
                        aspectRatio = if (item.isPortrait) 9f / 15f else 3f / 4f,
                        isSaved = true,
                        isDownloaded = item.id in downloadedIds,
                        downloadProgress = activeDownloads[item.id],
                        onCardClick = { onCardClick(index) },
                        onToggleSave = { onToggleSave(item) },
                        onDownloadClick = { onDownloadClick(item) }
                    )
                }
            }
        }
    }
}
