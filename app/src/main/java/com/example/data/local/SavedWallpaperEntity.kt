package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.WallpaperItem

@Entity(tableName = "saved_wallpapers")
data class SavedWallpaperEntity(
    @PrimaryKey val id: String,
    val title: String,
    val thumbUrl: String,
    val previewUrl: String,
    val downloadUrl: String,
    val width: Int,
    val height: Int,
    val author: String,
    val source: String,
    val isLogo: Boolean,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): WallpaperItem = WallpaperItem(
        id = id,
        title = title,
        thumbUrl = thumbUrl,
        previewUrl = previewUrl,
        downloadUrl = downloadUrl,
        width = width,
        height = height,
        author = author,
        source = source,
        isLogo = isLogo
    )

    companion object {
        fun fromDomain(item: WallpaperItem): SavedWallpaperEntity = SavedWallpaperEntity(
            id = item.id,
            title = item.title,
            thumbUrl = item.thumbUrl,
            previewUrl = item.previewUrl,
            downloadUrl = item.downloadUrl,
            width = item.width,
            height = item.height,
            author = item.author,
            source = item.source,
            isLogo = item.isLogo
        )
    }
}
