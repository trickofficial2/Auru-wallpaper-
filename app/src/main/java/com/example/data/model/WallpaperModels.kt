package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class WallpaperItem(
    val id: String,
    val title: String,
    val thumbUrl: String,
    val previewUrl: String,
    val downloadUrl: String,
    val width: Int,
    val height: Int,
    val author: String,
    val source: String,
    val isLogo: Boolean = false,
    val isTrending: Boolean = false,
    val categoryTag: String = "",
    val localPath: String? = null
) {
    val isPortrait: Boolean get() = height > width
    val badgeLabel: String
        get() = when {
            isLogo -> "Logo"
            width >= 3800 || height >= 3800 -> "4K"
            width >= 1920 || height >= 1920 -> "FHD"
            height > width -> "Mobile"
            else -> "HD"
        }
    val dimensionsText: String get() = "$width × $height"
    val orientationLabel: String
        get() = when {
            isLogo -> "Logo"
            height > width -> "Portrait"
            else -> "Landscape"
        }

    /** Canonical deduplication key used across API providers, cache, and infinite scroll. */
    val canonicalKey: String
        get() = thumbUrl.substringBefore('?').trim().lowercase()
}

@Immutable
data class DownloadedWallpaper(
    val id: String,
    val title: String,
    val localPath: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val author: String,
    val source: String,
    val isLogo: Boolean,
    val fileSizeBytes: Long,
    val savedToGallery: Boolean,
    val downloadedAt: Long,
    val remoteUrl: String
) {
    fun toWallpaperItem(): WallpaperItem = WallpaperItem(
        id = id,
        title = title,
        thumbUrl = localPath,
        previewUrl = localPath,
        downloadUrl = remoteUrl,
        width = width,
        height = height,
        author = author,
        source = source,
        isLogo = isLogo,
        localPath = localPath
    )

    val formattedSize: String
        get() = when {
            fileSizeBytes >= 1024L * 1024L -> String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))
            fileSizeBytes >= 1024L -> "${fileSizeBytes / 1024L} KB"
            else -> "$fileSizeBytes B"
        }
}

@Immutable
data class DownloadProgress(
    val itemId: String,
    val title: String,
    val thumbUrl: String,
    val percent: Int?,
    val bytesRead: Long,
    val totalBytes: Long
)

/**
 * Flat feed entry model ensuring consistent ad insertion after every 5 wallpapers
 * (6th visual position, 12th, 18th, ...) seamlessly across pagination boundaries.
 */
@Immutable
sealed interface FeedEntry {
    val stableKey: String

    data class WallpaperEntry(
        val item: WallpaperItem,
        val wallpaperIndex: Int
    ) : FeedEntry {
        override val stableKey: String = "wp_${item.id}"
    }

    data class AdSlotEntry(
        val slotIndex: Int
    ) : FeedEntry {
        override val stableKey: String = "feed_ad_slot_$slotIndex"
    }
}

/**
 * Rich, extensible wallpaper categories matching user spec.
 * Each category carries curated query pools consumed by registered WallpaperSourceProviders.
 */
enum class WallpaperCategory(val label: String) {
    All("All"),
    Trending("Trending"),
    Nature("Nature"),
    Abstract("Abstract"),
    AMOLED("AMOLED"),
    Minimal("Minimal"),
    Aesthetic("Aesthetic"),
    Architecture("Architecture"),
    Animals("Animals"),
    Technology("Technology"),
    Vehicles("Vehicles"),
    Landscape("Landscape"),
    Space("Space"),
    City("City"),
    Logos("Logos")
}

enum class OrientationFilter(val label: String, val key: String) {
    ALL("All", "all"),
    PORTRAIT("Mobile", "portrait"),
    LANDSCAPE("Desktop", "landscape")
}

enum class AppTab(val label: String) {
    HOME("Home"),
    SAVED("Saved"),
    DOWNLOAD("Download")
}

enum class WallpaperTarget(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home & Lock Screen")
}

object AuraWallsConfig {
    const val APP_NAME = "Pixelle Wallpaper"
    const val APP_VERSION = "2.0"

    const val WIKIMEDIA_API = "https://commons.wikimedia.org/w/api.php"
    const val PICSUM_API = "https://picsum.photos/v2/list"
    const val NASA_API = "https://images-api.nasa.gov/search"
    const val OPENVERSE_API = "https://api.openverse.org/v1/images/"

    // Google AdMob Configuration (preserved verbatim — NO App Open or Exit ads)
    const val ADMOB_BANNER_UNIT_ID = "ca-app-pub-7444191709708584/5744979758"
    const val ADMOB_INTERSTITIAL_UNIT_ID = "ca-app-pub-7444191709708584/4236251104"

    // Ad frequency rules
    const val DOWNLOADS_PER_AD = 5
    const val FREE_FAVORITES_BEFORE_AD = 10
    const val AD_AFTER_EVERY_N_WALLPAPERS = 5 // 6th position in feed across pagination
    const val GLOBAL_CLICKS_PER_AD = 40

    // Official Community & More Apps Links (preserved in Settings sheet)
    const val COMMUNITY_URL = "https://t.me/UniOrbit"
    const val MORE_APPS_URL = "https://trickappstor.blogspot.com/?m=1"

    // Descriptive User-Agent compliant with Wikimedia Commons policy
    const val USER_AGENT = "PixelleWallpaperAndroid/2.0 (https://t.me/UniOrbit; Pixelle Wallpaper)"
}
