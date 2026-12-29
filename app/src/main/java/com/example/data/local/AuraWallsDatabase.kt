package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SavedWallpaperEntity::class,
        DownloadedWallpaperEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AuraWallsDatabase : RoomDatabase() {
    abstract fun savedWallpaperDao(): SavedWallpaperDao
    abstract fun downloadedWallpaperDao(): DownloadedWallpaperDao

    companion object {
        @Volatile
        private var instance: AuraWallsDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_wallpapers` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `author` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `isLogo` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `savedToGallery` INTEGER NOT NULL,
                        `downloadedAt` INTEGER NOT NULL,
                        `remoteUrl` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AuraWallsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuraWallsDatabase::class.java,
                    "aurawalls_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
