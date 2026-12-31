package io.onlyhavenviewer.app.data.repository

import android.content.Context
import io.onlyhavenviewer.app.data.local.FavoritesRepository
import io.onlyhavenviewer.app.data.local.LocalLibraryState
import io.onlyhavenviewer.app.data.local.SettingsRepository
import io.onlyhavenviewer.app.data.model.AppSettings
import io.onlyhavenviewer.app.data.model.CreatorProfile
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.PagedResult
import io.onlyhavenviewer.app.data.model.PostMediaFilter
import io.onlyhavenviewer.app.data.model.ProfileSort
import io.onlyhavenviewer.app.data.model.ResolvedMedia
import io.onlyhavenviewer.app.data.model.SessionState
import io.onlyhavenviewer.app.data.model.SyncSummary
import io.onlyhavenviewer.app.data.network.CookieBridge
import io.onlyhavenviewer.app.data.network.OhvHttpClient
import io.onlyhavenviewer.app.data.session.SessionManager
import io.onlyhavenviewer.app.data.source.ExternalLinkResolver
import io.onlyhavenviewer.app.data.source.OnlyHavenSelectorConfig
import io.onlyhavenviewer.app.data.source.OnlyHavenSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Single facade uniting networking, Keiyoushi-style extraction, external link resolution,
 * session/cookies and local favorites persistence. Ready for Block 4 (downloads) and Block 5 (UI).
 */
class OnlyHavenRepository(context: Context) {

    val settingsRepository = SettingsRepository(context.applicationContext)
    val favoritesRepository = FavoritesRepository(context.applicationContext)
    val cookieBridge = CookieBridge()

    @Volatile
    private var cachedSettings: AppSettings = AppSettings()

    @Volatile
    private var cachedSelectors: OnlyHavenSelectorConfig = OnlyHavenSelectorConfig()

    val httpClient = OhvHttpClient(
        context = context.applicationContext,
        cookieBridge = cookieBridge,
        baseUrlProvider = { cachedSettings.baseUrl },
        userAgentProvider = { cachedSettings.customUserAgent }
    )

    val source = OnlyHavenSource(
        httpClient = httpClient,
        baseUrlProvider = { cachedSettings.baseUrl },
        configProvider = { cachedSelectors }
    )

    val linkResolver = ExternalLinkResolver(httpClient)

    val sessionManager = SessionManager(
        cookieBridge = cookieBridge,
        settingsRepository = settingsRepository,
        favoritesRepository = favoritesRepository,
        source = source
    )

    val settingsFlow: Flow<AppSettings> = settingsRepository.settingsFlow
    val libraryState: StateFlow<LocalLibraryState> = favoritesRepository.state
    val sessionState: StateFlow<SessionState> = sessionManager.sessionState

    /** Call once from OnlyHavenViewerApp.onCreate() inside an IO coroutine. */
    suspend fun initialize() {
        cachedSettings = settingsRepository.getSnapshot()
        cachedSelectors = OnlyHavenSelectorConfig.fromJsonOrDefault(cachedSettings.selectorConfigJson)
        favoritesRepository.load()
        sessionManager.refreshStatus()
    }

    /** Keep fast in-memory snapshots synced with DataStore updates. */
    fun applySettingsSnapshot(settings: AppSettings) {
        cachedSettings = settings
        cachedSelectors = OnlyHavenSelectorConfig.fromJsonOrDefault(settings.selectorConfigJson)
    }

    fun currentSettings(): AppSettings = cachedSettings
    fun currentSelectors(): OnlyHavenSelectorConfig = cachedSelectors

    fun headersFor(url: String, referer: String? = null): Map<String, String> =
        httpClient.buildHeadersForUrl(url, referer)

    // ------------------- Chronological Feed of Favorite Profiles -------------------

    suspend fun loadChronologicalFeed(forceRefresh: Boolean = false): Result<List<MediaPost>> = runCatching {
        val currentCache = favoritesRepository.state.value.feedCache
        if (!forceRefresh && currentCache.isNotEmpty()) {
            return@runCatching currentCache
        }

        val favorites = favoritesRepository.state.value.favoriteProfiles
        if (favorites.isEmpty()) {
            return@runCatching emptyList()
        }

        val limiter = Semaphore(3)
        val collected = coroutineScope {
            favorites.map { profile ->
                async {
                    limiter.withPermit {
                        runCatching {
                            source.fetchProfilePosts(profile, page = 1, filter = PostMediaFilter.ALL).items
                        }.getOrDefault(emptyList())
                    }
                }
            }.awaitAll().flatten()
        }

        val sorted = collected
            .distinctBy { it.key }
            .sortedWith(compareByDescending<MediaPost> { it.publishedEpochMs }.thenByDescending { it.id })

        favoritesRepository.replaceFeedCache(sorted)
        settingsRepository.setLastFeedRefresh(System.currentTimeMillis())
        sorted
    }

    // ------------------- Explore & Search Profiles -------------------

    suspend fun loadPopularProfiles(
        page: Int = 1,
        sort: ProfileSort = ProfileSort.POPULAR
    ): Result<PagedResult<CreatorProfile>> = runCatching {
        source.fetchPopularProfiles(page, sort)
    }

    suspend fun searchProfiles(
        query: String,
        page: Int = 1,
        sort: ProfileSort = ProfileSort.RECENT
    ): Result<PagedResult<CreatorProfile>> = runCatching {
        if (query.isNotBlank() && page == 1) {
            favoritesRepository.addRecentSearch(query)
        }
        source.searchProfiles(query, page, sort)
    }

    // ------------------- Profile Posts & Post Detail -------------------

    suspend fun loadProfilePosts(
        profile: CreatorProfile,
        page: Int = 1,
        filter: PostMediaFilter = PostMediaFilter.ALL
    ): Result<PagedResult<MediaPost>> = runCatching {
        source.fetchProfilePosts(profile, page, filter)
    }

    suspend fun loadPostDetail(post: MediaPost): Result<MediaPost> = runCatching {
        source.fetchPostDetail(post)
    }

    suspend fun resolveMediaUrl(url: String, referer: String? = null): Result<ResolvedMedia> = runCatching {
        linkResolver.resolve(url, referer)
    }

    // ------------------- Favorites, Folders & Downloads -------------------

    suspend fun toggleFavoriteProfile(profile: CreatorProfile): Boolean =
        favoritesRepository.toggleFavoriteProfile(profile)

    suspend fun toggleFavoritePost(post: MediaPost): Boolean =
        favoritesRepository.toggleFavoritePost(post)

    suspend fun updateFolderMeta(profileKey: String, title: String, note: String, pinned: Boolean) =
        favoritesRepository.updateFolderMeta(profileKey, title, note, pinned)

    suspend fun upsertDownloadRecord(record: DownloadRecord) =
        favoritesRepository.upsertDownloadRecord(record)

    suspend fun syncAccountFavorites(): Result<SyncSummary> =
        sessionManager.syncAccountFavorites()

    fun exportFavoritesBackup(): String =
        favoritesRepository.exportBackupJson()

    suspend fun importFavoritesBackup(rawJson: String): Result<Int> =
        favoritesRepository.importBackupJson(rawJson)
}
