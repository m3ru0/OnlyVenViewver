package io.onlyhavenviewer.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.onlyhavenviewer.app.data.local.FavoriteCreatorEntity
import io.onlyhavenviewer.app.data.local.FavoritePostEntity
import io.onlyhavenviewer.app.data.local.HistoryEntity
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.network.HttpStatusException
import io.onlyhavenviewer.app.data.network.OnlyHavenClient
import io.onlyhavenviewer.app.data.prefs.ReaderMode
import io.onlyhavenviewer.app.data.prefs.ThemeMode
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

inline fun <reified T : ViewModel> viewModelFactory(crossinline creator: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }

data class ExploreUiState(
    val query: String = "",
    val filter: ExploreFilter = ExploreFilter(),
    val items: List<CreatorSummary> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val suggestWebView: Boolean = false,
)

class ExploreViewModel(private val repository: OnlyHavenRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val favoriteCreatorKeys: StateFlow<Set<String>> = repository.favoriteCreatorKeysFlow
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        refresh()
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun applyFilter(filter: ExploreFilter) {
        _uiState.update { it.copy(filter = filter) }
        refresh()
    }

    fun refresh(forceRefresh: Boolean = false) {
        val snapshot = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, isLoadingMore = false, error = null, suggestWebView = false, page = 1)
            }
            runCatching {
                repository.searchCreators(
                    page = 1,
                    query = snapshot.query,
                    filter = snapshot.filter,
                    forceRefresh = forceRefresh,
                )
            }.onSuccess { res ->
                _uiState.update {
                    it.copy(
                        items = res.items,
                        total = res.total,
                        page = 1,
                        hasMore = res.hasMore,
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                val isChallenge = err is HttpStatusException && (err.code == 403 || err.code == 503)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = friendlyErrorMessage(err),
                        suggestWebView = isChallenge,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore) return
        val nextPage = snapshot.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                repository.searchCreators(
                    page = nextPage,
                    query = snapshot.query,
                    filter = snapshot.filter,
                )
            }.onSuccess { res ->
                _uiState.update { state ->
                    val merged = (state.items + res.items).distinctBy { it.key }
                    state.copy(
                        items = merged,
                        total = res.total,
                        page = nextPage,
                        hasMore = res.hasMore,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun toggleFavorite(creator: CreatorSummary, onMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            onMessage(repository.toggleCreatorFavorite(creator))
        }
    }
}

enum class CreatorPostFilter(val label: String) {
    ALL("Todos"),
    IMAGES("Imágenes"),
    VIDEOS("Videos"),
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
    val suggestWebView: Boolean = false,
) {
    val visiblePosts: List<PostSummary>
        get() = posts.filter { post ->
            val q = localQuery.trim()
            val matchesQuery = q.isEmpty() ||
                post.title.contains(q, ignoreCase = true) ||
                post.captionText.contains(q, ignoreCase = true)
            val matchesMedia = when (mediaFilter) {
                CreatorPostFilter.ALL -> true
                CreatorPostFilter.IMAGES -> post.imageCount > 0
                CreatorPostFilter.VIDEOS -> post.videoCount > 0
            }
            matchesQuery && matchesMedia
        }
}

class CreatorDetailViewModel(
    private val repository: OnlyHavenRepository,
    val service: String,
    val creatorId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreatorDetailUiState())
    val uiState: StateFlow<CreatorDetailUiState> = _uiState.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeIsCreatorFavorite("$service:$creatorId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val favoritePostKeys: StateFlow<Set<String>> = repository.favoritePostKeysFlow
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, suggestWebView = false, offset = 0) }
            runCatching {
                val detail = repository.getCreatorDetail(service, creatorId)
                repository.recordCreatorVisit(detail.summary)
                val postsPage = repository.getCreatorPosts(
                    service = service,
                    creatorId = creatorId,
                    offset = 0,
                    creatorName = detail.summary.name,
                )
                detail to postsPage
            }.onSuccess { (detail, postsPage) ->
                _uiState.update {
                    it.copy(
                        detail = detail,
                        posts = postsPage.items,
                        offset = if (postsPage.hasMore) OnlyHavenClient.PAGE_LIMIT else postsPage.items.size,
                        hasMore = postsPage.hasMore,
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                val isChallenge = err is HttpStatusException && (err.code == 403 || err.code == 503)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = friendlyErrorMessage(err),
                        suggestWebView = isChallenge,
                    )
                }
            }
        }
    }

    fun loadMorePosts() {
        val snapshot = _uiState.value
        if (snapshot.isLoading || snapshot.isLoadingMore || !snapshot.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                repository.getCreatorPosts(
                    service = service,
                    creatorId = creatorId,
                    offset = snapshot.offset,
                    creatorName = snapshot.detail?.summary?.name,
                )
            }.onSuccess { page ->
                _uiState.update { state ->
                    val merged = (state.posts + page.items).distinctBy { it.key }
                    state.copy(
                        posts = merged,
                        offset = state.offset + OnlyHavenClient.PAGE_LIMIT,
                        hasMore = page.hasMore,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun updateLocalQuery(q: String) {
        _uiState.update { it.copy(localQuery = q) }
    }

    fun updateMediaFilter(filter: CreatorPostFilter) {
        _uiState.update { it.copy(mediaFilter = filter) }
    }

    fun toggleCreatorFavorite(onMessage: (String) -> Unit) {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch { onMessage(repository.toggleCreatorFavorite(summary)) }
    }

    fun togglePostFavorite(post: PostSummary, onMessage: (String) -> Unit) {
        viewModelScope.launch { onMessage(repository.togglePostFavorite(post)) }
    }
}

data class PostDetailUiState(
    val detail: PostDetail? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val suggestWebView: Boolean = false,
)

class PostDetailViewModel(
    private val repository: OnlyHavenRepository,
    val service: String,
    val creatorId: String,
    val postId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostDetailUiState())
    val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeIsPostFavorite("$service:$creatorId:$postId")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, suggestWebView = false) }
            runCatching {
                val detail = repository.getPostDetail(service, creatorId, postId)
                repository.recordPostVisit(detail.summary)
                detail
            }.onSuccess { detail ->
                _uiState.update { it.copy(detail = detail, isLoading = false) }
            }.onFailure { err ->
                val isChallenge = err is HttpStatusException && (err.code == 403 || err.code == 503)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = friendlyErrorMessage(err),
                        suggestWebView = isChallenge,
                    )
                }
            }
        }
    }

    fun toggleFavorite(onMessage: (String) -> Unit) {
        val summary = _uiState.value.detail?.summary ?: return
        viewModelScope.launch { onMessage(repository.togglePostFavorite(summary)) }
    }

    fun toggleReaderMode() {
        viewModelScope.launch {
            val current = repository.preferences.getCurrent().readerMode
            val next = if (current == ReaderMode.VERTICAL) ReaderMode.HORIZONTAL else ReaderMode.VERTICAL
            repository.preferences.setReaderMode(next)
        }
    }

    fun downloadMedia(url: String, fileName: String, isVideo: Boolean, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage("Descargando...")
            repository.client.downloadMediaToGallery(url, fileName, isVideo)
                .onSuccess(onMessage)
                .onFailure { onMessage("Error al guardar: ${it.localizedMessage ?: "desconocido"}") }
        }
    }

    fun registerPendingVideo(url: String, title: String): String {
        val key = "${System.nanoTime()}"
        repository.putPendingVideo(key, url, title)
        return key
    }
}

