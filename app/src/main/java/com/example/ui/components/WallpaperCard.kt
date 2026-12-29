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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
    val imageData: Any = remember(item.localPath, item.thumbUrl) {
        val local = item.localPath?.let { File(it) }
        if (local != null && local.exists()) local else item.thumbUrl
    }

    val request = remember(imageData, item.isLogo) {
        ImageRequest.Builder(context)
            .data(imageData)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(if (item.isLogo) 420 else 480, if (item.isLogo) 420 else 720)
            .precision(Precision.INEXACT)
            .scale(if (item.isLogo) Scale.FIT else Scale.FILL)
            .crossfade(160)
            .build()
    }

    val cardBg = if (item.isLogo) Color.White else MaterialTheme.colorScheme.surfaceVariant
    val badgeBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    val scrimBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.68f)
            )
        )
    }
    val isDownloading = downloadProgress != null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (item.isLogo) 1f else aspectRatio)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onCardClick)
            .testTag("wallpaper_card_${item.id}"),
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 2.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = request,
                contentDescription = item.title,
                contentScale = if (item.isLogo) ContentScale.Fit else ContentScale.Crop,
                modifier = if (item.isLogo) {
                    Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                } else {
                    Modifier.fillMaxSize()
                }
            )

            // Resolution / Type Badge
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = if (isDownloading && downloadProgress?.percent != null) {
                        "${downloadProgress.percent}%"
                    } else {
                        item.badgeLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDownloading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bottom subtle title + dimensions bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(scrimBrush)
                    .padding(start = 10.dp, end = 6.dp, top = 26.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.dimensionsText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.size(2.dp))

                    // Quick 48dp accessible action buttons
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSave,
                            modifier = Modifier.testTag("card_save_${item.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSaved) MaterialTheme.colorScheme.tertiaryContainer
                                        else Color.White.copy(alpha = 0.92f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (isSaved) "Remove from saved" else "Save wallpaper",
                                    tint = if (isSaved) MaterialTheme.colorScheme.tertiary else Color(0xFF111827),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onDownloadClick,
                            enabled = !isDownloading,
                            modifier = Modifier.testTag("card_download_${item.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isDownloaded && !isDownloading) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.92f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    isDownloading && downloadProgress?.percent != null -> {
                                        CircularProgressIndicator(
                                            progress = { (downloadProgress.percent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.4.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        )
                                    }

                                    isDownloading -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    isDownloaded -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Downloaded offline",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    else -> {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Download offline",
                                            tint = Color(0xFF111827),
                                            modifier = Modifier.size(18.dp)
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
}
