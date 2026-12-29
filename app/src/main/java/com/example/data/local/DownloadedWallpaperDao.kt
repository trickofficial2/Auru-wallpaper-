package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadedWallpaperDao {
    @Query("SELECT * FROM downloaded_wallpapers ORDER BY downloadedAt DESC")
    fun getAllDownloaded(): Flow<List<DownloadedWallpaperEntity>>

    @Query("SELECT id FROM downloaded_wallpapers")
    fun getAllDownloadedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadedWallpaperEntity)

    @Query("UPDATE downloaded_wallpapers SET savedToGallery = :saved WHERE id = :id")
    suspend fun updateSavedToGallery(id: String, saved: Boolean)

    @Query("DELETE FROM downloaded_wallpapers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM downloaded_wallpapers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadedWallpaperEntity?
}
