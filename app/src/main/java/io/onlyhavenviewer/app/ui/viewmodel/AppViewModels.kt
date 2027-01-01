package io.onlyhavenviewer.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.FavoriteCreatorRecord
import io.onlyhavenviewer.app.data.model.FavoritePostFolder
import io.onlyhavenviewer.app.data.model.FavoritePostRecord
import io.onlyhavenviewer.app.data.model.HistoryRecord
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.model.ResolvedExternalMedia
import io.onlyhavenviewer.app.data.prefs.ReaderMode
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

inline fun <reified VM : ViewModel> simpleFactory(crossinline creator: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }

// ---------------- FEED ----------------
data class FeedUiState(
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

class FeedViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    val snapshot = repository.feedSnapshotFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        repository.feedSnapshotFlow.value,
    )

    val favoriteCreators: StateFlow<List<FavoriteCreatorRecord>> = repository.favoriteCreatorsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        repository.favoriteCreatorsFlow.value,
    )

    val favoritePostKeys: StateFlow<Set<String>> = repository.favoritePostKeysFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptySet(),
    )

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = _uiState.asStateFlow()

    init {
        if (snapshot.value.items.isEmpty() && favoriteCreators.value.isNotEmpty()) {
            refresh()
        }
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null) }
            runCatching { repository.refreshFeed() }
                .onSuccess {
                    _uiState.update { it.copy(isRefreshing = false, error = null) }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            error = e.message ?: "Error al actualizar el feed",
                        )
                    }
                }
        }
    }

    fun openPostRemember(post: PostSummary) {
        repository.rememberPostPreview(post)
    }

    fun togglePostFavorite(post: PostSummary, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            val msg = repository.togglePostFavorite(post)
            onMessage(msg)
        }
    }
}

// ---------------- EXPLORE ----------------
data class ExploreUiState(
    val query: String = "",
    val filter: ExploreFilter = ExploreFilter(),
    val items: List<CreatorSummary> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
)

class ExploreViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val favoriteCreatorKeys: StateFlow<Set<String>> = repository.favoriteCreatorKeysFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptySet(),
    )

    private var activeJob: Job? = null

    init {
        search(reset = true)
    }

    fun updateQuery(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
    }

    fun applyFilter(filter: ExploreFilter) {
        _uiState.update { it.copy(filter = filter) }
        search(reset = true, forceRefresh = true)
    }

    fun resetFilters() {
        _uiState.update { it.copy(filter = ExploreFilter()) }
        search(reset = true, forceRefresh = true)
    }

    fun search(reset: Boolean = true, forceRefresh: Boolean = false) {
        val snapshot = _uiState.value
        val nextPage = if (reset) 1 else snapshot.page + 1
        if (!reset && (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore)) return

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                if (reset) it.copy(isLoading = true, error = null)
                else it.copy(isLoadingMore = true, error = null)
            }
            runCatching {
                repository.searchCreators(
                    page = nextPage,
                    query = snapshot.query,
                    filter = snapshot.filter,
                    forceRefresh = forceRefresh,
                )
            }.onSuccess { result ->
                _uiState.update { prev ->
                    val merged = if (reset) result.items
                    else (prev.items + result.items).distinctBy { it.key }
                    prev.copy(
                        items = merged,
                        total = result.total,
                        page = nextPage,
                        hasMore = result.hasMore,
                        isLoading = false,
                        isLoadingMore = false,
                        error = null,
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = e.message ?: "No se pudieron cargar los perfiles",
                    )
                }
            }
        }
    }

    fun toggleCreatorFavorite(creator: CreatorSummary, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(repository.toggleCreatorFavorite(creator))
        }
    }
}

// ---------------- CREATOR DETAIL ----------------
enum class CreatorPostFilter(val label: String) {
    ALL("Todos"),
    IMAGES("Imágenes"),
    VIDEOS("Videos"),
    LINKS("Enlaces"),
}

data class CreatorDetailUiState(
    val detail: CreatorDetail? = null,
    val posts: List<PostSummary> = emptyList(),
    val localQuery: String = "",
    val mediaFilter: CreatorPostFilter = CreatorPostFilter.ALL,
    val offset: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
) {
    val visiblePosts: List<PostSummary>
        get() = posts.filter { post ->
            val matchType = when (mediaFilter) {
                CreatorPostFilter.ALL -> true
                CreatorPostFilter.IMAGES -> post.imageCount > 0
                CreatorPostFilter.VIDEOS -> post.videoCount > 0
                CreatorPostFilter.LINKS -> post.linkCount > 0
            }
            val q = localQuery.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                post.title.lowercase().contains(q) ||
                post.captionText.lowercase().contains(q)
            matchType && matchQuery
        }
}

