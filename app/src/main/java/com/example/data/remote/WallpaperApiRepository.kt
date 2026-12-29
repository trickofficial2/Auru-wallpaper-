package com.example.data.remote

import android.net.Uri
import android.os.Build
import android.text.Html
import com.example.data.model.AuraWallsConfig
import com.example.data.model.OrientationFilter
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

data class FetchBatchResult(
    val items: List<WallpaperItem>,
    val hasMore: Boolean
)

class WallpaperApiRepository(
    private val client: OkHttpClient
) {
    private val categoryPools: Map<WallpaperCategory, List<String>> = mapOf(
        WallpaperCategory.All to listOf(
            "mountain sunset landscape",
            "minimalist architecture sky",
            "neon night street lights",
            "ocean waves aerial cliff",
            "aurora night stars"
        ),
        WallpaperCategory.Nature to listOf(
            "mountain sunrise landscape",
            "forest waterfall mist",
            "ocean cliff sunset",
            "autumn lake reflection",
            "tropical beach aerial"
        ),
        WallpaperCategory.AMOLED to listOf(
            "aurora borealis night sky",
            "milky way galaxy dark sky",
            "night volcano lava glow",
            "bioluminescent sea night",
            "solar eclipse dark corona"
        ),
        WallpaperCategory.Cars to listOf(
            "sports car supercar",
            "classic vintage car",
            "racing car motorsport",
            "luxury coupe automobile",
            "offroad truck mountain"
        ),
        WallpaperCategory.Space to listOf(
            "nebula deep space",
            "spiral galaxy stars",
            "planet saturn jupiter",
            "astronaut earth orbit",
            "moon craters cosmos"
        ),
        WallpaperCategory.Minimal to listOf(
            "minimalist architecture lines",
            "clean desert sand dunes",
            "calm pastel ocean horizon",
            "geometric concrete facade",
            "minimal snow mountain"
        ),
        WallpaperCategory.Animals to listOf(
            "wild lion tiger portrait",
            "eagle owl wildlife bird",
            "arctic fox wolf snow",
            "ocean whale dolphin",
            "forest deer stag"
        ),
        WallpaperCategory.City to listOf(
            "city skyline night lights",
            "tokyo neon street night",
            "modern glass skyscraper",
            "city bridge river sunset",
            "aerial metropolis view"
        ),
        WallpaperCategory.Logos to listOf(
            "technology brand logo",
            "software company logo",
            "car brand emblem logo",
            "app icon vector logo",
            "minimalist geometric brand mark"
        )
    )

    private val picsumStartPage = Random.nextInt(1, 26)
    private val categoryQueryPick: Map<WallpaperCategory, String> = categoryPools.mapValues { (_, pool) ->
        pool.random()
    }

    private val logoQueryRegex = Regex("\\b(logo|logos|icon|icons|brand|emblem|badge|symbol|mark)\\b", RegexOption.IGNORE_CASE)
    private val spaceQueryRegex = Regex("\\b(space|galaxy|nebula|planet|moon|stars|cosmos)\\b", RegexOption.IGNORE_CASE)
    private val thumbSizeRegex = Regex("/\\d+px-")

    fun isLogoMode(category: WallpaperCategory, query: String): Boolean {
        return category == WallpaperCategory.Logos || logoQueryRegex.containsMatchIn(query)
    }

    suspend fun fetchWallpapers(
        category: WallpaperCategory,
        orientation: OrientationFilter,
        query: String,
        page: Int
    ): FetchBatchResult = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        val logoMode = isLogoMode(category, trimmedQuery)
        val isSpace = !logoMode && (category == WallpaperCategory.Space || spaceQueryRegex.containsMatchIn(trimmedQuery))

        val collected = mutableListOf<WallpaperItem>()
        var hasMore = false

        coroutineScope {
            when {
                trimmedQuery.isEmpty() && category == WallpaperCategory.All -> {
                    val picsumDeferred = async { runCatching { fetchPicsum(orientation, page) } }
                    val wikiDeferred = async { runCatching { fetchWikimedia("", category, orientation, page, false) } }

                    picsumDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }
                    wikiDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }
                }

                isSpace -> {
                    val nasaDeferred = async { runCatching { fetchNasa(trimmedQuery, orientation, page) } }
                    val wikiDeferred = async {
                        runCatching {
                            fetchWikimedia(
                                trimmedQuery.ifEmpty { "galaxy nebula space" },
                                category,
                                orientation,
                                page,
                                false
                            )
                        }
                    }

                    nasaDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }
                    wikiDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }
                }

                else -> {
                    val wikiDeferred = async {
                        runCatching { fetchWikimedia(trimmedQuery, category, orientation, page, logoMode) }
                    }
                    val ovDeferred = async {
                        runCatching { fetchOpenverse(trimmedQuery, category, orientation, page, logoMode) }
                    }

                    wikiDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }
                    ovDeferred.await().getOrNull()?.let {
                        collected.addAll(it.items)
                        hasMore = hasMore || it.hasMore
                    }

                    if (!logoMode && collected.size < 6 && trimmedQuery.isEmpty()) {
                        runCatching { fetchPicsum(orientation, page) }.getOrNull()?.let {
                            collected.addAll(it.items)
                            hasMore = true
                        }
                    }
                }
            }
        }

        // Fallback if everything failed on first page of default/category feed
        if (collected.isEmpty() && !logoMode && trimmedQuery.isEmpty()) {
            runCatching { fetchPicsum(orientation, page) }.getOrNull()?.let {
                collected.addAll(it.items)
                hasMore = true
            }
        }

        val shuffled = collected.shuffled()
        FetchBatchResult(items = shuffled, hasMore = hasMore && shuffled.isNotEmpty())
    }

    private fun fetchWikimedia(
        searchQuery: String,
        category: WallpaperCategory,
        orientation: OrientationFilter,
        page: Int,
        logoMode: Boolean
    ): FetchBatchResult {
        val limit = 30
        val offset = (page - 1) * limit
        val gsrQuery = if (logoMode) {
            val baseQ = searchQuery.ifEmpty { categoryQueryPick[WallpaperCategory.Logos] ?: "technology brand logo" }
            if (logoQueryRegex.containsMatchIn(baseQ)) baseQ else "$baseQ logo"
        } else {
            val baseQ = searchQuery.ifEmpty { categoryQueryPick[category] ?: category.label }
            "filetype:bitmap $baseQ"
        }

        val uri = Uri.parse(AuraWallsConfig.WIKIMEDIA_API).buildUpon()
            .appendQueryParameter("action", "query")
            .appendQueryParameter("format", "json")
            .appendQueryParameter("formatversion", "2")
            .appendQueryParameter("generator", "search")
            .appendQueryParameter("gsrnamespace", "6")
            .appendQueryParameter("gsrsearch", gsrQuery)
            .appendQueryParameter("gsrlimit", limit.toString())
            .appendQueryParameter("gsroffset", offset.toString())
            .appendQueryParameter("prop", "imageinfo")
            .appendQueryParameter("iiprop", "url|size|mime|extmetadata")
            .appendQueryParameter("iiurlwidth", if (logoMode) "640" else "520")
            .appendQueryParameter("iiextmetadatafilter", "Artist")
            .build()

        val body = executeGet(uri.toString()) ?: return FetchBatchResult(emptyList(), false)
        val root = JSONObject(body)
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: JSONArray()
        val items = mutableListOf<WallpaperItem>()

        for (i in 0 until pages.length()) {
            val p = pages.optJSONObject(i) ?: continue
            val info = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = info.optString("mime")
            val width = info.optInt("width", 0)
            val height = info.optInt("height", 0)
            val origUrl = info.optString("url")
            val thumbUrl = info.optString("thumburl")
            val sizeBytes = info.optLong("size", 0L)

            if (logoMode) {
                val allowedLogo = mime == "image/png" || mime == "image/svg+xml" || mime == "image/webp" || mime == "image/jpeg"
                if (!allowedLogo) continue
                // Skip raw SVG if no raster PNG thumbnail is available from Wikimedia
                if (mime == "image/svg+xml" && thumbUrl.isBlank()) continue
                if (mime != "image/svg+xml" && width < 180) continue
            } else {
                val allowedPhoto = mime == "image/jpeg" || mime == "image/png" || mime == "image/webp"
                if (!allowedPhoto) continue
                if (width < 800 || height < 600) continue
                if (orientation == OrientationFilter.PORTRAIT && height <= width) continue
                if (orientation == OrientationFilter.LANDSCAPE && width < height) continue
            }

            val finalThumb = thumbUrl.ifBlank { origUrl }
            if (finalThumb.isBlank()) continue

            val rawTitle = p.optString("title")
                .removePrefix("File:")
                .replace(Regex("\\.[^/.]+$"), "")
                .replace('_', ' ')
            val title = cleanLabel(rawTitle).take(64).ifBlank { if (logoMode) "Brand Logo" else "HD Wallpaper" }

            val artistHtml = info.optJSONObject("extmetadata")?.optJSONObject("Artist")?.optString("value").orEmpty()
            val author = stripHtml(artistHtml).take(38).ifBlank { "Wikimedia Contributor" }

            val previewUrl = if (thumbUrl.isNotBlank()) {
                thumbUrl.replace(thumbSizeRegex, if (logoMode) "/960px-" else "/1280px-")
            } else {
                origUrl
            }

            val downloadUrl = when {
                mime == "image/svg+xml" && thumbUrl.isNotBlank() -> thumbUrl.replace(thumbSizeRegex, "/1280px-")
                sizeBytes > 7L * 1024L * 1024L && thumbUrl.isNotBlank() -> thumbUrl.replace(thumbSizeRegex, "/1920px-")
                else -> origUrl.ifBlank { previewUrl }
            }

            items.add(
                WallpaperItem(
                    id = "wiki-${p.optLong("pageid")}",
                    title = title,
                    thumbUrl = finalThumb,
                    previewUrl = previewUrl,
                    downloadUrl = downloadUrl,
                    width = if (width > 0) width else 1000,
                    height = if (height > 0) height else 1000,
                    author = author,
                    source = "Wikimedia Commons",
                    isLogo = logoMode
                )
            )
        }

        return FetchBatchResult(items = items, hasMore = root.has("continue"))
    }

    private fun fetchPicsum(orientation: OrientationFilter, page: Int): FetchBatchResult {
        val effectivePage = ((picsumStartPage + page - 2).mod(30)) + 1
        val url = "${AuraWallsConfig.PICSUM_API}?page=$effectivePage&limit=24"
        val body = executeGet(url) ?: return FetchBatchResult(emptyList(), false)
        val arr = JSONArray(body)
        val items = mutableListOf<WallpaperItem>()

        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            if (id.isBlank()) continue
            val isPort = orientation == OrientationFilter.PORTRAIT || (orientation == OrientationFilter.ALL && i % 3 == 0)
            val w = if (isPort) 1080 else 1920
            val h = if (isPort) 1920 else 1080
            val tw = if (isPort) 420 else 640
            val th = if (isPort) 700 else 400
            val author = cleanLabel(p.optString("author")).ifBlank { "Picsum Artist" }

            items.add(
                WallpaperItem(
                    id = "picsum-$id-$w",
                    title = "Curated Photography $id",
                    thumbUrl = "https://picsum.photos/id/$id/$tw/$th",
                    previewUrl = "https://picsum.photos/id/$id/$w/$h",
                    downloadUrl = "https://picsum.photos/id/$id/$w/$h",
                    width = w,
                    height = h,
                    author = author,
                    source = "Lorem Picsum",
                    isLogo = false
                )
            )
        }

        return FetchBatchResult(items = items, hasMore = arr.length() >= 10)
    }

    private fun fetchNasa(query: String, orientation: OrientationFilter, page: Int): FetchBatchResult {
        val q = query.ifEmpty { categoryQueryPick[WallpaperCategory.Space] ?: "nebula deep space" }
        val uri = Uri.parse(AuraWallsConfig.NASA_API).buildUpon()
            .appendQueryParameter("q", q)
            .appendQueryParameter("media_type", "image")
            .appendQueryParameter("page", page.toString())
            .build()
        val body = executeGet(uri.toString()) ?: return FetchBatchResult(emptyList(), false)
        val itemsArr = JSONObject(body)
            .optJSONObject("collection")
            ?.optJSONArray("items") ?: JSONArray()

        val items = mutableListOf<WallpaperItem>()
        val maxItems = minOf(itemsArr.length(), 24)
        for (i in 0 until maxItems) {
            val entry = itemsArr.optJSONObject(i) ?: continue
            val meta = entry.optJSONArray("data")?.optJSONObject(0) ?: continue
            val links = entry.optJSONArray("links") ?: continue
            var thumbHref = ""
            for (j in 0 until links.length()) {
                val link = links.optJSONObject(j) ?: continue
                if (link.optString("render") == "image" || link.optString("rel") == "preview") {
                    thumbHref = link.optString("href")
                    break
                }
            }
            if (thumbHref.isBlank()) continue
            val preview = thumbHref.replace("~thumb.jpg", "~large.jpg")
            val isPort = orientation == OrientationFilter.PORTRAIT
            val author = cleanLabel(meta.optString("photographer").ifBlank { meta.optString("center") }).ifBlank { "NASA" }

            items.add(
                WallpaperItem(
                    id = "nasa-${meta.optString("nasa_id")}",
                    title = cleanLabel(meta.optString("title")).take(64).ifBlank { "Space Photography" },
                    thumbUrl = thumbHref,
                    previewUrl = preview,
                    downloadUrl = preview,
                    width = if (isPort) 1080 else 1920,
                    height = if (isPort) 1920 else 1080,
                    author = author,
                    source = "NASA Library",
                    isLogo = false
                )
            )
        }

        return FetchBatchResult(items = items, hasMore = itemsArr.length() >= 20)
    }

    private fun fetchOpenverse(
        query: String,
        category: WallpaperCategory,
        orientation: OrientationFilter,
        page: Int,
        logoMode: Boolean
    ): FetchBatchResult {
        val rawQ = query.ifEmpty { categoryQueryPick[category] ?: category.label }
        val q = if (logoMode && !logoQueryRegex.containsMatchIn(rawQ)) "$rawQ logo" else rawQ
        val builder = Uri.parse(AuraWallsConfig.OPENVERSE_API).buildUpon()
            .appendQueryParameter("q", q)
            .appendQueryParameter("page_size", "20")
            .appendQueryParameter("page", page.toString())

        if (!logoMode && orientation == OrientationFilter.PORTRAIT) {
            builder.appendQueryParameter("aspect_ratio", "tall")
        } else if (!logoMode && orientation == OrientationFilter.LANDSCAPE) {
            builder.appendQueryParameter("aspect_ratio", "wide")
        }

        val body = executeGet(builder.build().toString()) ?: return FetchBatchResult(emptyList(), false)
        val root = JSONObject(body)
        val results = root.optJSONArray("results") ?: JSONArray()
        val items = mutableListOf<WallpaperItem>()

        for (i in 0 until results.length()) {
            val r = results.optJSONObject(i) ?: continue
            val url = r.optString("url")
            val thumb = r.optString("thumbnail")
            if (url.isBlank() || thumb.isBlank()) continue
            if (logoMode && url.lowercase().endsWith(".svg") && thumb.isBlank()) continue

            val w = r.optInt("width", 1200).takeIf { it > 0 } ?: 1200
            val h = r.optInt("height", 900).takeIf { it > 0 } ?: 900
            items.add(
                WallpaperItem(
                    id = "ov-${r.optString("id")}",
                    title = cleanLabel(r.optString("title")).take(64).ifBlank { if (logoMode) "Brand Mark" else "HD Wallpaper" },
                    thumbUrl = thumb,
                    previewUrl = if (url.lowercase().endsWith(".svg")) thumb else url,
                    downloadUrl = if (url.lowercase().endsWith(".svg")) thumb else url,
                    width = w,
                    height = h,
                    author = cleanLabel(r.optString("creator")).ifBlank { "Openverse Creator" },
                    source = "Openverse",
                    isLogo = logoMode
                )
            )
        }

        val pageCount = root.optInt("page_count", 0)
        return FetchBatchResult(items = items, hasMore = pageCount > page)
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AuraWallsAndroid/1.0 (Native Wallpaper Gallery)")
            .header("Accept", "application/json")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body?.string()
        }
    }

    private fun cleanLabel(str: String?): String {
        if (str.isNullOrBlank()) return ""
        return str
            .replace(Regex("[.,:;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripHtml(html: String): String {
        if (html.isBlank()) return ""
        val spanned = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(html)
        }
        return cleanLabel(spanned.toString())
    }
}
