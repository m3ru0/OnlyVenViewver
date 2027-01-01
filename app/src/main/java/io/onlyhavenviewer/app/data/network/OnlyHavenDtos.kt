package io.onlyhavenviewer.app.data.network

import android.net.Uri
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.ExternalLinkItem
import io.onlyhavenviewer.app.data.model.LinkHostType
import io.onlyhavenviewer.app.data.model.MediaImageItem
import io.onlyhavenviewer.app.data.model.MediaVideoItem
import io.onlyhavenviewer.app.data.model.PostSummary
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val TITLE_MAX_LENGTH = 100
private val WHITESPACE = Regex("""\s+""")
private val PLAIN_URL_REGEX = Regex("""https?://[^\s<>"'\)\]]+""")

@Serializable
data class OhCreatorsPageDto(
    val total: Int = 0,
    val creators: List<OhCreatorRowDto> = emptyList(),
)

@Serializable
data class OhCreatorRowDto(
    val id: String,
    val name: String = "",
    val service: String,
    val displayName: String? = null,
) {
    fun toSummary(): CreatorSummary {
        val shownName = displayName?.takeIf { it.isNotBlank() } ?: name.ifBlank { id }
        val handle = name.takeIf { it.isNotBlank() && it != shownName }
        return CreatorSummary(
            service = service,
            id = id,
            name = shownName,
            handle = handle,
        )
    }
}

@Serializable
data class OhCreatorProfileDto(
    val id: String,
    val name: String = "",
    val service: String,
    val displayName: String? = null,
    val updated: Long = 0L,
    val contentUpdated: Long = 0L,
    val bookmarked: Long = 0L,
    val postCount: Int? = null,
    val videoCount: Int? = null,
    val imageCount: Int? = null,
    val gender: String? = null,
    val communityTags: List<OhCommunityTagDto> = emptyList(),
) {
    fun toSummary(): CreatorSummary {
        val shownName = displayName?.takeIf { it.isNotBlank() } ?: name.ifBlank { id }
        val handle = name.takeIf { it.isNotBlank() && it != shownName }
        val lastUpdatedSec = contentUpdated.takeIf { it > 0L } ?: updated
        return CreatorSummary(
            service = service,
            id = id,
            name = shownName,
            handle = handle,
            indexedMs = if (updated > 0L) updated * 1000L else 0L,
            updatedMs = if (lastUpdatedSec > 0L) lastUpdatedSec * 1000L else 0L,
            bookmarkedCount = bookmarked.coerceAtLeast(0L),
            postCount = postCount,
            imageCount = imageCount,
            videoCount = videoCount,
            gender = gender,
        )
    }

    fun toCreatorDetail(): CreatorDetail = CreatorDetail(
        summary = toSummary(),
        tags = communityTags.mapNotNull { it.label.trim().takeIf(String::isNotEmpty) }.distinct(),
    )
}

@Serializable
data class OhCommunityTagDto(
    val label: String = "",
)

@Serializable
data class OhCreatorPostsPageDto(
    val posts: List<OhPostListItemDto> = emptyList(),
)

@Serializable
data class OhPostListItemDto(
    val id: String,
    val title: String? = null,
    val captionText: String? = null,
    val published: Long = 0L,
    val attachments: List<OhPostAttachmentDto> = emptyList(),
) {
    fun hasImageOrVideo(): Boolean = attachments.any { it.isImage() || it.isVideo() }

    fun hasImages(): Boolean = attachments.any { it.isImage() }

    fun toSummary(
        service: String,
        creatorId: String,
        creatorName: String?,
        baseUrl: String,
        cdnUrl: String,
    ): PostSummary {
        val dateMs = if (published > 0L) published * 1000L else 0L
        val cleanTitle = formatPostTitle(title, captionText, id)
        val firstThumb = attachments.firstOrNull { it.isImage() }?.toMediaUrl(cdnUrl)
            ?: "/creator/$service/$creatorId/avatar.webp"
        val links = extractExternalLinks(captionText, baseUrl)

        return PostSummary(
            service = service,
            creatorId = creatorId,
            postId = id,
            title = cleanTitle,
            creatorName = creatorName,
            captionText = captionText?.trim().orEmpty(),
            publishedMs = dateMs,
            thumbnailPath = firstThumb,
            imageCount = attachments.count { it.isImage() },
            videoCount = attachments.count { it.isVideo() },
            linkCount = links.size,
        )
    }
}

