package io.onlyhavenviewer.app.data.repository

import io.onlyhavenviewer.app.data.local.AppDatabase
import io.onlyhavenviewer.app.data.local.FavoriteCreatorEntity
import io.onlyhavenviewer.app.data.local.FavoritePostEntity
import io.onlyhavenviewer.app.data.local.HistoryEntity
import io.onlyhavenviewer.app.data.model.BackupCreator
import io.onlyhavenviewer.app.data.model.BackupPost
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.FavoritesBackup
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.network.OnlyHavenClient
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.flow.Flow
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
    private val db: AppDatabase,
    val preferences: AppPreferences,
) {
    private val postPreviewCache = ConcurrentHashMap<String, PostSummary>()
    private val videoSessionCache = ConcurrentHashMap<String, Pair<String, String>>()

    val favoriteCreatorsFlow: Flow<List<FavoriteCreatorEntity>> = db.favoriteCreatorDao().observeAll()
    val favoritePostsFlow: Flow<List<FavoritePostEntity>> = db.favoritePostDao().observeAll()
    val favoriteCreatorKeysFlow: Flow<List<String>> = db.favoriteCreatorDao().observeAllKeys()
    val favoritePostKeysFlow: Flow<List<String>> = db.favoritePostDao().observeAllKeys()
    val historyFlow: Flow<List<HistoryEntity>> = db.historyDao().observeRecent()

    fun observeIsCreatorFavorite(key: String): Flow<Boolean> =
        db.favoriteCreatorDao().observeIsFavorite(key)

    fun observeIsPostFavorite(key: String): Flow<Boolean> =
        db.favoritePostDao().observeIsFavorite(key)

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

    suspend fun toggleCreatorFavorite(creator: CreatorSummary): String {
        val exists = db.favoriteCreatorDao().exists(creator.key)
        if (exists) {
            db.favoriteCreatorDao().deleteByKey(creator.key)
            return "Creador eliminado de favoritos"
        }
        db.favoriteCreatorDao().upsert(
            FavoriteCreatorEntity(
                key = creator.key,
                service = creator.service,
                creatorId = creator.id,
                name = creator.name,
                handle = creator.handle,
                avatarPath = creator.avatarPath,
                favedAtMs = System.currentTimeMillis(),
            )
        )
        return "Creador guardado en favoritos"
    }

    suspend fun togglePostFavorite(post: PostSummary): String {
        val exists = db.favoritePostDao().exists(post.key)
        if (exists) {
            db.favoritePostDao().deleteByKey(post.key)
            return "Post eliminado de favoritos"
        }
        db.favoritePostDao().upsert(
            FavoritePostEntity(
                key = post.key,
                service = post.service,
                creatorId = post.creatorId,
                postId = post.postId,
                title = post.title,
                creatorName = post.creatorName,
                thumbnailPath = post.thumbnailPath,
                publishedMs = post.publishedMs,
                favedAtMs = System.currentTimeMillis(),
                imageCount = post.imageCount,
                videoCount = post.videoCount,
                linkCount = post.linkCount,
            )
        )
        return "Post guardado en favoritos"
    }

    suspend fun recordCreatorVisit(creator: CreatorSummary) {
        db.historyDao().upsert(
            HistoryEntity(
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
        db.historyDao().upsert(
            HistoryEntity(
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

    suspend fun deleteHistoryItem(key: String) = db.historyDao().deleteByKey(key)

    suspend fun clearHistory() = db.historyDao().clearAll()

    suspend fun exportFavoritesJson(): String {
        val creators = db.favoriteCreatorDao().getAll().map {
            BackupCreator(it.service, it.creatorId, it.name, it.handle, it.avatarPath, it.favedAtMs)
        }
        val posts = db.favoritePostDao().getAll().map {
            BackupPost(
                it.service, it.creatorId, it.postId, it.title, it.creatorName,
                it.thumbnailPath, it.publishedMs, it.favedAtMs,
                it.imageCount, it.videoCount, it.linkCount,
            )
        }
        val backup = FavoritesBackup(
            version = 1,
            exportedAtMs = System.currentTimeMillis(),
            creators = creators,
            posts = posts,
        )
        return client.json.encodeToString(FavoritesBackup.serializer(), backup)
    }

    suspend fun importFavoritesJson(raw: String): Result<String> = runCatching {
        val backup = client.json.decodeFromString(FavoritesBackup.serializer(), raw)
        val creators = backup.creators.map {
            FavoriteCreatorEntity(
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
            FavoritePostEntity(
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
        if (creators.isNotEmpty()) db.favoriteCreatorDao().upsertAll(creators)
        if (posts.isNotEmpty()) db.favoritePostDao().upsertAll(posts)
        "Importados ${creators.size} creadores y ${posts.size} posts"
    }

    fun clearCacheAndCookies() {
        client.cookieJar.clearAllCookies()
        client.clearHttpCache()
    }
}
