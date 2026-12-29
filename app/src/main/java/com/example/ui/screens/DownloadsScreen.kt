package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import com.example.ui.components.EmptyStateView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class DownloadsViewMode { LIST, GRID }

private enum class DownloadsSort(val label: String) {
    DATE_NEWEST("Newest Date"),
    DATE_OLDEST("Oldest Date"),
    SIZE_LARGEST("Largest Size"),
    NAME_AZ("Name A-Z")
}

private enum class DownloadsTimeFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    LAST_24H("Last 24h"),
    LAST_7D("Last 7 Days")
}

@Composable
fun DownloadsScreen(
    activeDownloads: Map<String, DownloadProgress>,
    downloadedItems: List<DownloadedWallpaper>,
    savingToGalleryIds: Set<String>,
    applyingWallpaperId: String?,
    onPreviewOffline: (List<WallpaperItem>, Int) -> Unit,
    onSaveToGallery: (DownloadedWallpaper) -> Unit,
    onApplyWallpaper: (WallpaperItem, WallpaperTarget) -> Unit,
    onDeleteDownloaded: (String) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeList = remember(activeDownloads) { activeDownloads.values.toList() }

    var viewMode by rememberSaveable { mutableStateOf(DownloadsViewMode.LIST) }
    var sortOption by rememberSaveable { mutableStateOf(DownloadsSort.DATE_NEWEST) }
    var timeFilter by rememberSaveable { mutableStateOf(DownloadsTimeFilter.ALL) }
    var showGraph by rememberSaveable { mutableStateOf(true) }

    var applyDialogItem by remember { mutableStateOf<WallpaperItem?>(null) }
    var deleteDialogItem by remember { mutableStateOf<DownloadedWallpaper?>(null) }

    // Apply time filter and date/size/name sorting
    val filteredItems = remember(downloadedItems, timeFilter, sortOption) {
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val byTime = when (timeFilter) {
            DownloadsTimeFilter.ALL -> downloadedItems
            DownloadsTimeFilter.TODAY -> downloadedItems.filter { it.downloadedAt >= startOfToday }
            DownloadsTimeFilter.LAST_24H -> downloadedItems.filter { now - it.downloadedAt <= 24L * 60L * 60L * 1000L }
            DownloadsTimeFilter.LAST_7D -> downloadedItems.filter { now - it.downloadedAt <= 7L * 24L * 60L * 60L * 1000L }
        }

        when (sortOption) {
            DownloadsSort.DATE_NEWEST -> byTime.sortedByDescending { it.downloadedAt }
            DownloadsSort.DATE_OLDEST -> byTime.sortedBy { it.downloadedAt }
            DownloadsSort.SIZE_LARGEST -> byTime.sortedByDescending { it.fileSizeBytes }
            DownloadsSort.NAME_AZ -> byTime.sortedBy { it.title.lowercase(Locale.getDefault()) }
        }
    }

    val previewableList = remember(filteredItems) { filteredItems.map { it.toWallpaperItem() } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridCols = if (viewMode == DownloadsViewMode.GRID) {
            when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
        } else {
            1
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(gridCols),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("downloads_manager_list")
        ) {
            // Header with List / Grid / Graph toggles
            item(key = "downloads_header", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Download Manager",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${filteredItems.size} of ${downloadedItems.size} offline • Tap to preview",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Compact accessible toggle bar (Graph + List/Grid)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (downloadedItems.isNotEmpty()) {
                                IconButton(
                                    onClick = { showGraph = !showGraph },
                                    modifier = Modifier.testTag("downloads_toggle_graph")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (showGraph) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BarChart,
                                            contentDescription = "Toggle activity graph",
                                            tint = if (showGraph) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    viewMode = if (viewMode == DownloadsViewMode.LIST) {
                                        DownloadsViewMode.GRID
                                    } else {
                                        DownloadsViewMode.LIST
                                    }
                                },
                                modifier = Modifier.testTag("downloads_toggle_view_mode")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == DownloadsViewMode.LIST) {
                                            Icons.Rounded.GridView
                                        } else {
                                            Icons.Rounded.ViewAgenda
                                        },
                                        contentDescription = if (viewMode == DownloadsViewMode.LIST) "Switch to grid view" else "Switch to list view",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 7-Day Activity Bar Graph + Storage Summary Card
                    if (showGraph && downloadedItems.isNotEmpty()) {
                        DownloadsActivityGraphCard(items = downloadedItems)
                    }

                    // Time Filter Chips (All Time / Today / Last 24h / Last 7 Days)
                    if (downloadedItems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .padding(end = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = "Time filter",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                items(DownloadsTimeFilter.entries, key = { it.name }) { tf ->
                                    FilterChipPill(
                                        label = tf.label,
                                        selected = timeFilter == tf,
                                        testTag = "dl_time_${tf.name.lowercase()}",
                                        onClick = { timeFilter = tf }
                                    )
                                }
                            }

                            // Sort Chips (Date Newest / Date Oldest / Largest Size / Name)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(DownloadsSort.entries, key = { it.name }) { s ->
                                    FilterChipPill(
                                        label = s.label,
                                        selected = sortOption == s,
                                        testTag = "dl_sort_${s.name.lowercase()}",
                                        onClick = { sortOption = s }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Downloads Section with Live Progress %
            if (activeList.isNotEmpty()) {
                item(key = "active_header", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Downloading (${activeList.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(
                    items = activeList,
                    key = { "active_${it.itemId}" },
                    span = { GridItemSpan(maxLineSpan) }
                ) { progress ->
                    ActiveDownloadCard(progress = progress)
                }
            }

            // Completed Offline Library
            if (filteredItems.isNotEmpty()) {
                item(key = "completed_header", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = if (viewMode == DownloadsViewMode.GRID) {
                            "Offline Grid (${filteredItems.size})"
                        } else {
                            "Offline List (${filteredItems.size})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                itemsIndexed(
                    items = filteredItems,
                    key = { _, item -> item.id }
                ) { index, item ->
                    if (viewMode == DownloadsViewMode.GRID) {
                        DownloadedWallpaperGridCard(
                            item = item,
                            isSavingToGallery = item.id in savingToGalleryIds,
                            isApplying = applyingWallpaperId == item.id,
                            onOpenPreview = { onPreviewOffline(previewableList, index) },
                            onSaveToGallery = { onSaveToGallery(item) },
                            onSetWallpaper = { applyDialogItem = item.toWallpaperItem() },
                            onDeleteClick = { deleteDialogItem = item }
                        )
                    } else {
                        DownloadedWallpaperRowCard(
                            item = item,
                            isSavingToGallery = item.id in savingToGalleryIds,
                            isApplying = applyingWallpaperId == item.id,
                            onOpenPreview = { onPreviewOffline(previewableList, index) },
                            onSaveToGallery = { onSaveToGallery(item) },
                            onSetWallpaper = { applyDialogItem = item.toWallpaperItem() },
                            onDeleteClick = { deleteDialogItem = item }
                        )
                    }
                }
            } else if (downloadedItems.isNotEmpty()) {
                item(key = "filter_empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyStateView(
                        title = "No Matches for This Filter",
                        subtitle = "Try switching the time filter back to All Time to see all downloaded wallpapers.",
                        icon = Icons.Rounded.Schedule,
                        actionLabel = "Show All",
                        onActionClick = { timeFilter = DownloadsTimeFilter.ALL },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            } else if (activeList.isEmpty()) {
                item(key = "downloads_empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyStateView(
                        title = "No Downloads Yet",
                        subtitle = "Download any wallpaper to keep it offline inside the app, view live progress here, apply it offline, or save it to your Gallery.",
                        icon = Icons.Rounded.DownloadDone,
                        actionLabel = "Explore Wallpapers",
                        onActionClick = onExploreClick,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        }
    }

    // Apply Offline Wallpaper Dialog
    applyDialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { applyDialogItem = null },
            title = { Text("Set Offline Wallpaper", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OfflineApplyTargetRow(
                        label = WallpaperTarget.HOME.label,
                        icon = Icons.Rounded.Smartphone,
                        onClick = {
                            applyDialogItem = null
                            onApplyWallpaper(item, WallpaperTarget.HOME)
                        }
                    )
                    OfflineApplyTargetRow(
                        label = WallpaperTarget.LOCK.label,
                        icon = Icons.Rounded.Lock,
                        onClick = {
                            applyDialogItem = null
                            onApplyWallpaper(item, WallpaperTarget.LOCK)
                        }
                    )
                    OfflineApplyTargetRow(
                        label = WallpaperTarget.BOTH.label,
                        icon = Icons.Rounded.Wallpaper,
                        onClick = {
                            applyDialogItem = null
                            onApplyWallpaper(item, WallpaperTarget.BOTH)
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { applyDialogItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Confirm Delete Dialog
    deleteDialogItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteDialogItem = null },
            title = { Text("Delete Download?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Remove \"${item.title}\" from the app's offline downloads? Any copy already saved to your Gallery will remain.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteDialogItem = null
                        onDeleteDownloaded(item.id)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.tertiary)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DownloadsActivityGraphCard(items: List<DownloadedWallpaper>) {
    val totalBytes = remember(items) { items.sumOf { it.fileSizeBytes } }
    val galleryCount = remember(items) { items.count { it.savedToGallery } }
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }

    val dailyBuckets = remember(items) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayMs = 24L * 60L * 60L * 1000L
        val todayStart = cal.timeInMillis
        (6 downTo 0).map { daysAgo ->
            val start = todayStart - daysAgo * dayMs
            val end = start + dayMs
            val count = items.count { it.downloadedAt in start until end }
            dayFmt.format(Date(start)).take(2) to count
        }
    }
    val maxCount = remember(dailyBuckets) { (dailyBuckets.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    val totalSizeText = remember(totalBytes) {
        when {
            totalBytes >= 1024L * 1024L -> String.format("%.1f MB", totalBytes / (1024.0 * 1024.0))
            totalBytes >= 1024L -> "${totalBytes / 1024L} KB"
            else -> "$totalBytes B"
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("downloads_activity_graph")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "7-Day Downloads Graph",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$totalSizeText • $galleryCount in Gallery",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                val barCount = dailyBuckets.size
                val slotWidth = size.width / barCount
                val barWidth = slotWidth * 0.48f
                val maxHeight = size.height - 6.dp.toPx()

                dailyBuckets.forEachIndexed { index, (_, count) ->
                    val x = index * slotWidth + (slotWidth - barWidth) / 2f
                    // Track background bar
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, maxHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    if (count > 0) {
                        val h = (count.toFloat() / maxCount.toFloat()) * maxHeight
                        val minH = h.coerceAtLeast(8.dp.toPx())
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = Offset(x, maxHeight - minH),
                            size = Size(barWidth, minH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                dailyBuckets.forEach { (label, count) ->
                    Text(
                        text = if (count > 0) "$label ($count)" else label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadCard(progress: DownloadProgress) {
    val context = LocalContext.current
    val request = remember(progress.thumbUrl) {
        ImageRequest.Builder(context)
            .data(progress.thumbUrl)
            .size(160, 160)
            .crossfade(120)
            .build()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = request,
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = progress.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (progress.percent != null) "${progress.percent}%" else "...",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (progress.percent != null) {
                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer,
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer,
                        strokeCap = StrokeCap.Round
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatBytesProgress(progress.bytesRead, progress.totalBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DownloadedWallpaperRowCard(
    item: DownloadedWallpaper,
    isSavingToGallery: Boolean,
    isApplying: Boolean,
    onOpenPreview: () -> Unit,
    onSaveToGallery: () -> Unit,
    onSetWallpaper: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(item.localPath) { File(item.localPath) }
    val request = remember(item.localPath) {
        ImageRequest.Builder(context)
            .data(localFile)
            .size(200, 260)
            .crossfade(120)
            .build()
    }
    val dateLabel = remember(item.downloadedAt) { formatTimestamp(item.downloadedAt) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPreview)
            .testTag("downloaded_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = request,
                contentDescription = item.title,
                contentScale = if (item.isLogo) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.width} × ${item.height} • ${item.formattedSize}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (item.savedToGallery) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = if (item.savedToGallery) "In Gallery" else "Offline Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.savedToGallery) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSaveToGallery,
                    enabled = !isSavingToGallery,
                    modifier = Modifier.testTag("dl_gallery_${item.id}")
                ) {
                    if (isSavingToGallery) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = if (item.savedToGallery) Icons.Rounded.CheckCircle else Icons.Rounded.PhotoLibrary,
                            contentDescription = "Save to Gallery",
                            tint = if (item.savedToGallery) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (!item.isLogo) {
                    IconButton(
                        onClick = onSetWallpaper,
                        enabled = !isApplying,
                        modifier = Modifier.testTag("dl_apply_${item.id}")
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = "Set Wallpaper offline",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("dl_delete_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete download",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedWallpaperGridCard(
    item: DownloadedWallpaper,
    isSavingToGallery: Boolean,
    isApplying: Boolean,
    onOpenPreview: () -> Unit,
    onSaveToGallery: () -> Unit,
    onSetWallpaper: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(item.localPath) { File(item.localPath) }
    val request = remember(item.localPath) {
        ImageRequest.Builder(context)
            .data(localFile)
            .size(420, 560)
            .crossfade(120)
            .build()
    }
    val dateLabel = remember(item.downloadedAt) { formatTimestamp(item.downloadedAt) }
    val scrim = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (item.isLogo) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (item.isLogo) 1f else 3f / 4f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPreview)
            .testTag("downloaded_grid_item_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = request,
                contentDescription = item.title,
                contentScale = if (item.isLogo) ContentScale.Fit else ContentScale.Crop,
                modifier = if (item.isLogo) Modifier.fillMaxSize().padding(18.dp) else Modifier.fillMaxSize()
            )

            // Top badge
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = if (item.savedToGallery) "Gallery" else item.formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            // Bottom overlay with date + quick actions
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(scrim)
                    .padding(start = 8.dp, end = 2.dp, top = 24.dp, bottom = 4.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onSaveToGallery,
                            enabled = !isSavingToGallery
                        ) {
                            Icon(
                                imageVector = if (item.savedToGallery) Icons.Rounded.CheckCircle else Icons.Rounded.PhotoLibrary,
                                contentDescription = "Save to Gallery",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (!item.isLogo) {
                            IconButton(
                                onClick = onSetWallpaper,
                                enabled = !isApplying
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wallpaper,
                                    contentDescription = "Set wallpaper",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = onDeleteClick) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineApplyTargetRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    val sdf = SimpleDateFormat("MMM d • hh:mm a", Locale.getDefault())
    return sdf.format(Date(millis))
}

private fun formatBytesProgress(read: Long, total: Long): String {
    val readKb = read / 1024L
    return if (total > 0L) {
        val totalKb = total / 1024L
        if (total >= 1024L * 1024L) {
            String.format("%.1f MB / %.1f MB", read / (1024.0 * 1024.0), total / (1024.0 * 1024.0))
        } else {
            "$readKb KB / $totalKb KB"
        }
    } else {
        "$readKb KB downloaded"
    }
}
