package io.onlyhavenviewer.app.data.model

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class ServiceFilterOption(val apiValue: String?, val label: String) {
    ALL(null, "Todos"),
    ONLYFANS("onlyfans", "OnlyFans"),
    FANSLY("fansly", "Fansly"),
    PATREON("patreon", "Patreon"),
}

enum class GenderFilterOption(val apiValue: String?, val label: String) {
    ALL(null, "Todos"),
    WOMAN("woman", "Mujer"),
    MAN("man", "Hombre"),
    TRANS_WOMAN("trans_woman", "Mujer trans"),
    TRANS_MAN("trans_man", "Hombre trans"),
    NONBINARY("nonbinary", "No binario"),
    GROUP("group", "Grupo"),
    UNCATEGORIZED("uncategorized", "Sin categoría"),
}

enum class SortOption(val apiValue: String, val label: String) {
    BOOKMARKED("bookmarked", "Favoritos"),
    INDEXED("indexed", "Recién indexado"),
    UPDATED("updated", "Actualizado"),
    NAME("name", "Nombre"),
    SERVICE("service", "Servicio"),
    DM_COUNT("dm_count", "DM count"),
    POST_COUNT("post_count", "Más posts"),
}

enum class ContentFilterOption(val apiValue: String?, val label: String) {
    ALL(null, "Todos"),
    IMPORTED("imported", "Con contenido"),
    EMPTY("empty", "Sin contenido"),
}

data class ExploreFilter(
    val service: ServiceFilterOption = ServiceFilterOption.ALL,
    val gender: GenderFilterOption = GenderFilterOption.ALL,
    val sort: SortOption = SortOption.BOOKMARKED,
    val content: ContentFilterOption = ContentFilterOption.ALL,
    val tag: String = "",
) {
    val activeFilterCount: Int
        get() = listOf(
            service != ServiceFilterOption.ALL,
            gender != GenderFilterOption.ALL,
            sort != SortOption.BOOKMARKED,
            content != ContentFilterOption.ALL,
            tag.isNotBlank(),
        ).count { it }
}

enum class LinkHostType(val label: String) {
    DIRECT_VIDEO("VIDEO DIRECTO"),
    MEDIAFIRE("MEDIAFIRE"),
    MEGA("MEGA"),
    PIXELDRAIN("PIXELDRAIN"),
    GOFILE("GOFILE"),
    CATBOX("CATBOX"),
    DRIVE("GOOGLE DRIVE"),
    OTHER("ENLACE"),
}

data class ExternalLinkItem(
    val url: String,
    val label: String,
    val hostType: LinkHostType,
)

data class ResolvedExternalMedia(
    val originalUrl: String,
    val playUrl: String? = null,
    val downloadUrl: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val contentLengthBytes: Long = -1L,
    val headers: Map<String, String> = emptyMap(),
    val hostType: LinkHostType = LinkHostType.OTHER,
    val requiresBrowser: Boolean = false,
    val note: String? = null,
) {
    val isPlayableVideo: Boolean
        get() = !playUrl.isNullOrBlank() && (
            mimeType?.startsWith("video/", ignoreCase = true) == true ||
                playUrl.substringBefore('?').lowercase().let { p ->
                    p.endsWith(".mp4") || p.endsWith(".webm") || p.endsWith(".mov") ||
                        p.endsWith(".m4v") || p.endsWith(".m3u8") || p.endsWith(".mkv")
                } ||
                hostType == LinkHostType.DIRECT_VIDEO
            )
}

data class MediaImageItem(
    val url: String,
    val name: String? = null,
    val isGif: Boolean = false,
)

data class MediaVideoItem(
    val url: String,
    val name: String,
    val extension: String,
)

data class CreatorSummary(
    val service: String,
    val id: String,
    val name: String,
    val handle: String? = null,
    val indexedMs: Long = 0L,
    val updatedMs: Long = 0L,
    val bookmarkedCount: Long = 0L,
    val postCount: Int? = null,
    val imageCount: Int? = null,
    val videoCount: Int? = null,
    val gender: String? = null,
) {
    val key: String get() = "$service:$id"
    val avatarPath: String get() = "/creator/$service/$id/avatar.webp"
    val headerPath: String get() = "/creator/$service/$id/header.webp"
    val serviceLabel: String get() = serviceDisplayName(service)
}

data class CreatorDetail(
    val summary: CreatorSummary,
    val tags: List<String> = emptyList(),
)

@Serializable
data class PostSummary(
    val service: String,
    val creatorId: String,
    val postId: String,
    val title: String,
    val creatorName: String? = null,
    val captionText: String = "",
    val publishedMs: Long = 0L,
    val thumbnailPath: String = "",
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
) {
    val key: String get() = "$service:$creatorId:$postId"
    val creatorKey: String get() = "$service:$creatorId"
    val serviceLabel: String get() = serviceDisplayName(service)
    val hasMedia: Boolean get() = imageCount > 0 || videoCount > 0
}

data class PostDetail(
    val summary: PostSummary,
    val images: List<MediaImageItem>,
    val videos: List<MediaVideoItem>,
    val externalLinks: List<ExternalLinkItem>,
)

@Serializable
data class FavoriteCreatorRecord(
    val key: String,
    val service: String,
    val creatorId: String,
    val name: String,
    val handle: String? = null,
    val avatarPath: String,
    val favedAtMs: Long,
    val postCount: Int? = null,
    val imageCount: Int? = null,
    val videoCount: Int? = null,
    val updatedMs: Long = 0L,
    val syncedFromAccount: Boolean = false,
) {
    val serviceLabel: String get() = serviceDisplayName(service)

    fun toSummary(): CreatorSummary = CreatorSummary(
        service = service,
        id = creatorId,
        name = name,
        handle = handle,
        updatedMs = updatedMs,
        postCount = postCount,
        imageCount = imageCount,
        videoCount = videoCount,
    )
}