class CreatorDetailViewModel(
    private val service: String,
    private val creatorId: String,
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreatorDetailUiState())
    val uiState: StateFlow<CreatorDetailUiState> = _uiState.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeIsCreatorFavorite("$service:$creatorId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val favoritePostKeys: StateFlow<Set<String>> = repository.favoritePostKeysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init {
        loadInitial()
    }

    fun loadInitial() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val detail = repository.getCreatorDetail(service, creatorId)
                repository.recordCreatorVisit(detail.summary)
                val firstPosts = repository.getCreatorPosts(
                    service = service,
                    creatorId = creatorId,
                    offset = 0,
                    creatorName = detail.summary.name,
                )
                detail to firstPosts
            }.onSuccess { (detail, postsRes) ->
                _uiState.update {
                    it.copy(
                        detail = detail,
                        posts = postsRes.items,
                        offset = postsRes.items.size,
                        hasMore = postsRes.hasMore,
                        isLoading = false,
                        error = null,
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar el perfil",
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                repository.getCreatorPosts(
                    service = service,
                    creatorId = creatorId,
                    offset = state.offset,
                    creatorName = state.detail?.summary?.name,
                )
            }.onSuccess { res ->
                _uiState.update { prev ->
                    val merged = (prev.posts + res.items).distinctBy { it.key }
                    prev.copy(
                        posts = merged,
                        offset = prev.offset + res.items.size,
                        hasMore = res.hasMore,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun setLocalQuery(query: String) {
        _uiState.update { it.copy(localQuery = query) }
    }

    fun setMediaFilter(filter: CreatorPostFilter) {
        _uiState.update { it.copy(mediaFilter = filter) }
    }

    fun toggleCreatorFavorite(onMessage: (String) -> Unit) {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch {
            onMessage(repository.toggleCreatorFavorite(summary))
        }
    }

    fun togglePostFavorite(post: PostSummary, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(repository.togglePostFavorite(post))
        }
    }

    fun rememberPost(post: PostSummary) {
        repository.rememberPostPreview(post)
    }
}

// ---------------- POST DETAIL ----------------
data class PostDetailUiState(
    val detail: PostDetail? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val resolvingUrls: Set<String> = emptySet(),
    val resolvedLinks: Map<String, ResolvedExternalMedia> = emptyMap(),
)

class PostDetailViewModel(
    private val service: String,
    private val creatorId: String,
    private val postId: String,
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostDetailUiState())
    val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeIsPostFavorite("$service:$creatorId:$postId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val detail = repository.getPostDetail(service, creatorId, postId)
                repository.recordPostVisit(detail.summary)
                detail
            }.onSuccess { detail ->
                _uiState.update { it.copy(detail = detail, isLoading = false, error = null) }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(isLoading = false, error = e.message ?: "Error al abrir la publicación")
                }
            }
        }
    }

    fun toggleFavorite(onMessage: (String) -> Unit) {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch {
            onMessage(repository.togglePostFavorite(summary))
        }
    }

    fun resolveLink(url: String, onResolved: (ResolvedExternalMedia) -> Unit) {
        if (url in _uiState.value.resolvingUrls) return
        _uiState.value.resolvedLinks[url]?.let { cached ->
            onResolved(cached)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(resolvingUrls = it.resolvingUrls + url) }
            val result = repository.resolveExternalLink(url)
            _uiState.update {
                it.copy(
                    resolvingUrls = it.resolvingUrls - url,
                    resolvedLinks = it.resolvedLinks + (url to result),
                )
            }
            onResolved(result)
        }
    }

    fun enqueueDownload(
        url: String,
        fileName: String,
        isVideo: Boolean,
        resolveExternal: Boolean = false,
        onMessage: (String) -> Unit,
    ) {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch {
            repository.enqueueMediaDownload(
                url = url,
                suggestedFileName = fileName,
                creatorName = summary.creatorName,
                creatorId = summary.creatorId,
                isVideo = isVideo,
                resolveExternal = resolveExternal,
            )
            onMessage("Añadido a descargas con prefijo de ${summary.creatorName ?: summary.creatorId}")
        }
    }

    fun enqueueAll(onMessage: (String) -> Unit) {
        val detail = _uiState.value.detail ?: return
        val summary = detail.summary
        val total = detail.images.size + detail.videos.size
        if (total == 0) {
            onMessage("No hay imágenes ni videos directos en este post")
            return
        }
        viewModelScope.launch {
            detail.images.forEachIndexed { idx, img ->
                repository.enqueueMediaDownload(
                    url = img.url,
                    suggestedFileName = img.name ?: "imagen_${idx + 1}.jpg",
                    creatorName = summary.creatorName,
                    creatorId = summary.creatorId,
                    isVideo = false,
                )
            }
            detail.videos.forEachIndexed { idx, vid ->
                repository.enqueueMediaDownload(
                    url = vid.url,
                    suggestedFileName = vid.name.ifBlank { "video_${idx + 1}.${vid.extension}" },
                    creatorName = summary.creatorName,
                    creatorId = summary.creatorId,
                    isVideo = true,
                )
            }
            onMessage("Encolados $total archivos para descargar")
        }
    }
}