@Serializable
data class OhPostDetailDto(
    val id: String? = null,
    val title: String? = null,
    val captionText: String? = null,
    val published: Long = 0L,
    val attachments: List<OhPostAttachmentDto> = emptyList(),
) {
    fun toImageItems(cdnUrl: String): List<MediaImageItem> = attachments
        .filter { it.isImage() }
        .mapNotNull { att ->
            val mediaUrl = att.toMediaUrl(cdnUrl, "jpg")
            if (mediaUrl.isBlank()) return@mapNotNull null
            MediaImageItem(
                url = mediaUrl,
                name = att.displayFileName("jpg"),
                isGif = att.kind.equals("gif", ignoreCase = true) ||
                    att.mimeType.contains("gif", ignoreCase = true),
            )
        }

    fun toVideoItems(cdnUrl: String): List<MediaVideoItem> = attachments
        .filter { it.isVideo() }
        .mapNotNull { att ->
            val mediaUrl = att.toMediaUrl(cdnUrl, "mp4")
            if (mediaUrl.isBlank()) return@mapNotNull null
            val fileName = att.displayFileName("mp4")
            MediaVideoItem(
                url = mediaUrl,
                name = fileName,
                extension = fileName.substringAfterLast('.', "mp4").lowercase(),
            )
        }
}

@Serializable
data class OhPostAttachmentDto(
    val sha256: String = "",
    val kind: String = "",
    val mimeType: String = "",
    val name: String? = null,
    val url: String? = null,
    val path: String? = null,
    val server: String? = null,
    val variants: List<OhVariantDto>? = null,
) {
    fun isImage(): Boolean {
        val k = kind.lowercase()
        if (k == "image" || k == "gif") return true
        val mime = mimeType.lowercase()
        if (mime.startsWith("image/")) return true
        val ext = displayFileName("").substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "webp", "gif", "avif")
    }

    fun isVideo(): Boolean {
        val k = kind.lowercase()
        if (k == "video") return true
        val mime = mimeType.lowercase()
        if (mime.startsWith("video/")) return true
        val ext = displayFileName("").substringAfterLast('.', "").lowercase()
        return ext in setOf("mp4", "webm", "mov", "m4v", "mkv", "m3u8")
    }

    fun displayFileName(defaultExt: String = "jpg"): String =
        variants?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }
            ?: path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: url?.substringBefore('?')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: if (defaultExt.isBlank()) "original" else "original.${extensionFromMime(defaultExt)}"

    fun toMediaUrl(cdnUrl: String, defaultExt: String = "jpg"): String {
        val directUrl = url?.trim().orEmpty()
        if (directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
            return directUrl
        }
        if (sha256.isNotBlank()) {
            return "$cdnUrl/media/$sha256/${displayFileName(defaultExt)}"
        }
        val cleanPath = path?.trim().orEmpty()
        if (cleanPath.isNotBlank()) {
            val base = server?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http") } ?: cdnUrl
            val normalizedPath = if (cleanPath.startsWith("/")) cleanPath else "/$cleanPath"
            return "$base$normalizedPath"
        }
        return ""
    }

    private fun extensionFromMime(defaultExt: String): String {
        val raw = mimeType.substringAfter('/', "").substringBefore(';').trim().lowercase()
        return when {
            raw == "jpeg" -> "jpg"
            raw == "quicktime" -> "mov"
            raw.isNotBlank() && !raw.contains('/') -> raw
            kind.equals("gif", ignoreCase = true) -> "gif"
            else -> defaultExt
        }
    }
}

