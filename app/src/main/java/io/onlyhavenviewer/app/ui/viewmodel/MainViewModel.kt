package io.onlyhavenviewer.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.onlyhavenviewer.app.data.download.DownloadTaskState
import io.onlyhavenviewer.app.data.download.OnlyHavenDownloadManager
import io.onlyhavenviewer.app.data.model.AppSettings
import io.onlyhavenviewer.app.data.model.CreatorProfile
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.data.model.MediaItem
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.ProfileFolder
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FavoritesViewMode {
    FOLDERS,
    GLOBAL_GRID
}

data class ViewerPayload(
    val postTitle: String,
    val profileName: String,
    val items: List<MediaItem>,
    val initialIndex: Int = 0
)

data class MainUiState(
    val isLoadingFeed: Boolean = false,
    val isSearching: Boolean = false,
    val searchQuery: String = "",
    val feedPosts: List<MediaPost> = emptyList(),
    val searchResults: List<CreatorProfile> = emptyList(),
    val favoriteFolders: List<ProfileFolder> = emptyList(),
    val favoritesViewMode: FavoritesViewMode = FavoritesViewMode.FOLDERS,
    val activeViewer: ViewerPayload? = null,
    val errorMessage: String? = null,
    val settings: AppSettings = AppSettings()
)

class MainViewModel(
    private val repository: OnlyHavenRepository,
    private val downloadManager: OnlyHavenDownloadManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val downloadTasks: StateFlow<List<DownloadTaskState>> = downloadManager.tasks

    val activeDownloadsCount: StateFlow<Int> = downloadManager.tasks
        .map { list ->
            list.count {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.COMPRESSING
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        refreshFeed()
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true, errorMessage = null) }
            runCatching {
                repository.loadChronologicalFeed()
            }.onSuccess { posts ->
                _uiState.update { it.copy(isLoadingFeed = false, feedPosts = posts) }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingFeed = false, errorMessage = err.message) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun executeSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            runCatching {
                repository.searchProfiles(q)
            }.onSuccess { results ->
                _uiState.update { it.copy(isSearching = false, searchResults = results) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSearching = false, errorMessage = err.message) }
            }
        }
    }

    fun setFavoritesViewMode(mode: FavoritesViewMode) {
        _uiState.update { it.copy(favoritesViewMode = mode) }
    }

    fun openViewer(post: MediaPost, index: Int = 0) {
        if (post.items.isEmpty()) return
        _uiState.update {
            it.copy(
                activeViewer = ViewerPayload(
                    postTitle = post.title,
                    profileName = post.profileName,
                    items = post.items,
                    initialIndex = index.coerceIn(0, post.items.lastIndex)
                )
            )
        }
    }

    fun closeViewer() {
        _uiState.update { it.copy(activeViewer = null) }
    }

    fun enqueueDownload(item: MediaItem, profileName: String) {
        downloadManager.enqueue(
            item = item,
            profileName = profileName,
            settings = _uiState.value.settings
        )
    }

    fun clearFinishedDownloads() {
        downloadManager.clearFinished()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
