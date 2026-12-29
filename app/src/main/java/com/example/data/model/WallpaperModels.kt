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
    val isLogo: Boolean,
    val localPath: String? = null
) {
    val isPortrait: Boolean get() = height > width
    val badgeLabel: String
        get() = when {
            isLogo -> "Logo"
            width >= 3800 || height >= 3800 -> "4K"
            height > width -> "Mobile"
            else -> "HD"
        }
    val dimensionsText: String get() = "$width × $height"
    val orientationLabel: String
        get() = when {
            isLogo -> "Brand Logo"
            height > width -> "Mobile Portrait"
            else -> "Desktop Landscape"
        }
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
    val percent: Int?, // null = indeterminate when Content-Length is missing
    val bytesRead: Long,
    val totalBytes: Long
)

enum class WallpaperCategory(val label: String) {
    All("All"),
    Nature("Nature"),
    AMOLED("AMOLED"),
    Cars("Cars"),
    Space("Space"),
    Minimal("Minimal"),
    Animals("Animals"),
    City("City"),
    Logos("Logos")
}

enum class OrientationFilter(val label: String, val key: String) {
    ALL("All", "all"),
    PORTRAIT("Mobile", "portrait"),
    LANDSCAPE("Desktop", "landscape")
}

enum class AppTab(val label: String) {
    EXPLORE("Explore"),
    SAVED("Saved"),
    DOWNLOADS("Downloads"),
    MORE("More")
}

enum class WallpaperTarget(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home & Lock Screen")
}

object AuraWallsConfig {
    const val WIKIMEDIA_API = "https://commons.wikimedia.org/w/api.php"
    const val PICSUM_API = "https://picsum.photos/v2/list"
    const val NASA_API = "https://images-api.nasa.gov/search"
    const val OPENVERSE_API = "https://api.openverse.org/v1/images/"

    // Google AdMob Configuration (NO App Open or Exit ads)
    const val ADMOB_BANNER_UNIT_ID = "ca-app-pub-7444191709708584/5744979758"
    const val ADMOB_INTERSTITIAL_UNIT_ID = "ca-app-pub-7444191709708584/4236251104"

    // Background Ad Frequency Rules
    const val DOWNLOADS_PER_AD = 5
    const val FREE_FAVORITES_BEFORE_AD = 10
    const val BANNER_INTERVAL_ITEMS = 32
    const val GLOBAL_CLICKS_PER_AD = 40

    // Official Community & More Apps Links
    const val COMMUNITY_URL = "https://t.me/UniOrbit"
    const val MORE_APPS_URL = "https://trickappstor.blogspot.com/?m=1"
}
