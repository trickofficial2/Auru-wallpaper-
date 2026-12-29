package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val previewableList = remember(downloadedItems) { downloadedItems.map { it.toWallpaperItem() } }

    var applyDialogItem by remember { mutableStateOf<WallpaperItem?>(null) }
    var deleteDialogItem by remember { mutableStateOf<DownloadedWallpaper?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("downloads_manager_list")
        ) {
            item(key = "downloads_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Download Manager",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Offline wallpapers inside app • Save to Gallery anytime",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${downloadedItems.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Active Downloads Section with Live Progress %
            if (activeList.isNotEmpty()) {
                item(key = "active_header") {
                    Text(
                        text = "Downloading (${activeList.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                items(activeList, key = { "active_${it.itemId}" }) { progress ->
                    ActiveDownloadCard(progress = progress)
                }
            }

            // Completed Offline Downloads Section
            if (downloadedItems.isNotEmpty()) {
                item(key = "completed_header") {
                    Text(
                        text = "Offline Library (${downloadedItems.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                itemsIndexed(downloadedItems, key = { _, item -> item.id }) { index, item ->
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
            } else if (activeList.isEmpty()) {
                item(key = "downloads_empty") {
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // 48dp accessible action icons: Save to Gallery, Set Wallpaper offline, Delete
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
