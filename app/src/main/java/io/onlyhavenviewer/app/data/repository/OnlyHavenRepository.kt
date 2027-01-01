package io.onlyhavenviewer.app.data.repository

import io.onlyhavenviewer.app.data.download.DownloadScheduler
import io.onlyhavenviewer.app.data.local.LocalJsonStore
import io.onlyhavenviewer.app.data.model.AccountSyncResult
import io.onlyhavenviewer.app.data.model.BackupCreator
import io.onlyhavenviewer.app.data.model.BackupPost
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.FavoriteCreatorRecord
import io.onlyhavenviewer.app.data.model.FavoritePostFolder
import io.onlyhavenviewer.app.data.model.FavoritePostRecord
import io.onlyhavenviewer.app.data.model.FavoritesBackup
import io.onlyhavenviewer.app.data.model.FeedSnapshot
import io.onlyhavenviewer.app.data.model.HistoryRecord
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.model.ResolvedExternalMedia
import io.onlyhavenviewer.app.data.network.ExternalLinkResolver
import io.onlyhavenviewer.app.data.network.OnlyHavenClient
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

data class PagedCreatorsResult(
    val items: List<CreatorSummary>,
    val total: Int,
    val hasMore: Boolean,
)

data class PagedPostsResult(
    val items: List<PostSummary>,
    val hasMore: Boolean,
)

