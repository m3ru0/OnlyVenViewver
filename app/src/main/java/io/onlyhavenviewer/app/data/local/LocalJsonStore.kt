package io.onlyhavenviewer.app.data.local

import android.content.Context
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.data.model.FavoriteCreatorRecord
import io.onlyhavenviewer.app.data.model.FavoritePostRecord
import io.onlyhavenviewer.app.data.model.FeedSnapshot
import io.onlyhavenviewer.app.data.model.HistoryRecord
import io.onlyhavenviewer.app.data.model.PostSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

class LocalJsonStore(context: Context) {

    private val storeDir = File(context.filesDir, "onlyhaven_store").apply { mkdirs() }
    private val creatorsFile = File(storeDir, "favorite_creators.json")
    private val postsFile = File(storeDir, "favorite_posts.json")
    private val historyFile = File(storeDir, "history.json")
    private val feedFile = File(storeDir, "feed_cache.json")
    private val downloadsFile = File(storeDir, "downloads.json")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val mutex = Mutex()

    private val _favoriteCreators = MutableStateFlow(
        readInitial(creatorsFile, ListSerializer(FavoriteCreatorRecord.serializer()), emptyList())
    )
    val favoriteCreatorsFlow: StateFlow<List<FavoriteCreatorRecord>> = _favoriteCreators.asStateFlow()

    private val _favoritePosts = MutableStateFlow(
        readInitial(postsFile, ListSerializer(FavoritePostRecord.serializer()), emptyList())
    )
    val favoritePostsFlow: StateFlow<List<FavoritePostRecord>> = _favoritePosts.asStateFlow()

    private val _history = MutableStateFlow(
        readInitial(historyFile, ListSerializer(HistoryRecord.serializer()), emptyList())
    )
    val historyFlow: StateFlow<List<HistoryRecord>> = _history.asStateFlow()

    private val _feedSnapshot = MutableStateFlow(
        readInitial(feedFile, FeedSnapshot.serializer(), FeedSnapshot())
    )
    val feedSnapshotFlow: StateFlow<FeedSnapshot> = _feedSnapshot.asStateFlow()

    private val _downloads = MutableStateFlow(
        readInitial(downloadsFile, ListSerializer(DownloadRecord.serializer()), emptyList())
    )
    val downloadsFlow: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