// ---------------- FAVORITES ----------------
class FavoritesViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    val creators: StateFlow<List<FavoriteCreatorRecord>> = repository.favoriteCreatorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.favoriteCreatorsFlow.value)

    val folders: StateFlow<List<FavoritePostFolder>> = repository.favoritePostFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun removeCreator(record: FavoriteCreatorRecord, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(repository.toggleCreatorFavorite(record.toSummary()))
        }
    }

    fun removePost(record: FavoritePostRecord, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(repository.togglePostFavorite(record.toSummary()))
        }
    }

    fun rememberPost(record: FavoritePostRecord) {
        repository.rememberPostPreview(record.toSummary())
    }

    fun syncAccount(onMessage: (String) -> Unit) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val res = runCatching { repository.syncAccountFavorites() }
            _isSyncing.value = false
            res.onSuccess { onMessage(it.message) }
                .onFailure { onMessage(it.message ?: "Error al sincronizar") }
        }
    }
}

// ---------------- DOWNLOADS ----------------
class DownloadsViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    val downloads: StateFlow<List<DownloadRecord>> = repository.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.downloadsFlow.value)

    fun cancel(id: String) {
        viewModelScope.launch { repository.cancelDownload(id) }
    }

    fun remove(id: String) {
        viewModelScope.launch { repository.removeDownloadRecord(id) }
    }

    fun clearFinished() {
        viewModelScope.launch { repository.clearFinishedDownloads() }
    }

    fun retry(record: DownloadRecord, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            repository.removeDownloadRecord(record.id)
            repository.enqueueMediaDownload(
                url = record.url,
                suggestedFileName = record.displayFileName,
                creatorName = record.creatorName,
                creatorId = record.creatorId,
                isVideo = record.isVideo,
            )
            onMessage("Descarga reintentada")
        }
    }
}

// ---------------- HISTORY ----------------
class HistoryViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    val history: StateFlow<List<HistoryRecord>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.historyFlow.value)

    fun deleteItem(key: String) {
        viewModelScope.launch { repository.deleteHistoryItem(key) }
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearHistory() }
    }
}

// ---------------- SETTINGS ----------------
class SettingsViewModel(
    private val repository: OnlyHavenRepository,
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun hasActiveSession(): Boolean = repository.hasActiveSession()

    fun setBaseUrl(raw: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            repository.preferences.setBaseUrl(raw)
            onDone("Dominio guardado")
        }
    }

    fun setReaderMode(mode: ReaderMode) {
        viewModelScope.launch { repository.preferences.setReaderMode(mode) }
    }

    fun setAutoPlayVideos(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAutoPlayVideos(enabled) }
    }

    fun setHidePostsWithoutImages(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setHidePostsWithoutImages(enabled) }
    }

    fun setCompressLargeVideos(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setCompressLargeVideos(enabled) }
    }

    fun setDownloadFolder(uri: Uri?, onDone: (String) -> Unit) {
        viewModelScope.launch {
            repository.preferences.setDownloadFolder(uri)
            onDone(if (uri != null) "Carpeta de descargas actualizada" else "Restaurado guardado en galería")
        }
    }

    fun setFeedPostsPerCreator(limit: Int) {
        viewModelScope.launch { repository.preferences.setFeedPostsPerCreator(limit) }
    }

    fun setCreatorPostPageLimit(pages: Int) {
        viewModelScope.launch { repository.preferences.setCreatorPostPageLimit(pages) }
    }

    fun syncAccount(onDone: (String) -> Unit) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val res = runCatching { repository.syncAccountFavorites() }
            _isSyncing.value = false
            res.onSuccess { onDone(it.message) }
                .onFailure { onDone(it.message ?: "Error al sincronizar") }
        }
    }

    suspend fun exportFavoritesJson(): String = repository.exportFavoritesJson()

    fun importFavoritesJson(raw: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            repository.importFavoritesJson(raw)
                .onSuccess { onDone(it) }
                .onFailure { onDone("Archivo inválido: ${it.message}") }
        }
    }

    fun clearCacheAndCookies(onDone: (String) -> Unit) {
        repository.clearCacheAndCookies()
        onDone("Caché y cookies eliminadas")
    }
}
