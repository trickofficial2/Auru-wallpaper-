package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.ads.AdMobManager
import com.example.data.local.AuraWallsDatabase
import com.example.data.local.DownloadedWallpaperRepository
import com.example.data.local.SavedWallpaperRepository
import com.example.data.local.ThemePreferences
import com.example.data.remote.WallpaperActions
import com.example.data.remote.WallpaperApiRepository
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(private val app: Application) {
    val okHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(12, 2, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val imageHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "AuraWallsAndroid/1.0")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val database: AuraWallsDatabase by lazy {
        AuraWallsDatabase.getInstance(app)
    }

    val savedRepository: SavedWallpaperRepository by lazy {
        SavedWallpaperRepository(database.savedWallpaperDao())
    }

    val downloadedRepository: DownloadedWallpaperRepository by lazy {
        DownloadedWallpaperRepository(database.downloadedWallpaperDao())
    }

    val apiRepository: WallpaperApiRepository by lazy {
        WallpaperApiRepository(okHttpClient)
    }

    val wallpaperActions: WallpaperActions by lazy {
        WallpaperActions(app.applicationContext, okHttpClient)
    }

    val themePreferences: ThemePreferences by lazy {
        ThemePreferences(app.applicationContext)
    }

    fun buildImageLoader(): ImageLoader = ImageLoader.Builder(app)
        .okHttpClient(imageHttpClient)
        .memoryCache {
            MemoryCache.Builder(app)
                .maxSizePercent(0.25)
                .strongReferencesEnabled(true)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(app.cacheDir.resolve("aurawalls_image_cache"))
                .maxSizeBytes(150L * 1024L * 1024L)
                .build()
        }
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .respectCacheHeaders(false)
        .allowHardware(true)
        .allowRgb565(true)
        .crossfade(180)
        .build()
}

class AuraWallsApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AdMobManager.initialize(this)
    }

    override fun newImageLoader(): ImageLoader = container.buildImageLoader()
}
