package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedWallpaperDao {
    @Query("SELECT * FROM saved_wallpapers ORDER BY savedAt DESC")
    fun getAllSaved(): Flow<List<SavedWallpaperEntity>>

    @Query("SELECT id FROM saved_wallpapers")
    fun getAllSavedIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedWallpaperEntity)

    @Query("DELETE FROM saved_wallpapers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM saved_wallpapers WHERE id = :id)")
    suspend fun exists(id: String): Boolean
}
