package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.DownloadProgress
import com.example.data.model.WallpaperItem
import java.io.File

@Composable
fun WallpaperCard(
    item: WallpaperItem,
    aspectRatio: Float,
    isSaved: Boolean,
    isDownloaded: Boolean = false,
    downloadProgress: DownloadProgress? = null,
    onCardClick: () -> Unit,
    onToggleSave: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val candidateSources: List<Any> = remember(item.localPath, item.thumbUrl, item.previewUrl, item.downloadUrl) {
        val local = item.localPath?.let { File(it) }
        if (local != null && local.exists()) {
            listOf(local)
        } else {
            listOf(item.thumbUrl, item.previewUrl, item.downloadUrl)
                .filter { it.isNotBlank() }
                .distinct()
        }
    }

    var fallbackIndex by remember(item.id, item.thumbUrl) { mutableIntStateOf(0) }
    var retryToken by remember(item.id, item.thumbUrl) { mutableIntStateOf(0) }
    var loadFailed by remember(item.id, item.thumbUrl) { mutableStateOf(false) }

    val imageData: Any? = candidateSources.getOrNull(fallbackIndex)
    val request = remember(imageData, item.isLogo, retryToken) {
        imageData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(if (item.isLogo) 380 else 440, if (item.isLogo) 380 else 660)
                .precision(Precision.INEXACT)
                .scale(if (item.isLogo) Scale.FIT else Scale.FILL)
                .crossfade(140)
                .apply {
                    if (retryToken > 0) {
                        setParameter("retry", retryToken, memoryCacheKey = null)
                    }
                }
                .build()
        }
    }

    val cardBg = if (item.isLogo) Color.White else MaterialTheme.colorScheme.surfaceVariant
    val bottomScrim = remember {
        Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (item.isLogo) 1f else aspectRatio)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onCardClick)
            .testTag("wallpaper_card_${item.id}"),
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (request != null && !loadFailed) {
                AsyncImage(
                    model = request,
                    contentDescription = item.title,
                    contentScale = if (item.isLogo) ContentScale.Fit else ContentScale.Crop,
                    onSuccess = { loadFailed = false },
                    onError = {
                        if (fallbackIndex < candidateSources.lastIndex) {
                            fallbackIndex += 1
                        } else {
                            loadFailed = true
                        }
                    },
                    modifier = if (item.isLogo) {
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            fallbackIndex = 0
                            loadFailed = false
                            retryToken += 1
                        }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = "Image unavailable",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Minimal translucent resolution or live download % tag
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (downloadProgress != null) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f)
                } else {
                    Color.Black.copy(alpha = 0.46f)
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = if (downloadProgress != null) {
                        downloadProgress.percent?.let { "$it%" } ?: "…"
                    } else {
                        item.badgeLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // Clean compact bottom overlay with subtle actions (48dp accessible hit targets)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(bottomScrim)
                    .padding(start = 8.dp, end = 2.dp, top = 22.dp, bottom = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 4.dp)
                    )

                    IconButton(
                        onClick = onToggleSave,
                        modifier = Modifier.testTag("card_save_${item.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSaved) Color.Black.copy(alpha = 0.58f)
                                    else Color.Black.copy(alpha = 0.34f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (isSaved) "Remove from saved" else "Save wallpaper",
                                tint = if (isSaved) Color(0xFFFF5A5F) else Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDownloadClick,
                        enabled = downloadProgress == null,
                        modifier = Modifier.testTag("card_download_${item.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDownloaded && downloadProgress == null) {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f)
                                    } else {
                                        Color.Black.copy(alpha = 0.34f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                downloadProgress != null && downloadProgress.percent != null -> {
                                    CircularProgressIndicator(
                                        progress = { (downloadProgress.percent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        trackColor = Color.White.copy(alpha = 0.25f)
                                    )
                                }

                                downloadProgress != null -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 1.8.dp,
                                        color = Color.White
                                    )
                                }

                                isDownloaded -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Downloaded",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Download wallpaper",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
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

/**
 * Compact horizontal spotlight card for the Popular & Trending shelf on Home.
 */
@Composable
fun TrendingWallpaperCard(
    item: WallpaperItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var failed by remember(item.id) { mutableStateOf(false) }

    val request = remember(item.thumbUrl) {
        ImageRequest.Builder(context)
            .data(item.thumbUrl)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(320, 460)
            .precision(Precision.INEXACT)
            .scale(Scale.FILL)
            .crossfade(140)
            .build()
    }

    val scrim = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))
    }

    Surface(
        modifier = modifier
            .width(122.dp)
            .height(172.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("trending_card_${item.id}"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!failed) {
                AsyncImage(
                    model = request,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = "Unavailable",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color.Black.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                Text(
                    text = "Trending",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(scrim)
                    .padding(horizontal = 7.dp, vertical = 6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
