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
import com.example.data.model.AuraWallsConfig
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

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
     * Streams the wallpaper into app-private offline storage with automatic URL fallback,
     * MIME & image integrity validation, and real percentage progress.
     * Never reports success until the written file exists and passes image bounds verification.
     */
    suspend fun downloadToInternalStorage(
        item: WallpaperItem,
        onProgress: (percent: Int?, bytesRead: Long, totalBytes: Long) -> Unit
    ): ActionResult<DownloadedWallpaperEntity> = withContext(Dispatchers.IO) {
        val candidates = listOf(item.downloadUrl, item.previewUrl, item.thumbUrl)
            .map { it.trim() }
            .filter { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
            .distinct()

        if (candidates.isEmpty()) {
            return@withContext ActionResult.Failure("Invalid wallpaper URL")
        }

        var lastFailure = "Download failed. Please check your connection."
        for (candidateUrl in candidates) {
            coroutineContext.ensureActive()
            var tempFile: File? = null
            try {
                val request = Request.Builder()
                    .url(candidateUrl)
                    .header("User-Agent", AuraWallsConfig.USER_AGENT)
                    .header("Accept", "image/*,*/*;q=0.8")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastFailure = "Server error (${response.code})"
                        return@use
                    }

                    val body = response.body ?: run {
                        lastFailure = "Empty image response"
                        return@use
                    }

                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html") || contentType.contains("application/json")) {
                        lastFailure = "Source returned non-image content"
                        return@use
                    }

                    val ext = when {
                        contentType.contains("png") || candidateUrl.lowercase().contains(".png") -> "png"
                        contentType.contains("webp") || candidateUrl.lowercase().contains(".webp") -> "webp"
                        else -> "jpg"
                    }
                    val mime = when (ext) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }

                    val safeId = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val targetFile = File(internalDownloadsDir, "px_${safeId}.$ext")
                    val tmp = File(internalDownloadsDir, "px_${safeId}.$ext.part")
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
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesRead += read

                                val now = System.currentTimeMillis()
                                if (totalBytes > 0) {
                                    val pct = ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                    if (pct != lastReportedPercent && (now - lastEmitTime >= 60 || pct >= 99)) {
                                        lastReportedPercent = pct
                                        lastEmitTime = now
                                        onProgress(pct, bytesRead, totalBytes)
                                    }
                                } else if (now - lastEmitTime >= 140) {
                                    lastEmitTime = now
                                    onProgress(null, bytesRead, -1L)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!tmp.exists() || tmp.length() < 512L) {
                        tmp.delete()
                        lastFailure = "Downloaded file was incomplete"
                        return@use
                    }

                    // Validate real image header bounds before committing as downloaded
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(tmp.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        tmp.delete()
                        lastFailure = "Invalid image data received"
                        return@use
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
                        width = bounds.outWidth.takeIf { it > 0 } ?: item.width,
                        height = bounds.outHeight.takeIf { it > 0 } ?: item.height,
                        author = item.author,
                        source = item.source,
                        isLogo = item.isLogo,
                        fileSizeBytes = targetFile.length(),
                        savedToGallery = false,
                        downloadedAt = System.currentTimeMillis(),
                        remoteUrl = candidateUrl
                    )
                    return@withContext ActionResult.Success(entity, "Download complete")
                }
            } catch (ce: CancellationException) {
                tempFile?.delete()
                throw ce
            } catch (_: Throwable) {
                tempFile?.delete()
                lastFailure = "Download failed. Check your connection."
            }
        }
        ActionResult.Failure(lastFailure)
    }

    /**
     * Copies a verified offline wallpaper into the device Gallery (Pictures/Pixelle Wallpaper).
     * Cleans up partial MediaStore entries on failure and only reports success after final commit.
     */
    suspend fun saveOfflineToGallery(downloaded: DownloadedWallpaper): ActionResult<Unit> =
        withContext(Dispatchers.IO) {
            val sourceFile = File(downloaded.localPath)
            if (!sourceFile.exists() || sourceFile.length() < 512L) {
                return@withContext ActionResult.Failure("Downloaded file not found. Download again.")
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
                .ifBlank { "pixelle" }
            val uniqueSuffix = System.currentTimeMillis() % 10000
            val fileName = "${slug}-${downloaded.width}x${downloaded.height}-$uniqueSuffix.$ext"

            var insertedUri: Uri? = null
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, downloaded.mimeType)
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Pixelle Wallpaper"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext ActionResult.Failure("Could not create Gallery file")
                    insertedUri = uri

                    var copiedBytes = 0L
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            copiedBytes = input.copyTo(out)
                        }
                        out.flush()
                    } ?: run {
                        resolver.delete(uri, null, null)
                        return@withContext ActionResult.Failure("Could not write to Gallery")
                    }

                    if (copiedBytes <= 0L) {
                        resolver.delete(uri, null, null)
                        return@withContext ActionResult.Failure("Gallery copy was empty")
                    }

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    insertedUri = null
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "Pixelle Wallpaper"
                    )
                    if (!dir.exists() && !dir.mkdirs()) {
                        return@withContext ActionResult.Failure("Could not access Pictures folder")
                    }
                    val dest = File(dir, fileName)
                    sourceFile.copyTo(dest, overwrite = true)
                    if (!dest.exists() || dest.length() <= 0L) {
                        return@withContext ActionResult.Failure("Could not save image to Gallery")
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(dest.absolutePath),
                        arrayOf(downloaded.mimeType),
                        null
                    )
                }

                ActionResult.Success(Unit, "Saved to Gallery")
            } catch (ce: CancellationException) {
                insertedUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
                throw ce
            } catch (_: Throwable) {
                insertedUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
                ActionResult.Failure("Failed to save to Gallery")
            }
        }

    /**
     * Applies wallpaper to Home, Lock, or Both screens safely off the main thread.
     * Uses local offline copy when available, with URL fallback and OOM-safe decoding.
     */
    suspend fun applyAsWallpaper(
        item: WallpaperItem,
        target: WallpaperTarget,
        overrideLocalPath: String? = null
    ): ActionResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val localFilePath = overrideLocalPath ?: item.localPath
            val localFile = localFilePath?.let { File(it) }

            val bytes: ByteArray = if (localFile != null && localFile.exists() && localFile.length() > 512L) {
                localFile.readBytes()
            } else {
                val candidates = listOf(item.downloadUrl, item.previewUrl, item.thumbUrl)
                    .map { it.trim() }
                    .filter { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
                    .distinct()

                var fetched: ByteArray? = null
                for (url in candidates) {
                    coroutineContext.ensureActive()
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", AuraWallsConfig.USER_AGENT)
                        .build()

                    val candidateBytes = runCatching {
                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) return@use null
                            val ct = response.header("Content-Type").orEmpty().lowercase()
                            if (ct.contains("text/html") || ct.contains("application/json")) return@use null
                            response.body?.bytes()
                        }
                    }.getOrNull()

                    if (candidateBytes != null && candidateBytes.size > 512) {
                        fetched = candidateBytes
                        break
                    }
                }
                fetched ?: return@withContext ActionResult.Failure("Could not load wallpaper image")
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
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }

            ActionResult.Success(Unit, "Wallpaper set on ${target.label}")
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            ActionResult.Failure("Failed to set wallpaper")
        }
    }

    fun shareWallpaper(item: WallpaperItem) {
        val shareText = if (item.downloadUrl.startsWith("http")) {
            "${item.title}\n${item.downloadUrl}"
        } else {
            item.title
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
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
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }

        val argbOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, argbOpts)
        } catch (_: OutOfMemoryError) {
            val safeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample * 2
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, safeOpts) }.getOrNull()
        }
    }
}