class OnlyHavenRepository(
    val client: OnlyHavenClient,
    val store: LocalJsonStore,
    val preferences: AppPreferences,
    val externalLinkResolver: ExternalLinkResolver,
    val downloadScheduler: DownloadScheduler,
) {
    private val postPreviewCache = ConcurrentHashMap<String, PostSummary>()
    private val videoSessionCache = ConcurrentHashMap<String, Pair<String, String>>()

    val favoriteCreatorsFlow: StateFlow<List<FavoriteCreatorRecord>> = store.favoriteCreatorsFlow
    val favoritePostsFlow: StateFlow<List<FavoritePostRecord>> = store.favoritePostsFlow
    val historyFlow: StateFlow<List<HistoryRecord>> = store.historyFlow
    val feedSnapshotFlow: StateFlow<FeedSnapshot> = store.feedSnapshotFlow
    val downloadsFlow: StateFlow<List<DownloadRecord>> = store.downloadsFlow

    val favoriteCreatorKeysFlow: Flow<Set<String>> = favoriteCreatorsFlow.map { list ->
        list.mapTo(HashSet()) { it.key }
    }

    val favoritePostKeysFlow: Flow<Set<String>> = favoritePostsFlow.map { list ->
        list.mapTo(HashSet()) { it.key }
    }

    /**
     * Publicaciones favoritas agrupadas automáticamente en carpetas por perfil.
     */
    val favoritePostFoldersFlow: Flow<List<FavoritePostFolder>> = combine(
        favoritePostsFlow,
        favoriteCreatorsFlow,
    ) { posts, creators ->
        val creatorsByKey = creators.associateBy { it.key }
        posts.groupBy { it.creatorKey }
            .map { (creatorKey, folderPosts) ->
                val first = folderPosts.first()
                val knownCreator = creatorsByKey[creatorKey]
                FavoritePostFolder(
                    creatorKey = creatorKey,
                    service = first.service,
                    creatorId = first.creatorId,
                    creatorName = knownCreator?.name?.takeIf { it.isNotBlank() }
                        ?: first.displayCreatorName,
                    avatarPath = knownCreator?.avatarPath
                        ?: "/creator/${first.service}/${first.creatorId}/avatar.webp",
                    posts = folderPosts.sortedByDescending { it.favedAtMs },
                )
            }
            .sortedByDescending { it.latestFavedMs }
    }

    fun observeIsCreatorFavorite(key: String): Flow<Boolean> =
        favoriteCreatorKeysFlow.map { it.contains(key) }

    fun observeIsPostFavorite(key: String): Flow<Boolean> =
        favoritePostKeysFlow.map { it.contains(key) }

    fun rememberPostPreview(post: PostSummary) {
        postPreviewCache[post.key] = post
    }

    fun getPostPreview(service: String, creatorId: String, postId: String): PostSummary? =
        postPreviewCache["$service:$creatorId:$postId"]

    fun putPendingVideo(id: String, url: String, title: String) {
        videoSessionCache[id] = url to title
    }

    fun getPendingVideo(id: String): Pair<String, String>? = videoSessionCache[id]

    suspend fun searchCreators(
        page: Int,
        query: String,
        filter: ExploreFilter,
        forceRefresh: Boolean = false,
    ): PagedCreatorsResult {
        val offset = (page - 1).coerceAtLeast(0) * OnlyHavenClient.PAGE_LIMIT
        val dto = client.fetchCreatorsPage(
            offset = offset,
            query = query,
            filter = filter,
            forceRefresh = forceRefresh,
        )
        val items = dto.creators.map { it.toSummary() }
        val hasMore = offset + dto.creators.size < dto.total
        return PagedCreatorsResult(items = items, total = dto.total, hasMore = hasMore)
    }

    suspend fun getCreatorDetail(service: String, creatorId: String): CreatorDetail =
        client.fetchCreatorDetail(service, creatorId)

    suspend fun getCreatorPosts(
        service: String,
        creatorId: String,
        offset: Int,
        creatorName: String?,
    ): PagedPostsResult {
        val (items, hasMore) = client.fetchCreatorPosts(service, creatorId, offset, creatorName)
        items.forEach(::rememberPostPreview)
        return PagedPostsResult(items = items, hasMore = hasMore)
    }

    suspend fun getPostDetail(
        service: String,
        creatorId: String,
        postId: String,
    ): PostDetail {
        val hint = getPostPreview(service, creatorId, postId)
        val detail = client.fetchPostDetail(service, creatorId, postId, hint)
        rememberPostPreview(detail.summary)
        return detail
    }

    suspend fun refreshFeed(): List<PostSummary> {
        val settings = preferences.getCurrent()
        val favCreators = store.getFavoriteCreators()
        if (favCreators.isEmpty()) {
            store.saveFeedSnapshot(emptyList())
            return emptyList()
        }
        val items = client.fetchFavoriteCreatorsFeed(
            favoriteCreators = favCreators,
            postsPerCreator = settings.feedPostsPerCreator,
        )
        items.forEach(::rememberPostPreview)
        store.saveFeedSnapshot(items)
        return items
    }

    suspend fun resolveExternalLink(url: String): ResolvedExternalMedia =
        externalLinkResolver.resolve(url)

    suspend fun enqueueMediaDownload(
        url: String,
        suggestedFileName: String,
        creatorName: String?,
        creatorId: String,
        isVideo: Boolean,
        resolveExternal: Boolean = false,
    ): String = downloadScheduler.enqueueDownload(
        url = url,
        suggestedFileName = suggestedFileName,
        creatorName = creatorName,
        creatorId = creatorId,
        isVideo = isVideo,
        resolveExternal = resolveExternal,
    )

    suspend fun cancelDownload(downloadId: String) = downloadScheduler.cancelDownload(downloadId)

    suspend fun removeDownloadRecord(downloadId: String) = store.removeDownload(downloadId)

    suspend fun clearFinishedDownloads() = store.clearFinishedDownloads()

    suspend fun toggleCreatorFavorite(creator: CreatorSummary): String {
        val exists = store.isCreatorFavorite(creator.key)
        if (exists) {
            store.removeCreatorFavorite(creator.key)
            return "Perfil eliminado de favoritos"
        }
        store.upsertCreatorFavorite(
            FavoriteCreatorRecord(
                key = creator.key,
                service = creator.service,
                creatorId = creator.id,
                name = creator.name,
                handle = creator.handle,
                avatarPath = creator.avatarPath,
                favedAtMs = System.currentTimeMillis(),
                postCount = creator.postCount,
                imageCount = creator.imageCount,
                videoCount = creator.videoCount,
                updatedMs = creator.updatedMs,
            )
        )
        return "Perfil guardado en favoritos"
    }

    suspend fun togglePostFavorite(post: PostSummary): String {
        val exists = store.isPostFavorite(post.key)
        if (exists) {
            store.removePostFavorite(post.key)
            return "Publicación eliminada de favoritos"
        }
        store.upsertPostFavorite(
            FavoritePostRecord(
                key = post.key,
                service = post.service,
                creatorId = post.creatorId,
                postId = post.postId,
                title = post.title,
                creatorName = post.creatorName,
                thumbnailPath = post.thumbnailPath,
                captionText = post.captionText,
                publishedMs = post.publishedMs,
                favedAtMs = System.currentTimeMillis(),
                imageCount = post.imageCount,
                videoCount = post.videoCount,
                linkCount = post.linkCount,
            )
        )
        return "Publicación guardada en favoritos"
    }

    suspend fun syncAccountFavorites(): AccountSyncResult {
        val remote = client.fetchAccountFavorites()
        val addedCreators = if (remote.creators.isNotEmpty()) {
            store.upsertCreatorsBulk(remote.creators)
        } else 0
        val addedPosts = if (remote.posts.isNotEmpty()) {
            store.upsertPostsBulk(remote.posts)
        } else 0
        if (remote.loggedIn) {
            preferences.setLastAccountSyncMs(System.currentTimeMillis())
        }
        val msg = if (addedCreators > 0 || addedPosts > 0) {
            "Sincronizados +$addedCreators perfiles y +$addedPosts publicaciones"
        } else {
            remote.note
        }
        return AccountSyncResult(
            loggedIn = remote.loggedIn,
            creatorsAdded = addedCreators,
            postsAdded = addedPosts,
            message = msg,
        )
    }

    suspend fun recordCreatorVisit(creator: CreatorSummary) {
        store.upsertHistory(
            HistoryRecord(
                key = "creator:${creator.key}",
                type = "creator",
                service = creator.service,
                creatorId = creator.id,
                postId = null,
                title = creator.name,
                subtitle = creator.serviceLabel,
                thumbnailPath = creator.avatarPath,
                visitedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun recordPostVisit(post: PostSummary) {
        store.upsertHistory(
            HistoryRecord(
                key = "post:${post.key}",
                type = "post",
                service = post.service,
                creatorId = post.creatorId,
                postId = post.postId,
                title = post.title,
                subtitle = post.creatorName?.let { "$it · ${post.serviceLabel}" } ?: post.serviceLabel,
                thumbnailPath = post.thumbnailPath,
                visitedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteHistoryItem(key: String) = store.deleteHistoryItem(key)

    suspend fun clearHistory() = store.clearHistory()

    suspend fun exportFavoritesJson(): String {
        val creators = store.getFavoriteCreators().map {
            BackupCreator(it.service, it.creatorId, it.name, it.handle, it.avatarPath, it.favedAtMs)
        }
        val posts = store.getFavoritePosts().map {
            BackupPost(
                it.service, it.creatorId, it.postId, it.title, it.creatorName,
                it.thumbnailPath, it.publishedMs, it.favedAtMs,
                it.imageCount, it.videoCount, it.linkCount,
            )
        }
        val backup = FavoritesBackup(
            version = 2,
            exportedAtMs = System.currentTimeMillis(),
            creators = creators,
            posts = posts,
        )
        return client.json.encodeToString(FavoritesBackup.serializer(), backup)
    }

    suspend fun importFavoritesJson(raw: String): Result<String> = runCatching {
        val backup = client.json.decodeFromString(FavoritesBackup.serializer(), raw)
        val creators = backup.creators.map {
            FavoriteCreatorRecord(
                key = "${it.service}:${it.creatorId}",
                service = it.service,
                creatorId = it.creatorId,
                name = it.name,
                handle = it.handle,
                avatarPath = it.avatarPath,
                favedAtMs = it.favedAtMs,
            )
        }
        val posts = backup.posts.map {
            FavoritePostRecord(
                key = "${it.service}:${it.creatorId}:${it.postId}",
                service = it.service,
                creatorId = it.creatorId,
                postId = it.postId,
                title = it.title,
                creatorName = it.creatorName,
                thumbnailPath = it.thumbnailPath,
                publishedMs = it.publishedMs,
                favedAtMs = it.favedAtMs,
                imageCount = it.imageCount,
                videoCount = it.videoCount,
                linkCount = it.linkCount,
            )
        }
        val addedC = store.upsertCreatorsBulk(creators)
        val addedP = store.upsertPostsBulk(posts)
        "Importados +$addedC perfiles y +$addedP publicaciones (total en archivo: ${creators.size} / ${posts.size})"
    }

    fun hasActiveSession(): Boolean =
        client.cookieJar.hasSessionCookies(preferences.cachedSettings.normalizedBaseUrl)

    fun clearCacheAndCookies() {
        client.cookieJar.clearAllCookies()
        client.clearHttpCache()
    }
}
