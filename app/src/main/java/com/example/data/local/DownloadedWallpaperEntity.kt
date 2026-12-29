package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.DownloadedWallpaper

@Entity(tableName = "downloaded_wallpapers")
data class DownloadedWallpaperEntity(
    @PrimaryKey val id: String,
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
    fun toDomain(): DownloadedWallpaper = DownloadedWallpaper(
        id = id,
        title = title,
        localPath = localPath,
        mimeType = mimeType,
        width = width,
        height = height,
        author = author,
        source = source,
        isLogo = isLogo,
        fileSizeBytes = fileSizeBytes,
        savedToGallery = savedToGallery,
        downloadedAt = downloadedAt,
        remoteUrl = remoteUrl
    )
}