    private fun <T> readInitial(file: File, serializer: KSerializer<T>, fallback: T): T {
        if (!file.exists() || file.length() == 0L) return fallback
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            json.decodeFromString(serializer, raw)
        }.getOrDefault(fallback)
    }

    private fun <T> writeAtomic(file: File, serializer: KSerializer<T>, value: T) {
        if (!storeDir.exists()) storeDir.mkdirs()
        val tmp = File(storeDir, "${file.name}.tmp")
        val serialized = json.encodeToString(serializer, value)
        tmp.writeText(serialized, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(serialized, Charsets.UTF_8)
            runCatching { tmp.delete() }
        }
    }

    suspend fun getFavoriteCreators(): List<FavoriteCreatorRecord> = withContext(Dispatchers.IO) {
        _favoriteCreators.value
    }

    suspend fun getFavoritePosts(): List<FavoritePostRecord> = withContext(Dispatchers.IO) {
        _favoritePosts.value
    }

    suspend fun isCreatorFavorite(key: String): Boolean =
        _favoriteCreators.value.any { it.key == key }

    suspend fun isPostFavorite(key: String): Boolean =
        _favoritePosts.value.any { it.key == key }

    suspend fun upsertCreatorFavorite(record: FavoriteCreatorRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = (listOf(record) + _favoriteCreators.value.filterNot { it.key == record.key })
                .sortedByDescending { it.favedAtMs }
            writeAtomic(creatorsFile, ListSerializer(FavoriteCreatorRecord.serializer()), next)
            _favoriteCreators.value = next
        }
    }

    suspend fun upsertCreatorsBulk(records: List<FavoriteCreatorRecord>): Int = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext 0
        mutex.withLock {
            val existingByKey = _favoriteCreators.value.associateBy { it.key }.toMutableMap()
            var added = 0
            for (item in records) {
                if (!existingByKey.containsKey(item.key)) added++
                val prev = existingByKey[item.key]
                existingByKey[item.key] = if (prev == null) item else item.copy(
                    favedAtMs = maxOf(prev.favedAtMs, item.favedAtMs),
                    postCount = item.postCount ?: prev.postCount,
                    imageCount = item.imageCount ?: prev.imageCount,
                    videoCount = item.videoCount ?: prev.videoCount,
                    updatedMs = maxOf(prev.updatedMs, item.updatedMs),
                    syncedFromAccount = prev.syncedFromAccount || item.syncedFromAccount,
                )
            }
            val next = existingByKey.values.sortedByDescending { it.favedAtMs }
            writeAtomic(creatorsFile, ListSerializer(FavoriteCreatorRecord.serializer()), next)
            _favoriteCreators.value = next
            added
        }
    }

    suspend fun removeCreatorFavorite(key: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _favoriteCreators.value.filterNot { it.key == key }
            writeAtomic(creatorsFile, ListSerializer(FavoriteCreatorRecord.serializer()), next)
            _favoriteCreators.value = next
        }
    }

    suspend fun upsertPostFavorite(record: FavoritePostRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = (listOf(record) + _favoritePosts.value.filterNot { it.key == record.key })
                .sortedByDescending { it.favedAtMs }
            writeAtomic(postsFile, ListSerializer(FavoritePostRecord.serializer()), next)
            _favoritePosts.value = next
        }
    }

    suspend fun upsertPostsBulk(records: List<FavoritePostRecord>): Int = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext 0
        mutex.withLock {
            val existingByKey = _favoritePosts.value.associateBy { it.key }.toMutableMap()
            var added = 0
            for (item in records) {
                if (!existingByKey.containsKey(item.key)) added++
                val prev = existingByKey[item.key]
                existingByKey[item.key] = if (prev == null) item else item.copy(
                    favedAtMs = maxOf(prev.favedAtMs, item.favedAtMs),
                    captionText = item.captionText.ifBlank { prev.captionText },
                    creatorName = item.creatorName?.takeIf { it.isNotBlank() } ?: prev.creatorName,
                    thumbnailPath = item.thumbnailPath.ifBlank { prev.thumbnailPath },
                    imageCount = maxOf(prev.imageCount, item.imageCount),
                    videoCount = maxOf(prev.videoCount, item.videoCount),
                    linkCount = maxOf(prev.linkCount, item.linkCount),
                    syncedFromAccount = prev.syncedFromAccount || item.syncedFromAccount,
                )
            }
            val next = existingByKey.values.sortedByDescending { it.favedAtMs }
            writeAtomic(postsFile, ListSerializer(FavoritePostRecord.serializer()), next)
            _favoritePosts.value = next
            added
        }
    }

    suspend fun removePostFavorite(key: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _favoritePosts.value.filterNot { it.key == key }
            writeAtomic(postsFile, ListSerializer(FavoritePostRecord.serializer()), next)
            _favoritePosts.value = next
        }
    }

    suspend fun upsertHistory(record: HistoryRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = (listOf(record) + _history.value.filterNot { it.key == record.key })
                .sortedByDescending { it.visitedAtMs }
                .take(MAX_HISTORY_ITEMS)
            writeAtomic(historyFile, ListSerializer(HistoryRecord.serializer()), next)
            _history.value = next
        }
    }

    suspend fun deleteHistoryItem(key: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _history.value.filterNot { it.key == key }
            writeAtomic(historyFile, ListSerializer(HistoryRecord.serializer()), next)
            _history.value = next
        }
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeAtomic(historyFile, ListSerializer(HistoryRecord.serializer()), emptyList())
            _history.value = emptyList()
        }
    }

    suspend fun saveFeedSnapshot(items: List<PostSummary>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val snapshot = FeedSnapshot(
                updatedAtMs = System.currentTimeMillis(),
                items = items.take(MAX_FEED_ITEMS),
            )
            writeAtomic(feedFile, FeedSnapshot.serializer(), snapshot)
            _feedSnapshot.value = snapshot
        }
    }

    suspend fun upsertDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val stamped = record.copy(updatedAtMs = System.currentTimeMillis())
            val next = (listOf(stamped) + _downloads.value.filterNot { it.id == stamped.id })
                .sortedByDescending { it.createdAtMs }
                .take(MAX_DOWNLOAD_RECORDS)
            writeAtomic(downloadsFile, ListSerializer(DownloadRecord.serializer()), next)
            _downloads.value = next
        }
    }

    suspend fun updateDownload(
        id: String,
        transform: (DownloadRecord) -> DownloadRecord,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _downloads.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return@withLock
            val updated = transform(current[idx]).copy(updatedAtMs = System.currentTimeMillis())
            val mutable = current.toMutableList()
            mutable[idx] = updated
            writeAtomic(downloadsFile, ListSerializer(DownloadRecord.serializer()), mutable)
            _downloads.value = mutable
        }
    }

    suspend fun removeDownload(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _downloads.value.filterNot { it.id == id }
            writeAtomic(downloadsFile, ListSerializer(DownloadRecord.serializer()), next)
            _downloads.value = next
        }
    }

    suspend fun clearFinishedDownloads() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val active = setOf(
                DownloadStatus.QUEUED,
                DownloadStatus.RESOLVING,
                DownloadStatus.DOWNLOADING,
                DownloadStatus.COMPRESSING,
                DownloadStatus.SAVING,
            )
            val next = _downloads.value.filter { it.status in active }
            writeAtomic(downloadsFile, ListSerializer(DownloadRecord.serializer()), next)
            _downloads.value = next
        }
    }

    companion object {
        private const val MAX_HISTORY_ITEMS = 300
        private const val MAX_FEED_ITEMS = 250
        private const val MAX_DOWNLOAD_RECORDS = 150
    }
}
