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
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class FetchBatchResult(
    val items: List<WallpaperItem>,
    val hasMore: Boolean
)

data class WallpaperQueryRequest(
    val category: WallpaperCategory,
    val orientation: OrientationFilter,
    val query: String,
    val page: Int,
    val launchCycle: Int,
    val logoMode: Boolean,
    val resolvedQuery: String
)

/**
 * Extensible provider interface. Register new public or private wallpaper APIs
 * by implementing this interface and adding them to WallpaperApiRepository.providers.
 */
interface WallpaperSourceProvider {
    val sourceId: String
    fun supports(request: WallpaperQueryRequest): Boolean
    fun fetch(request: WallpaperQueryRequest): FetchBatchResult
}

private object CategoryRegistry {
    val pools: Map<WallpaperCategory, List<String>> = mapOf(
        WallpaperCategory.All to listOf(
            "scenic mountain sunset wallpaper",
            "ocean cliff waves aerial",
            "aurora borealis night sky",
            "dramatic alpine peaks sunrise",
            "neon rain night street",
            "desert dunes golden hour"
        ),
        WallpaperCategory.Trending to listOf(
            "epic mountain sunrise",
            "cyberpunk neon night city",
            "aurora night stars reflection",
            "bioluminescent ocean waves",
            "volcano lava glow night",
            "dolomites peaks clouds"
        ),
        WallpaperCategory.Nature to listOf(
            "mountain sunrise landscape",
            "forest waterfall mist",
            "autumn lake reflection",
            "tropical beach aerial",
            "emerald pine forest fog"
        ),
        WallpaperCategory.Abstract to listOf(
            "abstract colorful fluid art",
            "geometric abstract light waves",
            "prism rainbow glass refraction",
            "modern abstract painting texture",
            "light trails long exposure"
        ),
        WallpaperCategory.AMOLED to listOf(
            "milky way dark night sky",
            "aurora borealis dark",
            "solar eclipse black sky",
            "night volcano dark lava",
            "dark minimal shadow architecture"
        ),
        WallpaperCategory.Minimal to listOf(
            "minimalist architecture sky",
            "clean desert sand dune",
            "calm pastel ocean horizon",
            "minimal snow peak",
            "geometric concrete light shadow"
        ),
        WallpaperCategory.Aesthetic to listOf(
            "pastel sunset clouds aesthetic",
            "pink cherry blossom spring",
            "warm golden hour window",
            "dreamy lavender field sunset",
            "coastal pastel sunset"
        ),
        WallpaperCategory.Architecture to listOf(
            "modern glass skyscraper facade",
            "spiral staircase architecture",
            "minimalist brutalist building",
            "grand cathedral ceiling symmetry",
            "suspension bridge fog architecture"
        ),
        WallpaperCategory.Animals to listOf(
            "wild tiger lion portrait",
            "arctic wolf fox snow",
            "owl eagle bird flight",
            "ocean whale dolphin jump",
            "forest deer stag mist"
        ),
        WallpaperCategory.Technology to listOf(
            "circuit board macro hardware",
            "server room fiber optic light",
            "microchip processor dark",
            "modern robotics futuristic lab",
            "satellite telescope space tech"
        ),
        WallpaperCategory.Vehicles to listOf(
            "sports supercar mountain road",
            "classic vintage coupe car",
            "racing motorsport track",
            "motorcycle highway sunset",
            "fighter jet aviation sky"
        ),
        WallpaperCategory.Landscape to listOf(
            "panoramic canyon sunset",
            "iceland glacier waterfall",
            "swiss alps valley lake",
            "scottish highlands mist",
            "patagonia mountain range"
        ),
        WallpaperCategory.Space to listOf(
            "nebula deep space telescope",
            "spiral galaxy stars cosmos",
            "planet saturn rings space",
            "earth orbit sunrise astronaut",
            "moon craters telescope"
        ),
        WallpaperCategory.City to listOf(
            "city skyline night lights",
            "tokyo neon street night",
            "manhattan skyline sunset",
            "paris night bridge river",
            "aerial metropolis twilight"
        ),
        WallpaperCategory.Logos to listOf(
            "technology brand logo",
            "software company logo",
            "car brand emblem logo",
            "app icon vector logo",
            "minimalist geometric brand mark"
        )
    )

