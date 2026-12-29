package com.example.data.local

import com.example.data.model.WallpaperItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SavedWallpaperRepository(private val dao: SavedWallpaperDao) {
    val savedItems: Flow<List<WallpaperItem>> = dao.getAllSaved().map { list ->
        list.map { it.toDomain() }
    }

    val savedIds: Flow<Set<String>> = dao.getAllSavedIds().map { it.toSet() }

    suspend fun toggleSave(item: WallpaperItem): Boolean {
        return if (dao.exists(item.id)) {
            dao.deleteById(item.id)
            false
        } else {
            dao.insert(SavedWallpaperEntity.fromDomain(item))
            true
        }
    }
}
