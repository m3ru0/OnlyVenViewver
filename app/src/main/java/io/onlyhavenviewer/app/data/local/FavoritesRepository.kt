package io.onlyhavenviewer.app.data.local

import android.content.Context
import io.onlyhavenviewer.app.data.model.CreatorProfile
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.FavoriteBackup
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.ProfileFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LocalLibraryState(
    val favoriteProfiles: List<CreatorProfile> = emptyList(),
    val profileFolders: List<ProfileFolder> = emptyList(),
    val favoritePosts: List<MediaPost> = emptyList(),
    val feedCache: List<MediaPost> = emptyList(),
    val downloadRecords: List<DownloadRecord> = emptyList(),
    val recentSearches: List<String> = emptyList()
)

/**
 * Atomic JSON file-backed storage (avoids KSP/Room overhead while preserving full reactivity).
 * Favorites are automatically indexed into per-profile folders alongside a unified grid.
 */
class FavoritesRepository(context: Context) {

    private val storageFile = File(context.applicationContext.filesDir, "ohv_library.json")
    private val tempFile = File(context.applicationContext.filesDir, "ohv_library.json.tmp")
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val _state = MutableStateFlow(LocalLibraryState())
    val state: StateFlow<LocalLibraryState> = _state.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!storageFile.exists()) return@withLock
            val parsed = runCatching {
                json.decodeFromString<LocalLibraryState>(storageFile.readText())
            }.getOrNull()
            if (parsed != null) {
                _state.value = parsed
            }
        }
    }

    private suspend fun mutate(transform: (LocalLibraryState) -> LocalLibraryState) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val updated = transform(_state.value)
                _state.value = updated
                persistLocked(updated)
            }
        }
    }

    private fun persistLocked(snapshot: LocalLibraryState) {
        val serialized = json.encodeToString(LocalLibraryState.serializer(), snapshot)
        tempFile.writeText(serialized)
        if (!tempFile.renameTo(storageFile)) {
            tempFile.copyTo(storageFile, overwrite = true)
            tempFile.delete()
        }
    }

    // ------------------- Favorite Profiles & Folders -------------------

    fun isFavoriteProfile(profileKey: String): Boolean =
        _state.value.favoriteProfiles.any { it.key == profileKey }

    suspend fun toggleFavoriteProfile(profile: CreatorProfile): Boolean {
        var added = false
        val now = System.currentTimeMillis()
        mutate { current ->
            val exists = current.favoriteProfiles.any { it.key == profile.key }
            if (exists) {
                added = false
                current.copy(
                    favoriteProfiles = current.favoriteProfiles.filterNot { it.key == profile.key }
                )
            } else {
                added = true
                val stamped = profile.copy(addedAtEpochMs = now)
                val folders = ensureFolder(current.profileFolders, stamped, now)
                current.copy(
                    favoriteProfiles = listOf(stamped) + current.favoriteProfiles,
                    profileFolders = folders
                )
            }
        }
        return added
    }

    suspend fun mergeRemoteProfiles(remote: List<CreatorProfile>): Int {
        if (remote.isEmpty()) return 0
        var addedCount = 0
        val now = System.currentTimeMillis()
        mutate { current ->
            val existingMap = current.favoriteProfiles.associateBy { it.key }.toMutableMap()
            var folders = current.profileFolders
            remote.forEach { profile ->
                val prev = existingMap[profile.key]
                if (prev == null) {
                    addedCount++
                    val stamped = profile.copy(addedAtEpochMs = now)
                    existingMap[profile.key] = stamped
                    folders = ensureFolder(folders, stamped, now)
                } else {
                    existingMap[profile.key] = prev.copy(
                        name = profile.name.ifBlank { prev.name },
                        avatarUrl = profile.avatarUrl ?: prev.avatarUrl,
                        postCount = maxOf(profile.postCount, prev.postCount),
                        updatedEpochMs = maxOf(profile.updatedEpochMs, prev.updatedEpochMs)
                    )
                }
            }
            current.copy(
                favoriteProfiles = existingMap.values.sortedByDescending { it.addedAtEpochMs },
                profileFolders = folders
            )
        }
        return addedCount
    }

    suspend fun updateFolderMeta(profileKey: String, displayTitle: String, note: String, pinned: Boolean) {
        val now = System.currentTimeMillis()
        mutate { current ->
            val updated = current.profileFolders.map { folder ->
                if (folder.profileKey == profileKey) {
                    folder.copy(
                        displayTitle = displayTitle.ifBlank { folder.profileName },
                        note = note,
                        pinned = pinned,
                        updatedAtEpochMs = now
                    )
                } else {
                    folder
                }
            }
            current.copy(profileFolders = updated)
        }
    }

    // ------------------- Favorite Posts (grouped by profile folder) -------------------

    fun isFavoritePost(postKey: String): Boolean =
        _state.value.favoritePosts.any { it.key == postKey }

    suspend fun toggleFavoritePost(post: MediaPost): Boolean {
        var added = false
        val now = System.currentTimeMillis()
        mutate { current ->
            val exists = current.favoritePosts.any { it.key == post.key }
            if (exists) {
                added = false
                current.copy(
                    favoritePosts = current.favoritePosts.filterNot { it.key == post.key }
                )
            } else {
                added = true
                val stamped = post.copy(savedAtEpochMs = now)
                val folders = ensureFolderFromPost(current.profileFolders, stamped, now)
                current.copy(
                    favoritePosts = listOf(stamped) + current.favoritePosts,
                    profileFolders = folders
                )
            }
        }
        return added
    }

    suspend fun mergeRemotePosts(remote: List<MediaPost>): Int {
        if (remote.isEmpty()) return 0
        var addedCount = 0
        val now = System.currentTimeMillis()
        mutate { current ->
            val existingMap = current.favoritePosts.associateBy { it.key }.toMutableMap()
            var folders = current.profileFolders
            remote.forEach { post ->
                val prev = existingMap[post.key]
                if (prev == null) {
                    addedCount++
                    val stamped = post.copy(savedAtEpochMs = now)
                    existingMap[post.key] = stamped
                    folders = ensureFolderFromPost(folders, stamped, now)
                } else if (!prev.detailLoaded && post.detailLoaded) {
                    existingMap[post.key] = post.copy(savedAtEpochMs = prev.savedAtEpochMs)
                }
            }
            current.copy(
                favoritePosts = existingMap.values.sortedByDescending { it.savedAtEpochMs },
                profileFolders = folders
            )
        }
        return addedCount
    }

    // ------------------- Chronological Feed Cache -------------------

    suspend fun replaceFeedCache(posts: List<MediaPost>, maxItems: Int = 400) {
        val sorted = posts
            .distinctBy { it.key }
            .sortedWith(compareByDescending<MediaPost> { it.publishedEpochMs }.thenByDescending { it.id })
            .take(maxItems)
        mutate { current -> current.copy(feedCache = sorted) }
    }

    // ------------------- Search History -------------------

    suspend fun addRecentSearch(query: String, maxHistory: Int = 15) {
        val clean = query.trim()
        if (clean.isBlank()) return
        mutate { current ->
            val next = listOf(clean) + current.recentSearches.filterNot { it.equals(clean, ignoreCase = true) }
            current.copy(recentSearches = next.take(maxHistory))
        }
    }

    suspend fun clearRecentSearches() {
        mutate { it.copy(recentSearches = emptyList()) }
    }

    // ------------------- Download Tracking (consumed by Block 4) -------------------

    suspend fun upsertDownloadRecord(record: DownloadRecord) {
        val now = System.currentTimeMillis()
        mutate { current ->
            val updated = current.downloadRecords.toMutableList()
            val idx = updated.indexOfFirst { it.id == record.id }
            val stamped = record.copy(updatedAtEpochMs = now)
            if (idx >= 0) {
                updated[idx] = stamped
            } else {
                updated.add(
                    0,
                    stamped.copy(createdAtEpochMs = if (stamped.createdAtEpochMs > 0L) stamped.createdAtEpochMs else now)
                )
            }
            current.copy(downloadRecords = updated.take(300))
        }
    }

    suspend fun removeDownloadRecord(id: String) {
        mutate { current ->
            current.copy(downloadRecords = current.downloadRecords.filterNot { it.id == id })
        }
    }

    // ------------------- Backup Export / Import -------------------

    fun exportBackupJson(): String {
        val snap = _state.value
        val backup = FavoriteBackup(
            version = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            profiles = snap.favoriteProfiles,
            folders = snap.profileFolders,
            posts = snap.favoritePosts,
            recentSearches = snap.recentSearches
        )
        return Json { prettyPrint = true; encodeDefaults = true }
            .encodeToString(FavoriteBackup.serializer(), backup)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = runCatching {
        val backup = json.decodeFromString<FavoriteBackup>(rawJson)
        val pAdded = mergeRemoteProfiles(backup.profiles)
        val postAdded = mergeRemotePosts(backup.posts)
        mutate { current ->
            val folderMap = current.profileFolders.associateBy { it.profileKey }.toMutableMap()
            backup.folders.forEach { folderMap.putIfAbsent(it.profileKey, it) }
            val searches = (current.recentSearches + backup.recentSearches).distinct().take(15)
            current.copy(profileFolders = folderMap.values.toList(), recentSearches = searches)
        }
        pAdded + postAdded
    }

    // ------------------- Helpers -------------------

    private fun ensureFolder(
        existing: List<ProfileFolder>,
        profile: CreatorProfile,
        now: Long
    ): List<ProfileFolder> {
        if (existing.any { it.profileKey == profile.key }) {
            return existing.map {
                if (it.profileKey == profile.key && it.coverUrl == null && profile.avatarUrl != null) {
                    it.copy(coverUrl = profile.avatarUrl)
                } else it
            }
        }
        return listOf(
            ProfileFolder(
                profileKey = profile.key,
                profileName = profile.name,
                displayTitle = profile.name,
                coverUrl = profile.avatarUrl,
                updatedAtEpochMs = now
            )
        ) + existing
    }

    private fun ensureFolderFromPost(
        existing: List<ProfileFolder>,
        post: MediaPost,
        now: Long
    ): List<ProfileFolder> {
        if (existing.any { it.profileKey == post.profileKey }) return existing
        return listOf(
            ProfileFolder(
                profileKey = post.profileKey,
                profileName = post.profileName,
                displayTitle = post.profileName,
                coverUrl = post.profileAvatarUrl ?: post.primaryPreviewUrl,
                updatedAtEpochMs = now
            )
        ) + existing
    }

    /** Utility query for UI: favorite posts grouped by profile folder key. */
    fun postsGroupedByFolder(): Map<String, List<MediaPost>> =
        _state.value.favoritePosts.groupBy { it.profileKey }
}
