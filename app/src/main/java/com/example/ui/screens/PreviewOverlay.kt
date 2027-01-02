package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.model.DownloadProgress
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File

/**
 * Clean, authentic dark full-screen Wallpaper Preview viewer.
 * Renders BELOW the persistent top AdMob Banner in MainActivity so the banner
 * NEVER disappears or gets destroyed when opening or swiping wallpapers.
 */
@Composable
fun PreviewOverlay(
    items: List<WallpaperItem>,
    initialIndex: Int,
    savedIds: Set<String>,
    downloadedIds: Set<String>,
    activeDownloads: Map<String, DownloadProgress>,
    savingToGalleryIds: Set<String>,
    applyingWallpaperId: String?,
    onIndexChanged: (Int) -> Unit,
    onClose: () -> Unit,
    onToggleSave: (WallpaperItem) -> Unit,
    onDownload: (WallpaperItem) -> Unit,
    onSaveToGallery: (WallpaperItem) -> Unit,
    onApplyWallpaper: (WallpaperItem, WallpaperTarget) -> Unit,
    onShare: (WallpaperItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    BackHandler(onBack = onClose)

    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
    var showApplyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page -> onIndexChanged(page) }
    }

    val currentItem = items.getOrNull(pagerState.currentPage) ?: return
    val isSaved = currentItem.id in savedIds
    val isDownloaded = currentItem.id in downloadedIds || currentItem.localPath != null
    val downloadProgress = activeDownloads[currentItem.id]
    val isDownloading = downloadProgress != null
    val isSavingGallery = currentItem.id in savingToGalleryIds
    val isApplying = applyingWallpaperId == currentItem.id

    val topScrim = remember {
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))
    }
    val bottomScrim = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .testTag("preview_overlay")
    ) {
        // Full-bleed swipeable & zoomable photo stage
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            ZoomableWallpaperPage(item = items[page])
        }

        // Minimal translucent top bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(topScrim)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("preview_close_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = "${pagerState.currentPage + 1} / ${items.size}",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.92f)
            )

            IconButton(
                onClick = { onShare(currentItem) },
                modifier = Modifier.testTag("preview_share_icon")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share wallpaper",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Clean minimal bottom dock with info + 4 crisp actions
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(bottomScrim)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = currentItem.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${currentItem.dimensionsText} • ${currentItem.author} • ${currentItem.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Live percentage progress bar during active Download / Save to Gallery
            if (downloadProgress != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isSavingGallery) "Saving to Gallery…" else "Downloading…",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            text = downloadProgress.percent?.let { "$it%" } ?: "…",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF2DD4BF)
                        )
                    }
                    if (downloadProgress.percent != null) {
                        LinearProgressIndicator(
                            progress = { (downloadProgress.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF2DD4BF),
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF2DD4BF),
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewDockAction(
                    icon = if (isSaved) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    label = if (isSaved) "Saved" else "Save",
                    tint = if (isSaved) Color(0xFFFF5A5F) else Color.White,
                    enabled = true,
                    testTag = "preview_save_button",
                    onClick = { onToggleSave(currentItem) },
                    modifier = Modifier.weight(1f)
                )

                PreviewDockAction(
                    icon = if (isDownloaded) Icons.Rounded.Check else Icons.Rounded.Download,
                    label = when {
                        isDownloading && !isSavingGallery -> downloadProgress?.percent?.let { "$it%" } ?: "…"
                        isDownloaded -> "Offline"
                        else -> "Download"
                    },
                    tint = if (isDownloaded) Color(0xFF2DD4BF) else Color.White,
                    enabled = !isDownloading,
                    isBusy = isDownloading && !isSavingGallery,
                    testTag = "preview_download_button",
                    onClick = { onDownload(currentItem) },
                    modifier = Modifier.weight(1f)
                )

                PreviewDockAction(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = if (isSavingGallery) "Saving…" else "Save to Gallery",
                    tint = Color.White,
                    enabled = !isSavingGallery && !isDownloading,
                    isBusy = isSavingGallery,
                    testTag = "preview_gallery_button",
                    onClick = { onSaveToGallery(currentItem) },
                    modifier = Modifier.weight(1.3f)
                )

                if (!currentItem.isLogo) {
                    PreviewDockAction(
                        icon = Icons.Rounded.Wallpaper,
                        label = if (isApplying) "Setting…" else "Set",
                        tint = Color.White,
                        enabled = !isApplying,
                        isBusy = isApplying,
                        testTag = "preview_apply_button",
                        onClick = { showApplyDialog = true },
                        modifier = Modifier.weight(0.95f)
                    )
                }
            }
        }

        if (showApplyDialog) {
            AlertDialog(
                onDismissRequest = { showApplyDialog = false },
                title = {
                    Text(
                        text = "Set Wallpaper",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PreviewApplyRow(
                            label = WallpaperTarget.HOME.label,
                            icon = Icons.Rounded.Smartphone,
                            onClick = {
                                showApplyDialog = false
                                onApplyWallpaper(currentItem, WallpaperTarget.HOME)
                            }
                        )
                        PreviewApplyRow(
                            label = WallpaperTarget.LOCK.label,
                            icon = Icons.Rounded.Lock,
                            onClick = {
                                showApplyDialog = false
                                onApplyWallpaper(currentItem, WallpaperTarget.LOCK)
                            }
                        )
                        PreviewApplyRow(
                            label = WallpaperTarget.BOTH.label,
                            icon = Icons.Rounded.Wallpaper,
                            onClick = {
                                showApplyDialog = false
                                onApplyWallpaper(currentItem, WallpaperTarget.BOTH)
                            }
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showApplyDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun PreviewDockAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag)
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(19.dp),
                strokeWidth = 2.dp,
                color = Color(0xFF2DD4BF)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) tint else tint.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ZoomableWallpaperPage(item: WallpaperItem) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 3.5f)
        scale = nextScale
        offset = if (nextScale > 1f) offset + panChange else Offset.Zero
    }

    val candidateSources: List<Any> = remember(item.localPath, item.previewUrl, item.thumbUrl, item.downloadUrl) {
        val local = item.localPath?.let { File(it) }
        if (local != null && local.exists()) {
            listOf(local)
        } else {
            listOf(item.previewUrl, item.thumbUrl, item.downloadUrl)
                .filter { it.isNotBlank() }
                .distinct()
        }
    }

    var fallbackIndex by remember(item.id, item.previewUrl) { mutableIntStateOf(0) }
    var retryToken by remember(item.id, item.previewUrl) { mutableIntStateOf(0) }
    val imageData: Any = candidateSources.getOrNull(fallbackIndex) ?: item.thumbUrl

    val request = remember(imageData, retryToken) {
        ImageRequest.Builder(context)
            .data(imageData)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(180)
            .apply {
                if (retryToken > 0) {
                    setParameter("retry", retryToken, memoryCacheKey = null)
                }
            }
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (item.isLogo) Color.White else Color(0xFF09090B))
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    }
                )
            }
            .transformable(state = transformState, enabled = scale > 1f),
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            loading = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = Color.White.copy(alpha = 0.85f),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            onError = {
                if (fallbackIndex < candidateSources.lastIndex) {
                    fallbackIndex += 1
                }
            },
            error = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = "Preview unavailable",
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Unable to load preview",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            fallbackIndex = 0
                            retryToken += 1
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", color = Color.White)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(if (item.isLogo) 28.dp else 0.dp)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@Composable
private fun PreviewApplyRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
