package com.example.data.remote

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.DownloadedWallpaperEntity
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed class ActionResult<out T> {
    data class Success<T>(val value: T, val message: String) : ActionResult<T>()
    data class Failure(val message: String) : ActionResult<Nothing>()
}

class WallpaperActions(
    private val context: Context,
    private val client: OkHttpClient
) {
    private val internalDownloadsDir: File by lazy {
        File(context.filesDir, "downloads").apply { if (!exists()) mkdirs() }
    }

    /**
     * Streams the wallpaper into the app's private offline downloads folder
     * while emitting live progress percentages (0..100 or null when unknown).
     */
    suspend fun downloadToInternalStorage(
        item: WallpaperItem,
        onProgress: (percent: Int?, bytesRead: Long, totalBytes: Long) -> Unit
    ): ActionResult<DownloadedWallpaperEntity> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        runCatching {
            val request = Request.Builder()
                .url(item.downloadUrl)
                .header("User-Agent", "AuraWallsAndroid/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ActionResult.Failure("Download failed (${response.code})")
                }

                val body = response.body
                    ?: return@withContext ActionResult.Failure("Empty image response")

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val ext = when {
                    contentType.contains("png") || item.downloadUrl.lowercase().contains(".png") -> "png"
                    contentType.contains("webp") || item.downloadUrl.lowercase().contains(".webp") -> "webp"
                    else -> "jpg"
                }
                val mime = when (ext) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }

                val safeId = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val targetFile = File(internalDownloadsDir, "aw_${safeId}.$ext")
                val tmp = File(internalDownloadsDir, "aw_${safeId}.$ext.part")
                tempFile = tmp

                val totalBytes = body.contentLength()
                var bytesRead = 0L
                var lastReportedPercent = -1
                var lastEmitTime = 0L

                onProgress(if (totalBytes > 0) 0 else null, 0L, totalBytes)

                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesRead += read

                            val now = System.currentTimeMillis()
                            if (totalBytes > 0) {
                                val pct = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReportedPercent && (now - lastEmitTime >= 80 || pct == 100)) {
                                    lastReportedPercent = pct
                                    lastEmitTime = now
                                    onProgress(pct, bytesRead, totalBytes)
                                }
                            } else if (now - lastEmitTime >= 150) {
                                lastEmitTime = now
                                onProgress(null, bytesRead, -1L)
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmp.renameTo(targetFile)) {
                    tmp.copyTo(targetFile, overwrite = true)
                    tmp.delete()
                }
                tempFile = null

                onProgress(100, bytesRead, bytesRead)

                val entity = DownloadedWallpaperEntity(
                    id = item.id,
                    title = item.title,
                    localPath = targetFile.absolutePath,
                    mimeType = mime,
                    width = item.width,
                    height = item.height,
                    author = item.author,
                    source = item.source,
                    isLogo = item.isLogo,
                    fileSizeBytes = targetFile.length(),
                    savedToGallery = false,
                    downloadedAt = System.currentTimeMillis(),
                    remoteUrl = item.downloadUrl
                )
                ActionResult.Success(entity, "Downloaded for offline use")
            }
        }.getOrElse {
            tempFile?.delete()
            ActionResult.Failure("Download failed. Check your connection.")
        }
    }

    /**
     * Copies an offline downloaded wallpaper straight into the device's Gallery
     * (Pictures/AuraWalls) with zero broad permissions on Android 10+.
     */
    suspend fun saveOfflineToGallery(downloaded: DownloadedWallpaper): ActionResult<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sourceFile = File(downloaded.localPath)
                if (!sourceFile.exists()) {
                    return@withContext ActionResult.Failure("Offline file missing")
                }

                val ext = when {
                    downloaded.mimeType.contains("png") -> "png"
                    downloaded.mimeType.contains("webp") -> "webp"
                    else -> "jpg"
                }
                val slug = downloaded.title
                    .lowercase()
                    .replace(Regex("[^a-z0-9]+"), "-")
                    .trim('-')
                    .take(36)
                    .ifBlank { "aurawalls" }
                val fileName = "${slug}-${downloaded.width}x${downloaded.height}.$ext"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, downloaded.mimeType)
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/AuraWalls"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext ActionResult.Failure("Could not save to Gallery")

                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    } ?: return@withContext ActionResult.Failure("Could not write Gallery file")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "AuraWalls"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    val dest = File(dir, fileName)
                    sourceFile.copyTo(dest, overwrite = true)
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(dest.absolutePath),
                        arrayOf(downloaded.mimeType),
                        null
                    )
                }

                ActionResult.Success(Unit, "Saved to Gallery (Pictures/AuraWalls)")
            }.getOrElse {
                ActionResult.Failure("Could not save to Gallery")
            }
        }

    /**
     * Applies wallpaper to Home, Lock, or Both screens.
     * Reads directly from local offline storage if available (works 100% offline!).
     */
    suspend fun applyAsWallpaper(
        item: WallpaperItem,
        target: WallpaperTarget,
        overrideLocalPath: String? = null
    ): ActionResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val localFilePath = overrideLocalPath ?: item.localPath
            val localFile = localFilePath?.let { File(it) }

            val bytes = if (localFile != null && localFile.exists()) {
                localFile.readBytes()
            } else {
                val request = Request.Builder()
                    .url(item.downloadUrl)
                    .header("User-Agent", "AuraWallsAndroid/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ActionResult.Failure("Could not fetch image (${response.code})")
                    }
                    response.body?.bytes()
                        ?: return@withContext ActionResult.Failure("Empty image data")
                }
            }

            val bitmap = decodeSampledBitmap(bytes, maxDim = 2560)
                ?: return@withContext ActionResult.Failure("Unsupported image format")

            try {
                val manager = WallpaperManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val flags = when (target) {
                        WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                        WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    }
                    manager.setBitmap(bitmap, null, true, flags)
                } else {
                    manager.setBitmap(bitmap)
                }
            } finally {
                bitmap.recycle()
            }

            ActionResult.Success(Unit, "Applied to ${target.label}")
        }.getOrElse {
            ActionResult.Failure("Failed to apply wallpaper")
        }
    }

    fun shareWallpaper(item: WallpaperItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.downloadUrl}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share Wallpaper").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