class FavoritesViewModel(private val repository: OnlyHavenRepository) : ViewModel() {

    val creators: StateFlow<List<FavoriteCreatorEntity>> = repository.favoriteCreatorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val posts: StateFlow<List<FavoritePostEntity>> = repository.favoritePostsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun removeCreator(entity: FavoriteCreatorEntity, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(
                repository.toggleCreatorFavorite(
                    CreatorSummary(
                        service = entity.service,
                        id = entity.creatorId,
                        name = entity.name,
                        handle = entity.handle,
                    )
                )
            )
        }
    }

    fun removePost(entity: FavoritePostEntity, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            onMessage(
                repository.togglePostFavorite(
                    PostSummary(
                        service = entity.service,
                        creatorId = entity.creatorId,
                        postId = entity.postId,
                        title = entity.title,
                        creatorName = entity.creatorName,
                        publishedMs = entity.publishedMs,
                        thumbnailPath = entity.thumbnailPath,
                        imageCount = entity.imageCount,
                        videoCount = entity.videoCount,
                        linkCount = entity.linkCount,
                    )
                )
            )
        }
    }

    suspend fun exportJson(): String = repository.exportFavoritesJson()

    fun importJson(raw: String, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            repository.importFavoritesJson(raw)
                .onSuccess(onMessage)
                .onFailure { onMessage("Archivo inválido: ${it.localizedMessage ?: "error de formato"}") }
        }
    }
}

class HistoryViewModel(private val repository: OnlyHavenRepository) : ViewModel() {

    val history: StateFlow<List<HistoryEntity>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteItem(key: String) {
        viewModelScope.launch { repository.deleteHistoryItem(key) }
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearHistory() }
    }
}

class SettingsViewModel(private val repository: OnlyHavenRepository) : ViewModel() {

    fun setBaseUrl(raw: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.preferences.setBaseUrl(raw)
            repository.client.clearHttpCache()
            onDone()
        }
    }

    fun setHidePostsWithoutImages(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setHidePostsWithoutImages(enabled) }
    }

    fun setReaderMode(mode: ReaderMode) {
        viewModelScope.launch { repository.preferences.setReaderMode(mode) }
    }

    fun setAutoPlayVideos(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAutoPlayVideos(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.preferences.setThemeMode(mode) }
    }

    fun clearCacheAndCookies(onMessage: (String) -> Unit) {
        repository.clearCacheAndCookies()
        onMessage("Caché HTTP y cookies limpiadas")
    }
}

private fun friendlyErrorMessage(err: Throwable): String = when (err) {
    is HttpStatusException -> when (err.code) {
        403, 503 -> "El servidor respondió HTTP ${err.code}. Si hay verificación anti-bot, ábrelo en WebView y vuelve."
        404 -> "No se encontró el contenido solicitado (HTTP 404)."
        429 -> "Demasiadas solicitudes seguidas (HTTP 429). Espera unos segundos y reintenta."
        else -> "Error del servidor (HTTP ${err.code})."
    }
    else -> err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Error de conexión. Revisa tu red."
}
