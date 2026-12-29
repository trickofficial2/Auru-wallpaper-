package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.DownloadedWallpaperRepository
import com.example.data.local.SavedWallpaperRepository
import com.example.data.local.ThemePreferences
import com.example.data.model.AppTab
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadedWallpaper
import com.example.data.model.OrientationFilter
import com.example.data.model.WallpaperCategory
import com.example.data.model.WallpaperItem
import com.example.data.model.WallpaperTarget
import com.example.data.remote.ActionResult
import com.example.data.remote.WallpaperActions
import com.example.data.remote.WallpaperApiRepository
import kotlinx.coroutines.Job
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

@Immutable
data class AuraWallsUiState(
    val activeTab: AppTab = AppTab.EXPLORE,
    val query: String = "",
    val searchInput: String = "",
    val category: WallpaperCategory = WallpaperCategory.All,
    val orientation: OrientationFilter = OrientationFilter.ALL,
    val wallpapers: List<WallpaperItem> = emptyList(),
    val isLoadingInitial: Boolean = true,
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
        get() {
            val orientSuffix = when (orientation) {
                OrientationFilter.ALL -> ""
                OrientationFilter.PORTRAIT -> " • Mobile"
                OrientationFilter.LANDSCAPE -> " • Desktop"
            }
            return when {
                query.isNotBlank() -> "Results for $query$orientSuffix"
                category != WallpaperCategory.All -> "${category.label}$orientSuffix"
                else -> "Curated Wallpapers$orientSuffix"
            }
        }
}

class AuraWallsViewModel(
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

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    // Fired strictly when persistent background counters reach AdMob thresholds
    private val _showInterstitialEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val showInterstitialEvents = _showInterstitialEvents.asSharedFlow()

    private val seenUrls = HashSet<String>()
    private var fetchJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        loadFeed(isAppend = false)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onSearchInputChange(text: String) {
        _uiState.update { it.copy(searchInput = text) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(420)
            val trimmed = text.trim()
            if (trimmed != _uiState.value.query || _uiState.value.activeTab != AppTab.EXPLORE) {
                _uiState.update { it.copy(query = trimmed, activeTab = AppTab.EXPLORE) }
                loadFeed(isAppend = false)
            }
        }
    }

    fun submitSearch() {
        searchDebounceJob?.cancel()
        val trimmed = _uiState.value.searchInput.trim()
        _uiState.update { it.copy(query = trimmed, activeTab = AppTab.EXPLORE) }
        loadFeed(isAppend = false)
    }

    fun clearSearch() {
        searchDebounceJob?.cancel()
        _uiState.update { it.copy(searchInput = "", query = "", activeTab = AppTab.EXPLORE) }
        loadFeed(isAppend = false)
    }

    fun selectCategory(category: WallpaperCategory) {
        searchDebounceJob?.cancel()
        _uiState.update {
            it.copy(
                category = category,
                searchInput = "",
                query = "",
                activeTab = AppTab.EXPLORE
            )
        }
        loadFeed(isAppend = false)
    }

    fun selectOrientation(orientation: OrientationFilter) {
        if (_uiState.value.orientation == orientation) return
        _uiState.update { it.copy(orientation = orientation, activeTab = AppTab.EXPLORE) }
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
                activeTab = AppTab.EXPLORE
            )
        }
        loadFeed(isAppend = false)
    }

    fun refreshFeed() {
        loadFeed(isAppend = false, fromRefresh = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return
        if (current.wallpapers.isEmpty()) return
        loadFeed(isAppend = true)
    }

    private fun loadFeed(isAppend: Boolean, fromRefresh: Boolean = false) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val current = _uiState.value
            val targetPage = if (isAppend) current.page + 1 else 1

            if (!isAppend) {
                seenUrls.clear()
                _uiState.update {
                    it.copy(
                        isLoadingInitial = !fromRefresh,
                        isRefreshing = fromRefresh,
                        isLoadingMore = false,
                        errorMessage = null,
                        page = 1,
                        wallpapers = if (fromRefresh) it.wallpapers else emptyList()
                    )
                }
            } else {
                _uiState.update { it.copy(isLoadingMore = true) }
            }

            try {
                val result = apiRepository.fetchWallpapers(
                    category = current.category,
                    orientation = current.orientation,
                    query = current.query,
                    page = targetPage
                )

                val uniqueFresh = ArrayList<WallpaperItem>(result.items.size)
                for (item in result.items) {
                    if (seenUrls.add(item.thumbUrl)) {
                        uniqueFresh.add(item)
                    }
                }

                val combined = if (isAppend) {
                    current.wallpapers + uniqueFresh
                } else {
                    uniqueFresh
                }

                _uiState.update {
                    it.copy(
                        wallpapers = combined,
                        page = targetPage,
                        hasMore = result.hasMore && uniqueFresh.isNotEmpty(),
                        isLoadingInitial = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        errorMessage = if (combined.isEmpty()) "No wallpapers found. Try another keyword or filter." else null
                    )
                }
            } catch (_: Exception) {
                if (!isAppend) {
                    _uiState.update {
                        it.copy(
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            errorMessage = "Unable to reach image sources right now. Check your connection."
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoadingMore = false) }
                    _messages.tryEmit("Could not load more wallpapers")
                }
            }
        }
    }

    fun toggleSave(item: WallpaperItem) {
        viewModelScope.launch {
            val saved = savedRepository.toggleSave(item)
            if (saved) {
                val shouldShowAd = themePreferences.recordFavoriteAddAndShouldShowAd()
                _messages.tryEmit("Saved to favorites")
                if (shouldShowAd) {
                    _showInterstitialEvents.tryEmit(Unit)
                }
            } else {
                _messages.tryEmit("Removed from saved")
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
            // Check if already downloaded offline
            val existing = downloadedRepository.getById(item.id)
            if (existing != null && java.io.File(existing.localPath).exists()) {
                _messages.tryEmit("Already downloaded! Find it in Downloads tab.")
                return@launch
            }

            // Record background download count; trigger interstitial every 5th download
            val shouldShowAd = themePreferences.recordDownloadAndShouldShowAd()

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
                    _messages.tryEmit("Downloaded offline! Open Downloads to save to Gallery.")
                    if (shouldShowAd) {
                        _showInterstitialEvents.tryEmit(Unit)
                    }
                }

                is ActionResult.Failure -> {
                    _messages.tryEmit(result.message)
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
                    _messages.tryEmit(result.message)
                }

                is ActionResult.Failure -> _messages.tryEmit(result.message)
            }
        }
    }

    fun saveItemToGalleryIfDownloaded(itemId: String) {
        viewModelScope.launch {
            val downloaded = downloadedRepository.getById(itemId)
            if (downloaded != null) {
                saveOfflineToGallery(downloaded)
            } else {
                _messages.tryEmit("Download the wallpaper first")
            }
        }
    }

    fun deleteDownloaded(id: String) {
        viewModelScope.launch {
            downloadedRepository.deleteItem(id)
            _messages.tryEmit("Removed from offline downloads")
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
                is ActionResult.Success -> _messages.tryEmit(result.message)
                is ActionResult.Failure -> _messages.tryEmit(result.message)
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

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuraWallsViewModel(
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