@Serializable
data class OhVariantDto(
    val name: String = "",
)

@Serializable
data class OhAccountFavoritesDto(
    val creators: List<OhCreatorRowDto> = emptyList(),
    val posts: List<OhAccountFavoritePostDto> = emptyList(),
)

@Serializable
data class OhAccountFavoritePostDto(
    val service: String = "",
    val creatorId: String = "",
    val user: String = "",
    val id: String = "",
    val postId: String = "",
    val title: String? = null,
    val captionText: String? = null,
    val creatorName: String? = null,
    val published: Long = 0L,
    val thumbnail: String? = null,
)

internal fun formatPostTitle(title: String?, captionText: String?, postId: String): String =
    title?.trim()?.takeIf { it.isNotEmpty() }
        ?: captionText?.trim()?.replace(WHITESPACE, " ")?.take(TITLE_MAX_LENGTH)?.takeIf { it.isNotEmpty() }
        ?: "Post $postId"

internal fun extractExternalLinks(rawText: String?, baseUrl: String): List<ExternalLinkItem> {
    if (rawText.isNullOrBlank()) return emptyList()
    val hostOfBase = baseUrl.toHttpUrlOrNull()?.host?.lowercase()?.removePrefix("www.")
    val seen = LinkedHashSet<String>()
    val results = mutableListOf<ExternalLinkItem>()

    for (match in PLAIN_URL_REGEX.findAll(rawText)) {
        val cleaned = match.value.trim().trimEnd('.', ',', ';', ')', ']', '>', '\'')
        val parsed = cleaned.toHttpUrlOrNull() ?: continue
        if (parsed.scheme != "http" && parsed.scheme != "https") continue
        val lowerHost = parsed.host.lowercase()
        if (
            hostOfBase != null && (
                lowerHost == hostOfBase ||
                    lowerHost == "img.$hostOfBase" ||
                    lowerHost == "cdn.$hostOfBase"
                )
        ) {
            continue
        }
        if (!seen.add(cleaned)) continue

        val hostType = classifyLinkHost(cleaned, lowerHost)
        val label = parsed.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() }
            ?.let { Uri.decode(it) }
            ?: parsed.host
        results.add(ExternalLinkItem(url = cleaned, label = label.take(90), hostType = hostType))
    }

    return results.sortedBy {
        when (it.hostType) {
            LinkHostType.DIRECT_VIDEO -> 0
            LinkHostType.CATBOX -> 1
            LinkHostType.PIXELDRAIN -> 2
            LinkHostType.MEDIAFIRE -> 3
            LinkHostType.DRIVE -> 4
            LinkHostType.GOFILE -> 5
            LinkHostType.MEGA -> 6
            LinkHostType.OTHER -> 7
        }
    }
}

fun classifyLinkHost(url: String, lowerHost: String? = null): LinkHostType {
    val host = lowerHost ?: url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
    val pathNoQuery = url.substringBefore('?').lowercase()
    return when {
        host.contains("mediafire.com") -> LinkHostType.MEDIAFIRE
        host == "mega.nz" || host.endsWith(".mega.nz") ||
            host == "mega.co.nz" || host.endsWith(".mega.co.nz") -> LinkHostType.MEGA
        pathNoQuery.endsWith(".mp4") || pathNoQuery.endsWith(".webm") ||
            pathNoQuery.endsWith(".mov") || pathNoQuery.endsWith(".m4v") ||
            pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".mkv") -> LinkHostType.DIRECT_VIDEO
        host.contains("catbox.moe") -> LinkHostType.CATBOX
        host.contains("pixeldrain.com") -> LinkHostType.PIXELDRAIN
        host.contains("gofile.io") -> LinkHostType.GOFILE
        host.contains("drive.google.com") || host.contains("drive.usercontent.google.com") -> LinkHostType.DRIVE
        else -> LinkHostType.OTHER
    }
}
