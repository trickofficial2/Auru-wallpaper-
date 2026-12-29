package com.example.data.local

import com.example.data.model.DownloadedWallpaper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

class DownloadedWallpaperRepository(
    private val dao: DownloadedWallpaperDao
) {
    val downloadedItems: Flow<List<DownloadedWallpaper>> = dao.getAllDownloaded().map { list ->
        list.map { it.toDomain() }
    }

    val downloadedIds: Flow<Set<String>> = dao.getAllDownloadedIds().map { it.toSet() }

    suspend fun saveRecord(entity: DownloadedWallpaperEntity) {
        dao.insert(entity)
    }

    suspend fun markSavedToGallery(id: String, saved: Boolean) {
        dao.updateSavedToGallery(id, saved)
    }

    suspend fun getById(id: String): DownloadedWallpaper? {
        return dao.getById(id)?.toDomain()
    }

    suspend fun deleteItem(id: String) {
        val existing = dao.getById(id)
        if (existing != null) {
            runCatching { File(existing.localPath).delete() }
        }
        dao.deleteById(id)
    }
}
