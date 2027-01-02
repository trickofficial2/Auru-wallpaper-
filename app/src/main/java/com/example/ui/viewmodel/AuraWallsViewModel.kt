package com.example.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.AppContainer
import com.example.data.local.DownloadedWallpaperRepository
import com.example.data.local.SavedWallpaperRepository
import com.example.data.local.ThemePreferences
import com.example.data.model.AppTab
import com.example.data.model.AuraWallsConfig
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.FeedEntry
import com.example.data.model.OrientationFilter
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import com.example.data.remote.ActionResult
import com.example.data.remote.WallpaperActions
import com.example.data.remote.WallpaperApiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

@Immutable
data class AuraWallsUiState(
    val activeTab: AppTab = AppTab.HOME,
    val query: String = "",
    val searchInput: String = "",
    val isSearchVisible: Boolean = false,
    val category: WallpaperCategory = WallpaperCategory.All,
    val orientation: OrientationFilter = OrientationFilter.ALL,
    val trendingItems: List<WallpaperItem> = emptyList(),
    val wallpapers: List<WallpaperItem> = emptyList(),
    val feedEntries: List<FeedEntry> = emptyList(),
    val isLoadingInitial: Boolean = true,
    val loadingPercent: Int = 0,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val page: Int = 1,
    val previewItems: List<WallpaperItem> = emptyList(),
    val previewIndex: Int? = null,
    val activeDownloads: Map<String, DownloadProgress> = emptyMap(),
    val savingToGalleryIds: Set<String> = emptySet(),
    val applyingWallpaperId: String? = null,
    val isRefreshing: Boolean = false
) {
    val headingText: String
        get() = when {
            query.isNotBlank() -> "Results for \"$query\""
            category == WallpaperCategory.All -> "Discover"
            else -> category.label
        }
}