@Serializable
data class FavoritePostRecord(
    val key: String,
    val service: String,
    val creatorId: String,
    val postId: String,
    val title: String,
    val creatorName: String? = null,
    val thumbnailPath: String,
    val captionText: String = "",
    val publishedMs: Long = 0L,
    val favedAtMs: Long,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
    val syncedFromAccount: Boolean = false,
) {
    val creatorKey: String get() = "$service:$creatorId"
    val displayCreatorName: String get() = creatorName?.takeIf { it.isNotBlank() } ?: creatorId
    val serviceLabel: String get() = serviceDisplayName(service)

    fun toSummary(): PostSummary = PostSummary(
        service = service,
        creatorId = creatorId,
        postId = postId,
        title = title,
        creatorName = creatorName,
        captionText = captionText,
        publishedMs = publishedMs,
        thumbnailPath = thumbnailPath,
        imageCount = imageCount,
        videoCount = videoCount,
        linkCount = linkCount,
    )
}

data class FavoritePostFolder(
    val creatorKey: String,
    val service: String,
    val creatorId: String,
    val creatorName: String,
    val avatarPath: String,
    val posts: List<FavoritePostRecord>,
) {
    val serviceLabel: String get() = serviceDisplayName(service)
    val count: Int get() = posts.size
    val latestFavedMs: Long get() = posts.maxOfOrNull { it.favedAtMs } ?: 0L
}

@Serializable
data class HistoryRecord(
    val key: String,
    val type: String, // "creator" o "post"
    val service: String,
    val creatorId: String,
    val postId: String? = null,
    val title: String,
    val subtitle: String,
    val thumbnailPath: String,
    val visitedAtMs: Long,
) {
    val serviceLabel: String get() = serviceDisplayName(service)
}

@Serializable
data class FeedSnapshot(
    val updatedAtMs: Long = 0L,
    val items: List<PostSummary> = emptyList(),
)

@Serializable
enum class DownloadStatus {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    COMPRESSING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Serializable
data class DownloadRecord(
    val id: String,
    val workId: String? = null,
    val url: String,
    val displayFileName: String,
    val creatorName: String,
    val creatorId: String,
    val isVideo: Boolean,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val compressedBytes: Long = -1L,
    val wasCompressed: Boolean = false,
    val outputLocationLabel: String? = null,
    val outputUri: String? = null,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class AccountSyncResult(
    val loggedIn: Boolean,
    val creatorsAdded: Int,
    val postsAdded: Int,
    val message: String,
)

@Serializable
data class FavoritesBackup(
    val version: Int = 2,
    val exportedAtMs: Long,
    val creators: List<BackupCreator> = emptyList(),
    val posts: List<BackupPost> = emptyList(),
)

@Serializable
data class BackupCreator(
    val service: String,
    val creatorId: String,
    val name: String,
    val handle: String? = null,
    val avatarPath: String,
    val favedAtMs: Long,
)

@Serializable
data class BackupPost(
    val service: String,
    val creatorId: String,
    val postId: String,
    val title: String,
    val creatorName: String? = null,
    val thumbnailPath: String,
    val publishedMs: Long,
    val favedAtMs: Long,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val linkCount: Int = 0,
)

fun serviceDisplayName(service: String): String = when (service.lowercase()) {
    "onlyfans" -> "OnlyFans"
    "fansly" -> "Fansly"
    "patreon" -> "Patreon"
    else -> service.replaceFirstChar { it.uppercase() }
}

fun resolveMediaUrl(
    pathOrUrl: String,
    baseUrl: String,
    imgUrl: String,
    cdnUrl: String,
): String {
    if (pathOrUrl.isBlank()) return ""
    if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) return pathOrUrl
    return when {
        pathOrUrl.startsWith("/creator/") -> "$imgUrl$pathOrUrl"
        pathOrUrl.startsWith("/media/") -> "$cdnUrl$pathOrUrl"
        pathOrUrl.startsWith("/") -> "$baseUrl$pathOrUrl"
        else -> "$baseUrl/$pathOrUrl"
    }
}

sealed interface DeepLinkTarget {
    data class Creator(val service: String, val creatorId: String) : DeepLinkTarget
    data class Post(val service: String, val creatorId: String, val postId: String) : DeepLinkTarget
}

fun parseOnlyHavenUrl(rawUrl: String): DeepLinkTarget? {
    val parsed = rawUrl.toHttpUrlOrNull() ?: return null
    val segments = parsed.pathSegments.filter { it.isNotBlank() }
    val creatorsIdx = segments.indexOf("creators")
    if (creatorsIdx < 0) return null
    val service = segments.getOrNull(creatorsIdx + 1)?.lowercase() ?: return null
    if (service !in setOf("onlyfans", "fansly", "patreon")) return null
    val creatorId = segments.getOrNull(creatorsIdx + 2) ?: return null
    val maybePost = segments.getOrNull(creatorsIdx + 3)
    val postId = segments.getOrNull(creatorsIdx + 4)
    return if (maybePost == "post" && !postId.isNullOrBlank()) {
        DeepLinkTarget.Post(service = service, creatorId = creatorId, postId = postId)
    } else {
        DeepLinkTarget.Creator(service = service, creatorId = creatorId)
    }
}
