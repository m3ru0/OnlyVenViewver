package io.onlyhavenviewer.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    IMAGE,
    GIF,
    VIDEO,
    AUDIO,
    LINK
}

@Serializable
enum class ProfileSort(val queryKey: String, val label: String) {
    RECENT("recent", "Recientes"),
    POPULAR("popular", "Populares"),
    FAVORITES("favorites", "Favoritos"),
    NAME("name", "A–Z")
}

@Serializable
enum class PostMediaFilter(val queryKey: String, val label: String) {
    ALL("all", "Todo"),
    IMAGES("image", "Imágenes"),
    VIDEOS("video", "Videos"),
    GIFS("gif", "GIFs"),
    LINKS("link", "Enlaces")
}

@Serializable
data class CreatorProfile(
    val id: String,
    val name: String,
    val service: String = "onlyhaven",
    val profileUrl: String,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val bio: String = "",
    val postCount: Int = 0,
    val updatedEpochMs: Long = 0L,
    val tags: List<String> = emptyList(),
    val addedAtEpochMs: Long = 0L
) {
    /** Stable folder & map key shared across favorites, folders and download prefixes. */
    val key: String
        get() = "${service.lowercase().trim()}:${id.trim()}"
}

@Serializable
data class MediaItem(
    val id: String,
    val url: String,
    val previewUrl: String? = null,
    val type: MediaType = MediaType.IMAGE,
    val title: String = "",
    val extension: String = "",
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val isExternal: Boolean = false,
    val originalHost: String? = null,
    val referer: String? = null
)

@Serializable
data class MediaPost(
    val id: String,
    val profileKey: String,
    val profileId: String,
    val profileName: String,
    val profileService: String = "onlyhaven",
    val profileAvatarUrl: String? = null,
    val postUrl: String,
    val title: String,
    val description: String = "",
    val coverUrl: String? = null,
    val publishedEpochMs: Long = 0L,
    val publishedLabel: String = "",
    val mediaCount: Int = 0,
    val videoCount: Int = 0,
    val items: List<MediaItem> = emptyList(),
    val externalLinks: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val detailLoaded: Boolean = false,
    val savedAtEpochMs: Long = 0L
) {
    val key: String
        get() = "${profileKey}:${id.trim()}"

    val hasVideo: Boolean
        get() = videoCount > 0 || items.any { it.type == MediaType.VIDEO }

    val primaryPreviewUrl: String?
        get() = coverUrl
            ?: items.firstOrNull { !it.previewUrl.isNullOrBlank() }?.previewUrl
            ?: items.firstOrNull { it.type == MediaType.IMAGE || it.type == MediaType.GIF }?.url
}

@Serializable
data class ProfileFolder(
    val profileKey: String,
    val profileName: String,
    val displayTitle: String = profileName,
    val coverUrl: String? = null,
    val note: String = "",
    val pinned: Boolean = false,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val hasNextPage: Boolean,
    val nextPageUrl: String? = null
)

@Serializable
data class ResolvedMedia(
    val directUrl: String,
    val type: MediaType,
    val mimeType: String? = null,
    val sizeBytes: Long = 0L,
    val fileNameHint: String? = null,
    val referer: String? = null,
    val isHls: Boolean = false
)

@Serializable
data class SyncSummary(
    val profilesFetched: Int,
    val newProfilesAdded: Int,
    val postsFetched: Int,
    val newPostsAdded: Int,
    val syncedAtEpochMs: Long
)

@Serializable
data class FavoriteBackup(
    val version: Int = 1,
    val exportedAtEpochMs: Long,
    val profiles: List<CreatorProfile> = emptyList(),
    val folders: List<ProfileFolder> = emptyList(),
    val posts: List<MediaPost> = emptyList(),
    val recentSearches: List<String> = emptyList()
)