    fun pickQuery(category: WallpaperCategory, launchCycle: Int, page: Int): String {
        val pool = pools[category] ?: pools.getValue(WallpaperCategory.All)
        val idx = (launchCycle + (page - 1) / 2).mod(pool.size)
        return pool[idx]
    }
}

class WallpaperApiRepository(
    private val client: OkHttpClient,
    private val cacheDir: File? = null
) {
    private val logoQueryRegex = Regex("\\b(logo|logos|icon|icons|brand|emblem|badge|symbol|mark)\\b", RegexOption.IGNORE_CASE)
    private val spaceQueryRegex = Regex("\\b(space|galaxy|nebula|planet|moon|stars|cosmos|earth)\\b", RegexOption.IGNORE_CASE)
    private val thumbSizeRegex = Regex("/\\d+px-")

    private val seenKeysCache: LinkedHashSet<String> by lazy { loadSeenKeys() }
    private val seenLock = Any()

    // Modular provider registry — easily extend with additional APIs later
    private val providers: List<WallpaperSourceProvider> = listOf(
        PicsumProvider(),
        WikimediaProvider(),
        OpenverseProvider(),
        NasaProvider()
    )

    private val cacheFile: File?
        get() = cacheDir?.let { File(it, FEED_CACHE_FILE_NAME) }

    private val seenFile: File?
        get() = cacheDir?.let { File(it, SEEN_KEYS_FILE_NAME) }

    fun isLogoMode(category: WallpaperCategory, query: String): Boolean {
        return category == WallpaperCategory.Logos || logoQueryRegex.containsMatchIn(query)
    }

    /**
     * Loads previously cached real wallpapers only as a fast safety net for offline/slow cold starts.
     */
    suspend fun loadCachedDefaultFeed(): List<WallpaperItem> = withContext(Dispatchers.IO) {
        val file = cacheFile ?: return@withContext emptyList()
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val raw = file.readText()
            if (raw.isBlank()) return@runCatching emptyList()
            val arr = JSONArray(raw)
            val restored = ArrayList<WallpaperItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val thumb = normalizeHttpsUrl(obj.optString("thumbUrl")) ?: continue
                val preview = normalizeHttpsUrl(obj.optString("previewUrl")) ?: thumb
                val download = normalizeHttpsUrl(obj.optString("downloadUrl")) ?: preview
                if (id.isBlank()) continue
                restored.add(
                    WallpaperItem(
                        id = id,
                        title = obj.optString("title").ifBlank { "HD Wallpaper" },
                        thumbUrl = thumb,
                        previewUrl = preview,
                        downloadUrl = download,
                        width = obj.optInt("width", 1080).takeIf { it > 0 } ?: 1080,
                        height = obj.optInt("height", 1920).takeIf { it > 0 } ?: 1920,
                        author = obj.optString("author").ifBlank { "Contributor" },
                        source = obj.optString("source").ifBlank { "Archive" },
                        isLogo = obj.optBoolean("isLogo", false),
                        isTrending = obj.optBoolean("isTrending", false),
                        categoryTag = obj.optString("categoryTag")
                    )
                )
            }
            restored
        }.getOrDefault(emptyList())
    }

    private fun saveCachedDefaultFeed(items: List<WallpaperItem>) {
        val file = cacheFile ?: return
        if (items.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            for (item in items.take(MAX_CACHED_ITEMS)) {
                if (!item.thumbUrl.startsWith("https://")) continue
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("thumbUrl", item.thumbUrl)
                        put("previewUrl", item.previewUrl)
                        put("downloadUrl", item.downloadUrl)
                        put("width", item.width)
                        put("height", item.height)
                        put("author", item.author)
                        put("source", item.source)
                        put("isLogo", item.isLogo)
                        put("isTrending", item.isTrending)
                        put("categoryTag", item.categoryTag)
                    }
                )
            }
            if (arr.length() == 0) return
            val tmp = File(file.parentFile, "$FEED_CACHE_FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun loadSeenKeys(): LinkedHashSet<String> {
        val set = LinkedHashSet<String>()
        val file = seenFile ?: return set
        if (!file.exists()) return set
        runCatching {
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val key = arr.optString(i)
                if (key.isNotBlank()) set.add(key)
            }
        }
        return set
    }

    private fun recordSeenKeys(items: List<WallpaperItem>) {
        val file = seenFile ?: return
        if (items.isEmpty()) return
        runCatching {
            val snapshot: List<String>
            synchronized(seenLock) {
                for (item in items) {
                    seenKeysCache.remove(item.id)
                    seenKeysCache.add(item.id)
                    seenKeysCache.remove(item.canonicalKey)
                    seenKeysCache.add(item.canonicalKey)
                }
                while (seenKeysCache.size > MAX_SEEN_KEYS) {
                    val iter = seenKeysCache.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
                snapshot = seenKeysCache.toList()
            }
            val arr = JSONArray()
            snapshot.forEach { arr.put(it) }
            val tmp = File(file.parentFile, "$SEEN_KEYS_FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun isPreviouslySeen(item: WallpaperItem): Boolean {
        synchronized(seenLock) {
            return item.id in seenKeysCache || item.canonicalKey in seenKeysCache
        }
    }

    /**
     * Fetches fresh, deduplicated wallpapers across registered providers with
     * percentage progress reporting and smart unseen-item prioritization.
     */
    suspend fun fetchWallpapers(
        category: WallpaperCategory,
        orientation: OrientationFilter,
        query: String,
        page: Int,
        launchCycle: Int,
        sessionExcludeKeys: Set<String> = emptySet(),
        onProgress: (Int) -> Unit = {}
    ): FetchBatchResult = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        val logoMode = isLogoMode(category, trimmedQuery)
        val resolvedQuery = trimmedQuery.ifEmpty {
            CategoryRegistry.pickQuery(category, launchCycle, page)
        }
        val request = WallpaperQueryRequest(
            category = category,
            orientation = orientation,
            query = trimmedQuery,
            page = page,
            launchCycle = launchCycle,
            logoMode = logoMode,
            resolvedQuery = resolvedQuery
        )

        val activeProviders = providers.filter { it.supports(request) }
        val totalSources = activeProviders.size.coerceAtLeast(1)
        val completedSources = AtomicInteger(0)
        onProgress(12)

        val collected = ConcurrentLinkedQueue<WallpaperItem>()
        val hasMoreFlag = AtomicBoolean(false)

        withTimeoutOrNull(OVERALL_BATCH_TIMEOUT_MS) {
            supervisorScope {
                activeProviders.map { provider ->
                    async {
                        val res = withTimeoutOrNull(SOURCE_TIMEOUT_MS) {
                            runCatching { provider.fetch(request) }.getOrNull()
                        }
                        if (res != null && res.items.isNotEmpty()) {
                            collected.addAll(res.items)
                            if (res.hasMore) hasMoreFlag.set(true)
                        }
                        val done = completedSources.incrementAndGet()
                        val pct = 12 + ((done * 74) / totalSources)
                        onProgress(pct.coerceIn(15, 88))
                    }
                }.awaitAll()
            }
        }

        // Emergency fallback if primary batch returned too few items
        if (!logoMode && collected.size < 8 && trimmedQuery.isEmpty()) {
            onProgress(90)
            withTimeoutOrNull(FALLBACK_TIMEOUT_MS) {
                supervisorScope {
                    val picsumFallback = async {
                        runCatching {
                            PicsumProvider().fetch(
                                request.copy(page = ((launchCycle + page + 3).mod(28)) + 1)
                            )
                        }.getOrNull()
                    }
                    val nasaFallback = async {
                        runCatching {
                            NasaProvider().fetch(
                                request.copy(resolvedQuery = "earth mountain space")
                            )
                        }.getOrNull()
                    }
                    picsumFallback.await()?.let {
                        collected.addAll(it.items)
                        if (it.hasMore) hasMoreFlag.set(true)
                    }
                    if (collected.size < 6) {
                        nasaFallback.await()?.let {
                            collected.addAll(it.items)
                            if (it.hasMore) hasMoreFlag.set(true)
                        }
                    } else {
                        nasaFallback.cancel()
                    }
                }
            }
        }

        // Deduplicate by BOTH item.id and canonical URL, excluding session duplicates
        val seenIdsLocal = HashSet<String>()
        val seenUrlsLocal = HashSet<String>()
        val freshUnseen = ArrayList<WallpaperItem>()
        val seenFallback = ArrayList<WallpaperItem>()

        for (item in collected) {
            if (!item.thumbUrl.startsWith("https://")) continue
            if (item.id in sessionExcludeKeys || item.canonicalKey in sessionExcludeKeys) continue
            if (!seenIdsLocal.add(item.id) || !seenUrlsLocal.add(item.canonicalKey)) continue

            if (!isPreviouslySeen(item)) {
                freshUnseen.add(item)
            } else {
                seenFallback.add(item)
            }
        }

        // Prioritize unseen wallpapers from across launches; fall back only if exhausted
        val ordered = if (freshUnseen.size >= 8) {
            interleaveBySource(freshUnseen)
        } else {
            interleaveBySource(freshUnseen) + interleaveBySource(seenFallback)
        }

        // Persist seen keys and update offline safety-net cache
        if (ordered.isNotEmpty() && trimmedQuery.isEmpty() && category == WallpaperCategory.All && page == 1) {
            saveCachedDefaultFeed(ordered)
        }
        if (ordered.isNotEmpty()) {
            recordSeenKeys(ordered.take(36))
        }

        onProgress(100)

        FetchBatchResult(
            items = ordered,
            hasMore = hasMoreFlag.get() || ordered.size >= 10
        )
    }

    /**
     * Fetches dedicated Popular & Trending spotlight items for the top carousel of Home.
     */
    suspend fun fetchTrendingSpotlight(
        orientation: OrientationFilter,
        launchCycle: Int
    ): List<WallpaperItem> = withContext(Dispatchers.IO) {
        val req = WallpaperQueryRequest(
            category = WallpaperCategory.Trending,
            orientation = orientation,
            query = "",
            page = (launchCycle.mod(4)) + 1,
            launchCycle = launchCycle,
            logoMode = false,
            resolvedQuery = CategoryRegistry.pickQuery(WallpaperCategory.Trending, launchCycle + 2, 1)
        )
        val collected = ConcurrentLinkedQueue<WallpaperItem>()
        withTimeoutOrNull(7_000L) {
            supervisorScope {
                val p1 = async {
                    runCatching { PicsumProvider().fetch(req.copy(page = ((launchCycle * 3 + 2).mod(28)) + 1)) }.getOrNull()
                }
                val p2 = async {
                    runCatching { OpenverseProvider().fetch(req) }.getOrNull()
                }
                p1.await()?.items?.take(8)?.let { collected.addAll(it) }
                p2.await()?.items?.take(8)?.let { collected.addAll(it) }
            }
        }
        val seen = HashSet<String>()
        collected.asSequence()
            .filter { it.thumbUrl.startsWith("https://") && seen.add(it.canonicalKey) }
            .map { it.copy(isTrending = true) }
            .take(10)
            .toList()
    }

    /**
     * Round-robin interleaving across API sources so the feed feels diverse and never clustered.
     */
    private fun interleaveBySource(items: List<WallpaperItem>): List<WallpaperItem> {
        if (items.size <= 2) return items
        val grouped = items.groupBy { it.source }.values.map { it.shuffled().toMutableList() }
        val result = ArrayList<WallpaperItem>(items.size)
        var added: Boolean
        do {
            added = false
            for (list in grouped) {
                if (list.isNotEmpty()) {
                    result.add(list.removeAt(0))
                    added = true
                }
            }
        } while (added)
        return result
    }

    private inner class PicsumProvider : WallpaperSourceProvider {
        override val sourceId: String = "picsum"

        override fun supports(request: WallpaperQueryRequest): Boolean {
            if (request.logoMode || request.query.isNotBlank()) return false
            return request.category in setOf(
                WallpaperCategory.All,
                WallpaperCategory.Trending,
                WallpaperCategory.Nature,
                WallpaperCategory.Landscape,
                WallpaperCategory.Minimal,
                WallpaperCategory.Aesthetic,
                WallpaperCategory.Architecture
            )
        }

        override fun fetch(request: WallpaperQueryRequest): FetchBatchResult {
            // Rotate across pages 1..30 using launchCycle so every reopen shows new photography
            val rotatedPage = ((request.launchCycle * 2 + request.page - 1).mod(30)) + 1
            val url = "${AuraWallsConfig.PICSUM_API}?page=$rotatedPage&limit=28"
            val body = executeGet(url) ?: return FetchBatchResult(emptyList(), false)
            val arr = JSONArray(body)
            val items = ArrayList<WallpaperItem>(arr.length())

            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val id = p.optString("id")
                if (id.isBlank()) continue
                val isPort = request.orientation == OrientationFilter.PORTRAIT ||
                    (request.orientation == OrientationFilter.ALL && i % 3 != 0)
                val w = if (isPort) 1080 else 1920
                val h = if (isPort) 1920 else 1080
                val tw = if (isPort) 420 else 640
                val th = if (isPort) 700 else 400
                val author = cleanLabel(p.optString("author")).ifBlank { "Picsum Artist" }
                items.add(
                    WallpaperItem(
                        id = "picsum-$id-$w",
                        title = "Editorial Frame #$id",
                        thumbUrl = "https://picsum.photos/id/$id/$tw/$th",
                        previewUrl = "https://picsum.photos/id/$id/$w/$h",
                        downloadUrl = "https://picsum.photos/id/$id/$w/$h",
                        width = w,
                        height = h,
                        author = author,
                        source = "Lorem Picsum",
                        isTrending = request.category == WallpaperCategory.Trending || i < 4,
                        categoryTag = request.category.label
                    )
                )
            }
            return FetchBatchResult(items = items, hasMore = arr.length() >= 10)
        }
    }

    private inner class WikimediaProvider : WallpaperSourceProvider {
        override val sourceId: String = "wikimedia"

        override fun supports(request: WallpaperQueryRequest): Boolean = true

        override fun fetch(request: WallpaperQueryRequest): FetchBatchResult {
            val limit = 26
            val cycleOffset = if (request.query.isBlank()) (request.launchCycle % 3) * 15 else 0
            val offset = cycleOffset + ((request.page - 1) * limit)
            val gsrQuery = if (request.logoMode) {
                if (logoQueryRegex.containsMatchIn(request.resolvedQuery)) {
                    request.resolvedQuery
                } else {
                    "${request.resolvedQuery} logo"
                }
            } else {
                "filetype:bitmap ${request.resolvedQuery}"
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
                .appendQueryParameter("iiurlwidth", if (request.logoMode) "640" else "520")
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
                val origUrl = normalizeHttpsUrl(info.optString("url")).orEmpty()
                val thumbUrl = normalizeHttpsUrl(info.optString("thumburl")).orEmpty()
                val sizeBytes = info.optLong("size", 0L)

                if (request.logoMode) {
                    val allowedLogo = mime == "image/png" || mime == "image/svg+xml" || mime == "image/webp" || mime == "image/jpeg"
                    if (!allowedLogo) continue
                    if (mime == "image/svg+xml" && thumbUrl.isBlank()) continue
                    if (mime != "image/svg+xml" && width < 180) continue
                } else {
                    val allowedPhoto = mime == "image/jpeg" || mime == "image/png" || mime == "image/webp"
                    if (!allowedPhoto) continue
                    if (width < 800 || height < 600) continue
                    if (request.orientation == OrientationFilter.PORTRAIT && height <= width) continue
                    if (request.orientation == OrientationFilter.LANDSCAPE && width < height) continue
                }

                val finalThumb = thumbUrl.ifBlank { origUrl }
                if (finalThumb.isBlank()) continue

                val rawTitle = p.optString("title")
                    .removePrefix("File:")
                    .replace(Regex("\\.[^/.]+$"), "")
                    .replace('_', ' ')
                val title = cleanLabel(rawTitle).take(54).ifBlank { if (request.logoMode) "Brand Logo" else "HD Wallpaper" }

                val artistHtml = info.optJSONObject("extmetadata")?.optJSONObject("Artist")?.optString("value").orEmpty()
                val author = stripHtml(artistHtml).take(34).ifBlank { "Wikimedia" }

                val previewUrl = if (thumbUrl.isNotBlank()) {
                    thumbUrl.replace(thumbSizeRegex, if (request.logoMode) "/960px-" else "/1280px-")
                } else {
                    origUrl
                }

                val downloadUrl = when {
                    mime == "image/svg+xml" && thumbUrl.isNotBlank() -> thumbUrl.replace(thumbSizeRegex, "/1280px-")
                    sizeBytes > 6L * 1024L * 1024L && thumbUrl.isNotBlank() -> thumbUrl.replace(thumbSizeRegex, "/1920px-")
                    else -> origUrl.ifBlank { previewUrl }
                }

                items.add(
                    WallpaperItem(
                        id = "wiki-${p.optLong("pageid")}",
                        title = title,
                        thumbUrl = finalThumb,
                        previewUrl = previewUrl,
                        downloadUrl = downloadUrl,
                        width = if (width > 0) width else 1080,
                        height = if (height > 0) height else 1080,
                        author = author,
                        source = "Wikimedia Commons",
                        isLogo = request.logoMode,
                        isTrending = request.category == WallpaperCategory.Trending,
                        categoryTag = request.category.label
                    )
                )
            }
            return FetchBatchResult(items = items, hasMore = root.has("continue"))
        }
    }

    private inner class OpenverseProvider : WallpaperSourceProvider {
        override val sourceId: String = "openverse"

        override fun supports(request: WallpaperQueryRequest): Boolean = true

        override fun fetch(request: WallpaperQueryRequest): FetchBatchResult {
            val q = if (request.logoMode && !logoQueryRegex.containsMatchIn(request.resolvedQuery)) {
                "${request.resolvedQuery} logo"
            } else {
                request.resolvedQuery
            }
            val effectivePage = if (request.query.isBlank()) {
                ((request.launchCycle + request.page - 1).mod(8)) + 1
            } else {
                request.page
            }

            val builder = Uri.parse(AuraWallsConfig.OPENVERSE_API).buildUpon()
                .appendQueryParameter("q", q)
                .appendQueryParameter("page_size", "22")
                .appendQueryParameter("page", effectivePage.toString())

            if (!request.logoMode && request.orientation == OrientationFilter.PORTRAIT) {
                builder.appendQueryParameter("aspect_ratio", "tall")
            } else if (!request.logoMode && request.orientation == OrientationFilter.LANDSCAPE) {
                builder.appendQueryParameter("aspect_ratio", "wide")
            }

            val body = executeGet(builder.build().toString()) ?: return FetchBatchResult(emptyList(), false)
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: JSONArray()
            val items = mutableListOf<WallpaperItem>()

            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val url = normalizeHttpsUrl(r.optString("url")).orEmpty()
                val thumb = normalizeHttpsUrl(r.optString("thumbnail")).orEmpty()
                if (url.isBlank() && thumb.isBlank()) continue
                val finalThumb = thumb.ifBlank { url }
                if (request.logoMode && url.lowercase().endsWith(".svg") && thumb.isBlank()) continue

                val w = r.optInt("width", 1200).takeIf { it > 0 } ?: 1200
                val h = r.optInt("height", 900).takeIf { it > 0 } ?: 900
                val safePreview = if (url.isBlank() || url.lowercase().endsWith(".svg")) finalThumb else url

                items.add(
                    WallpaperItem(
                        id = "ov-${r.optString("id")}",
                        title = cleanLabel(r.optString("title")).take(54).ifBlank { if (request.logoMode) "Brand Mark" else "HD Wallpaper" },
                        thumbUrl = finalThumb,
                        previewUrl = safePreview,
                        downloadUrl = safePreview,
                        width = w,
                        height = h,
                        author = cleanLabel(r.optString("creator")).take(34).ifBlank { "Openverse" },
                        source = "Openverse",
                        isLogo = request.logoMode,
                        isTrending = request.category == WallpaperCategory.Trending || i < 3,
                        categoryTag = request.category.label
                    )
                )
            }
            val pageCount = root.optInt("page_count", 0)
            return FetchBatchResult(items = items, hasMore = pageCount > effectivePage)
        }
    }

    private inner class NasaProvider : WallpaperSourceProvider {
        override val sourceId: String = "nasa"

        override fun supports(request: WallpaperQueryRequest): Boolean {
            if (request.logoMode) return false
            return request.category in setOf(
                WallpaperCategory.Space,
                WallpaperCategory.AMOLED,
                WallpaperCategory.All,
                WallpaperCategory.Trending
            ) || spaceQueryRegex.containsMatchIn(request.query)
        }

        override fun fetch(request: WallpaperQueryRequest): FetchBatchResult {
            val q = if (request.category == WallpaperCategory.Space || spaceQueryRegex.containsMatchIn(request.query)) {
                request.resolvedQuery
            } else {
                "earth night aurora nebula"
            }
            val effectivePage = ((request.launchCycle + request.page - 1).mod(6)) + 1
            val uri = Uri.parse(AuraWallsConfig.NASA_API).buildUpon()
                .appendQueryParameter("q", q)
                .appendQueryParameter("media_type", "image")
                .appendQueryParameter("page", effectivePage.toString())
                .build()
            val body = executeGet(uri.toString()) ?: return FetchBatchResult(emptyList(), false)
            val itemsArr = JSONObject(body)
                .optJSONObject("collection")
                ?.optJSONArray("items") ?: JSONArray()

            val items = mutableListOf<WallpaperItem>()
            val maxItems = minOf(itemsArr.length(), 18)
            for (i in 0 until maxItems) {
                val entry = itemsArr.optJSONObject(i) ?: continue
                val meta = entry.optJSONArray("data")?.optJSONObject(0) ?: continue
                val links = entry.optJSONArray("links") ?: continue
                var thumbHref = ""
                for (j in 0 until links.length()) {
                    val link = links.optJSONObject(j) ?: continue
                    if (link.optString("render") == "image" || link.optString("rel") == "preview") {
                        thumbHref = normalizeHttpsUrl(link.optString("href")).orEmpty()
                        if (thumbHref.isNotBlank()) break
                    }
                }
                if (thumbHref.isBlank()) continue
                val preview = thumbHref.replace("~thumb.jpg", "~large.jpg")
                val isPort = request.orientation == OrientationFilter.PORTRAIT
                val author = cleanLabel(meta.optString("photographer").ifBlank { meta.optString("center") }).ifBlank { "NASA" }

                items.add(
                    WallpaperItem(
                        id = "nasa-${meta.optString("nasa_id")}",
                        title = cleanLabel(meta.optString("title")).take(54).ifBlank { "Deep Space" },
                        thumbUrl = thumbHref,
                        previewUrl = preview,
                        downloadUrl = preview,
                        width = if (isPort) 1080 else 1920,
                        height = if (isPort) 1920 else 1080,
                        author = author,
                        source = "NASA Library",
                        isTrending = request.category == WallpaperCategory.Space || i < 2,
                        categoryTag = request.category.label
                    )
                )
            }
            return FetchBatchResult(items = items, hasMore = itemsArr.length() >= 18)
        }
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", AuraWallsConfig.USER_AGENT)
            .header("Accept", "application/json")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body?.string()
        }
    }

    private fun normalizeHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val upgraded = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://${trimmed.substring(7)}"
        } else {
            trimmed
        }
        return if (upgraded.startsWith("https://", ignoreCase = true)) upgraded else null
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

    companion object {
        private const val FEED_CACHE_FILE_NAME = "feed_cache.json"
        private const val SEEN_KEYS_FILE_NAME = "seen_wallpapers.json"
        private const val MAX_CACHED_ITEMS = 60
        private const val MAX_SEEN_KEYS = 600
        private const val SOURCE_TIMEOUT_MS = 7_500L
        private const val OVERALL_BATCH_TIMEOUT_MS = 12_000L
        private const val FALLBACK_TIMEOUT_MS = 6_500L
    }
}