class AuraWallsViewModel(
    private val appContext: Context,
    private val imageLoader: ImageLoader,
    private val apiRepository: WallpaperApiRepository,
    private val savedRepository: SavedWallpaperRepository,
    private val downloadedRepository: DownloadedWallpaperRepository,
    private val actions: WallpaperActions,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuraWallsUiState())
    val uiState: StateFlow<AuraWallsUiState> = _uiState.asStateFlow()

    val savedItems: StateFlow<List<WallpaperItem>> = savedRepository.savedItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedIds: StateFlow<Set<String>> = savedRepository.savedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadedItems: StateFlow<List<DownloadedWallpaper>> = downloadedRepository.downloadedItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedIds: StateFlow<Set<String>> = downloadedRepository.downloadedIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val darkThemePreference: StateFlow<Boolean?> = themePreferences.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Real Toast notifications emitted strictly AFTER operation completion or failure
    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val toastEvents = _toastEvents.asSharedFlow()

    private val _showInterstitialEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val showInterstitialEvents = _showInterstitialEvents.asSharedFlow()

    private val sessionSeenKeys = HashSet<String>()
    private var launchCycle: Int = 1
    private var fetchJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            // Advance launch cycle so every cold start pulls fresh API pages & query pools
            launchCycle = themePreferences.incrementAndGetLaunchCycle()

            // Start fresh live fetch immediately; keep cache only as fast safety net if slow
            val cached = apiRepository.loadCachedDefaultFeed()
            if (cached.isNotEmpty()) {
                val safeFeed = buildFeedEntries(cached)
                _uiState.update {
                    it.copy(
                        wallpapers = cached,
                        feedEntries = safeFeed,
                        isLoadingInitial = false,
                        isRefreshing = true,
                        loadingPercent = 15,
                        errorMessage = null
                    )
                }
                prefetchThumbnails(cached.take(10))
                // Refresh with brand-new unseen content right away
                loadFeed(isAppend = false, fromRefresh = true, isColdStart = false, replaceWithFresh = true)
            } else {
                loadFeed(isAppend = false, fromRefresh = false, isColdStart = true)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleSearchBar(visible: Boolean) {
        _uiState.update { it.copy(isSearchVisible = visible) }
        if (!visible && _uiState.value.query.isNotEmpty()) {
            clearSearch()
        }
    }

    fun onSearchInputChange(text: String) {
        _uiState.update { it.copy(searchInput = text) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(420)
            val trimmed = text.trim()
            if (trimmed != _uiState.value.query || _uiState.value.activeTab != AppTab.HOME) {
                _uiState.update { it.copy(query = trimmed, activeTab = AppTab.HOME) }
                loadFeed(isAppend = false)
            }
        }
    }

    fun submitSearch() {
        searchDebounceJob?.cancel()
        val trimmed = _uiState.value.searchInput.trim()
        _uiState.update { it.copy(query = trimmed, activeTab = AppTab.HOME) }
        loadFeed(isAppend = false)
    }

    fun clearSearch() {
        searchDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                searchInput = "",
                query = "",
                activeTab = AppTab.HOME
            )
        }
        loadFeed(isAppend = false)
    }

    fun selectCategory(category: WallpaperCategory) {
        searchDebounceJob?.cancel()
        if (_uiState.value.category == category && _uiState.value.query.isEmpty() && _uiState.value.wallpapers.isNotEmpty()) {
            return
        }
        _uiState.update {
            it.copy(
                category = category,
                searchInput = "",
                query = "",
                isSearchVisible = false,
                activeTab = AppTab.HOME
            )
        }
        loadFeed(isAppend = false)
    }

    fun selectOrientation(orientation: OrientationFilter) {
        if (_uiState.value.orientation == orientation) return
        _uiState.update { it.copy(orientation = orientation, activeTab = AppTab.HOME) }
        loadFeed(isAppend = false)
    }

    fun resetFilters() {
        searchDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                category = WallpaperCategory.All,
                orientation = OrientationFilter.ALL,
                searchInput = "",
                query = "",
                isSearchVisible = false,
                activeTab = AppTab.HOME
            )
        }
        loadFeed(isAppend = false)
    }

    fun refreshFeed() {
        launchCycle = (launchCycle + 1).mod(10_000)
        loadFeed(isAppend = false, fromRefresh = true, replaceWithFresh = true)
    }

    fun retryFeed() {
        launchCycle = (launchCycle + 1).mod(10_000)
        loadFeed(isAppend = false, fromRefresh = false, isColdStart = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return
        if (current.wallpapers.isEmpty()) return
        loadFeed(isAppend = true)
    }

    private fun loadFeed(
        isAppend: Boolean,
        fromRefresh: Boolean = false,
        isColdStart: Boolean = false,
        replaceWithFresh: Boolean = false
    ) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val current = _uiState.value
            val targetPage = if (isAppend) current.page + 1 else 1
            val keepExisting = fromRefresh && current.wallpapers.isNotEmpty()
            val showTrending = !isAppend && current.category == WallpaperCategory.All && current.query.isBlank()

            if (!isAppend) {
                if (!keepExisting || replaceWithFresh) {
                    sessionSeenKeys.clear()
                }
                _uiState.update {
                    it.copy(
                        isLoadingInitial = !keepExisting,
                        isRefreshing = keepExisting,
                        isLoadingMore = false,
                        loadingPercent = 5,
                        errorMessage = null,
                        page = if (keepExisting) it.page else 1,
                        wallpapers = if (keepExisting) it.wallpapers else emptyList(),
                        feedEntries = if (keepExisting) it.feedEntries else emptyList(),
                        trendingItems = if (showTrending) it.trendingItems else emptyList()
                    )
                }
            } else {
                _uiState.update { it.copy(isLoadingMore = true) }
            }

            try {
                // Load Popular & Trending spotlight concurrently for top of All feed
                val trendingDeferred = if (showTrending) {
                    async {
                        runCatching {
                            apiRepository.fetchTrendingSpotlight(current.orientation, launchCycle)
                        }.getOrDefault(emptyList())
                    }
                } else {
                    null
                }

                val excludeSnapshot = if (isAppend) sessionSeenKeys.toSet() else emptySet()

                var result = apiRepository.fetchWallpapers(
                    category = current.category,
                    orientation = current.orientation,
                    query = current.query,
                    page = targetPage,
                    launchCycle = launchCycle,
                    sessionExcludeKeys = excludeSnapshot,
                    onProgress = { pct ->
                        if (!isAppend) {
                            _uiState.update { it.copy(loadingPercent = pct) }
                        }
                    }
                )

                // Quick automatic retry once on fresh cold-start failure/empty response
                if (!isAppend && isColdStart && result.items.isEmpty()) {
                    _uiState.update { it.copy(loadingPercent = 25) }
                    delay(1000)
                    result = apiRepository.fetchWallpapers(
                        category = current.category,
                        orientation = current.orientation,
                        query = current.query,
                        page = targetPage,
                        launchCycle = launchCycle + 1,
                        onProgress = { pct ->
                            _uiState.update { it.copy(loadingPercent = pct) }
                        }
                    )
                }

                val freshTrending = trendingDeferred?.await().orEmpty()
                val trendingCanonical = freshTrending.mapTo(HashSet()) { it.canonicalKey }

                val uniqueFresh = ArrayList<WallpaperItem>(result.items.size)
                if (!isAppend) {
                    val freshKeys = HashSet<String>(result.items.size + trendingCanonical.size)
                    freshKeys.addAll(trendingCanonical)
                    for (item in result.items) {
                        if (freshKeys.add(item.canonicalKey) && freshKeys.add(item.id)) {
                            uniqueFresh.add(item)
                        }
                    }
                    if (uniqueFresh.isNotEmpty()) {
                        sessionSeenKeys.clear()
                        sessionSeenKeys.addAll(freshKeys)
                    }
                } else {
                    for (item in result.items) {
                        if (sessionSeenKeys.add(item.canonicalKey) && sessionSeenKeys.add(item.id)) {
                            uniqueFresh.add(item)
                        }
                    }
                }

                if (!isAppend && keepExisting && uniqueFresh.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            loadingPercent = 100
                        )
                    }
                    if (fromRefresh && !isColdStart && !replaceWithFresh) {
                        _toastEvents.tryEmit("Already showing latest wallpapers")
                    }
                    return@launch
                }

                val combined = if (isAppend) {
                    current.wallpapers + uniqueFresh
                } else {
                    uniqueFresh
                }
                val entries = buildFeedEntries(combined)

                _uiState.update {
                    it.copy(
                        trendingItems = if (showTrending && freshTrending.isNotEmpty()) freshTrending else it.trendingItems,
                        wallpapers = combined,
                        feedEntries = entries,
                        page = targetPage,
                        hasMore = result.hasMore && uniqueFresh.isNotEmpty(),
                        isLoadingInitial = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        loadingPercent = 100,
                        errorMessage = if (combined.isEmpty()) {
                            if (current.query.isNotBlank() || current.category != WallpaperCategory.All) {
                                "No wallpapers found. Try another search or category."
                            } else {
                                "Could not load wallpapers. Check your internet and tap Retry."
                            }
                        } else {
                            null
                        }
                    )
                }

                // Warm upcoming thumbnails asynchronously so scrolling is instant
                prefetchThumbnails(freshTrending.take(6) + uniqueFresh.take(12))
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (!isAppend) {
                    if (keepExisting) {
                        _uiState.update {
                            it.copy(
                                isLoadingInitial = false,
                                isLoadingMore = false,
                                isRefreshing = false,
                                loadingPercent = 100
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoadingInitial = false,
                                isLoadingMore = false,
                                isRefreshing = false,
                                loadingPercent = 0,
                                errorMessage = "Unable to connect right now. Check your internet and tap Retry."
                            )
                        }
                    }
                } else {
                    _uiState.update { it.copy(isLoadingMore = false) }
                    _toastEvents.tryEmit("Could not load more wallpapers")
                }
            }
        }
    }

    /**
     * Builds the unified feed list placing an ad slot strictly after every 5 wallpapers
     * (i.e. positions 6, 12, 18, 24, ...) seamlessly across infinite pagination pages.
     */
    private fun buildFeedEntries(wallpapers: List<WallpaperItem>): List<FeedEntry> {
        val interval = AuraWallsConfig.AD_AFTER_EVERY_N_WALLPAPERS
        val result = ArrayList<FeedEntry>(wallpapers.size + (wallpapers.size / interval))
        var adSlotCounter = 0
        wallpapers.forEachIndexed { idx, item ->
            result.add(FeedEntry.WallpaperEntry(item = item, wallpaperIndex = idx))
            if ((idx + 1) % interval == 0) {
                result.add(FeedEntry.AdSlotEntry(slotIndex = adSlotCounter))
                adSlotCounter++
            }
        }
        return result
    }

    private fun prefetchThumbnails(items: List<WallpaperItem>) {
        if (items.isEmpty()) return
        items.forEach { item ->
            if (item.thumbUrl.startsWith("https://")) {
                val request = ImageRequest.Builder(appContext)
                    .data(item.thumbUrl)
                    .size(480, 680)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                imageLoader.enqueue(request)
            }
        }
    }

    fun toggleSave(item: WallpaperItem) {
        viewModelScope.launch {
            val saved = savedRepository.toggleSave(item)
            if (saved) {
                val shouldShowAd = themePreferences.recordFavoriteAddAndShouldShowAd()
                _toastEvents.tryEmit("Saved to Favorites")
                if (shouldShowAd) {
                    _showInterstitialEvents.tryEmit(Unit)
                }
            } else {
                _toastEvents.tryEmit("Removed from Saved")
            }
        }
    }

    fun openPreview(items: List<WallpaperItem>, index: Int) {
        if (items.isEmpty() || index !in items.indices) return
        _uiState.update {
            it.copy(previewItems = items, previewIndex = index)
        }
    }

    fun updatePreviewIndex(index: Int) {
        val list = _uiState.value.previewItems
        if (index in list.indices) {
            _uiState.update { it.copy(previewIndex = index) }
        }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewIndex = null) }
    }

    fun downloadWallpaper(item: WallpaperItem) {
        if (item.id in _uiState.value.activeDownloads) return
        viewModelScope.launch {
            val existing = downloadedRepository.getById(item.id)
            if (existing != null && File(existing.localPath).exists() && File(existing.localPath).length() > 512L) {
                _toastEvents.tryEmit("Already downloaded in Download tab")
                return@launch
            }

            _uiState.update { state ->
                state.copy(
                    activeDownloads = state.activeDownloads + (
                        item.id to DownloadProgress(
                            itemId = item.id,
                            title = item.title,
                            thumbUrl = item.thumbUrl,
                            percent = 0,
                            bytesRead = 0L,
                            totalBytes = -1L
                        )
                    )
                )
            }

            val result = actions.downloadToInternalStorage(item) { pct, read, total ->
                _uiState.update { state ->
                    val currentProgress = state.activeDownloads[item.id] ?: return@update state
                    state.copy(
                        activeDownloads = state.activeDownloads + (
                            item.id to currentProgress.copy(
                                percent = pct,
                                bytesRead = read,
                                totalBytes = total
                            )
                        )
                    )
                }
            }

            _uiState.update { state ->
                state.copy(activeDownloads = state.activeDownloads - item.id)
            }

            when (result) {
                is ActionResult.Success -> {
                    downloadedRepository.saveRecord(result.value)
                    val shouldShowAd = themePreferences.recordDownloadAndShouldShowAd()
                    _toastEvents.tryEmit("Download complete")
                    if (shouldShowAd) {
                        _showInterstitialEvents.tryEmit(Unit)
                    }
                }

                is ActionResult.Failure -> {
                    _toastEvents.tryEmit(result.message)
                }
            }
        }
    }

    fun saveOfflineToGallery(downloaded: DownloadedWallpaper) {
        if (downloaded.id in _uiState.value.savingToGalleryIds) return
        viewModelScope.launch {
            _uiState.update { it.copy(savingToGalleryIds = it.savingToGalleryIds + downloaded.id) }
            val result = actions.saveOfflineToGallery(downloaded)
            _uiState.update { it.copy(savingToGalleryIds = it.savingToGalleryIds - downloaded.id) }
            when (result) {
                is ActionResult.Success -> {
                    downloadedRepository.markSavedToGallery(downloaded.id, true)
                    _toastEvents.tryEmit("Saved to Gallery")
                }

                is ActionResult.Failure -> {
                    _toastEvents.tryEmit(result.message)
                }
            }
        }
    }

    /**
     * One-tap "Save to Gallery" from Preview or anywhere:
     * If already downloaded offline, exports immediately; otherwise downloads first with
     * live % progress and commits to Gallery strictly before showing Success Toast.
     */
    fun saveItemToGallery(item: WallpaperItem) {
        if (item.id in _uiState.value.savingToGalleryIds || item.id in _uiState.value.activeDownloads) return
        viewModelScope.launch {
            val existing = downloadedRepository.getById(item.id)
            if (existing != null && File(existing.localPath).exists() && File(existing.localPath).length() > 512L) {
                saveOfflineToGallery(existing)
                return@launch
            }

            _uiState.update { state ->
                state.copy(
                    savingToGalleryIds = state.savingToGalleryIds + item.id,
                    activeDownloads = state.activeDownloads + (
                        item.id to DownloadProgress(
                            itemId = item.id,
                            title = item.title,
                            thumbUrl = item.thumbUrl,
                            percent = 0,
                            bytesRead = 0L,
                            totalBytes = -1L
                        )
                    )
                )
            }

            val dlResult = actions.downloadToInternalStorage(item) { pct, read, total ->
                _uiState.update { state ->
                    val currentProgress = state.activeDownloads[item.id] ?: return@update state
                    state.copy(
                        activeDownloads = state.activeDownloads + (
                            item.id to currentProgress.copy(
                                percent = pct,
                                bytesRead = read,
                                totalBytes = total
                            )
                        )
                    )
                }
            }

            _uiState.update { state ->
                state.copy(activeDownloads = state.activeDownloads - item.id)
            }

            when (dlResult) {
                is ActionResult.Success -> {
                    val entity = dlResult.value
                    downloadedRepository.saveRecord(entity)
                    val model = DownloadedWallpaper(
                        id = entity.id,
                        title = entity.title,
                        localPath = entity.localPath,
                        mimeType = entity.mimeType,
                        width = entity.width,
                        height = entity.height,
                        author = entity.author,
                        source = entity.source,
                        isLogo = entity.isLogo,
                        fileSizeBytes = entity.fileSizeBytes,
                        savedToGallery = false,
                        downloadedAt = entity.downloadedAt,
                        remoteUrl = entity.remoteUrl
                    )
                    val galleryResult = actions.saveOfflineToGallery(model)
                    _uiState.update { it.copy(savingToGalleryIds = it.savingToGalleryIds - item.id) }
                    when (galleryResult) {
                        is ActionResult.Success -> {
                            downloadedRepository.markSavedToGallery(entity.id, true)
                            _toastEvents.tryEmit("Saved to Gallery")
                        }

                        is ActionResult.Failure -> {
                            _toastEvents.tryEmit(galleryResult.message)
                        }
                    }
                }

                is ActionResult.Failure -> {
                    _uiState.update { it.copy(savingToGalleryIds = it.savingToGalleryIds - item.id) }
                    _toastEvents.tryEmit(dlResult.message)
                }
            }
        }
    }

    fun deleteDownloaded(id: String) {
        viewModelScope.launch {
            downloadedRepository.deleteItem(id)
            _toastEvents.tryEmit("Deleted from downloads")
        }
    }

    fun applyWallpaper(item: WallpaperItem, target: WallpaperTarget) {
        if (_uiState.value.applyingWallpaperId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(applyingWallpaperId = item.id) }
            val localOfflinePath = item.localPath ?: downloadedRepository.getById(item.id)?.localPath
            val result = actions.applyAsWallpaper(item, target, localOfflinePath)
            _uiState.update { it.copy(applyingWallpaperId = null) }
            when (result) {
                is ActionResult.Success -> _toastEvents.tryEmit(result.message)
                is ActionResult.Failure -> _toastEvents.tryEmit(result.message)
            }
        }
    }

    fun shareWallpaper(item: WallpaperItem) {
        actions.shareWallpaper(item)
    }

    fun openExternalUrl(url: String) {
        actions.openExternalUrl(url)
    }

    fun toggleDarkTheme(currentlyDark: Boolean) {
        viewModelScope.launch {
            themePreferences.setDarkMode(!currentlyDark)
        }
    }

    fun recordGlobalClick() {
        viewModelScope.launch {
            if (themePreferences.recordGlobalClickAndShouldShowAd()) {
                _showInterstitialEvents.tryEmit(Unit)
            }
        }
    }

    fun showToast(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    companion object {
        fun factory(appContext: Context, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuraWallsViewModel(
                        appContext = appContext.applicationContext,
                        imageLoader = container.imageLoader,
                        apiRepository = container.apiRepository,
                        savedRepository = container.savedRepository,
                        downloadedRepository = container.downloadedRepository,
                        actions = container.wallpaperActions,
                        themePreferences = container.themePreferences
                    ) as T
                }
            }
    }
}
