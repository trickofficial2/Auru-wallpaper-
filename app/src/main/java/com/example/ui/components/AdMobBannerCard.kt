package com.example.ui.components

import android.content.Context
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.AuraWallsConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.delay

/**
 * Single persistent top-anchored AdMob Banner shared across Home, Saved, Download, AND Preview.
 * Kept alive in the root layout so tab switching or opening a wallpaper preview NEVER destroys,
 * reloads, or hides the banner container.
 */
@Composable
fun PersistentTopAdBanner(
    modifier: Modifier = Modifier,
    adUnitId: String = AuraWallsConfig.ADMOB_BANNER_UNIT_ID
) {
    val context = LocalContext.current
    var adLoaded by remember { mutableStateOf(false) }
    var adFailed by remember { mutableStateOf(false) }
    var retryCount by remember { mutableIntStateOf(0) }

    val adView: AdView? = remember(adUnitId) {
        createSafeAdView(
            context = context,
            adUnitId = adUnitId,
            adSize = AdSize.BANNER,
            onLoaded = {
                adLoaded = true
                adFailed = false
            },
            onFailed = {
                adLoaded = false
                adFailed = true
            }
        )
    }

    DisposableEffect(adView) {
        onDispose {
            runCatching { adView?.destroy() }
        }
    }

    // Automatic delayed retry once if initial load fails (e.g., slow cold-start network)
    LaunchedEffect(adFailed, retryCount) {
        if (adFailed && retryCount < 2 && adView != null) {
            delay(12_000L)
            retryCount += 1
            adFailed = false
            runCatching { adView.loadAd(AdRequest.Builder().build()) }
        }
    }

    if (adView == null || (adFailed && !adLoaded)) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("persistent_top_ad_banner"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (adLoaded) 2.dp else 0.dp),
            factory = { adView }
        )
        if (adLoaded) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

/**
 * In-feed sponsored AdMob slot inserted strictly after every 5 wallpapers
 * (positions 6, 12, 18, ...) seamlessly across pagination pages.
 */
@Composable
fun InFeedAdSlotCard(
    slotIndex: Int,
    modifier: Modifier = Modifier,
    adUnitId: String = AuraWallsConfig.ADMOB_BANNER_UNIT_ID
) {
    val context = LocalContext.current
    var adLoaded by remember(slotIndex) { mutableStateOf(false) }
    var adFailed by remember(slotIndex) { mutableStateOf(false) }

    if (adFailed && !adLoaded) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("infeed_ad_slot_$slotIndex"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (adLoaded) BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (adLoaded) 6.dp else 0.dp, horizontal = if (adLoaded) 6.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (adLoaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sponsored",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "AD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    createSafeAdView(
                        context = ctx,
                        adUnitId = adUnitId,
                        adSize = AdSize.LARGE_BANNER,
                        onLoaded = {
                            adLoaded = true
                            adFailed = false
                        },
                        onFailed = {
                            adFailed = true
                        }
                    ) ?: View(ctx)
                },
                onRelease = { view ->
                    runCatching {
                        if (view is AdView) view.destroy()
                    }
                }
            )
        }
    }
}

private fun createSafeAdView(
    context: Context,
    adUnitId: String,
    adSize: AdSize,
    onLoaded: () -> Unit,
    onFailed: () -> Unit
): AdView? = runCatching {
    AdView(context).apply {
        setAdSize(adSize)
        this.adUnitId = adUnitId
        adListener = object : AdListener() {
            override fun onAdLoaded() = onLoaded()
            override fun onAdFailedToLoad(error: LoadAdError) = onFailed()
        }
        loadAd(AdRequest.Builder().build())
    }
}.getOrElse {
    onFailed()
    null
}

@Composable
fun ExternalLinkCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTagName),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
