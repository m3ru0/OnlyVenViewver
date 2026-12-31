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
        .map { att ->
            MediaImageItem(
                url = att.toMediaUrl(cdnUrl),
                name = att.displayFileName("jpg"),
                isGif = att.kind.equals("gif", ignoreCase = true) ||
                    att.mimeType.contains("gif", ignoreCase = true),
            )
        }

    // Dto.kt de referencia solo declara image/gif; se incluye video de forma defensiva
    fun toVideoItems(cdnUrl: String): List<MediaVideoItem> = attachments
        .filter { it.isVideo() }
        .map { att ->
            val fileName = att.displayFileName("mp4")
            MediaVideoItem(
                url = att.toMediaUrl(cdnUrl, "mp4"),
                name = fileName,
                extension = fileName.substringAfterLast('.', "mp4").lowercase(),
            )
        }
}

@Serializable
data class OhPostAttachmentDto(
    val sha256: String,
    val kind: String = "",
    val mimeType: String = "",
    val variants: List<OhVariantDto>? = null,
) {
    fun isImage(): Boolean {
        val k = kind.lowercase()
        if (k == "image" || k == "gif") return true
        val mime = mimeType.lowercase()
        return mime.startsWith("image/")
    }

    fun isVideo(): Boolean {
        val k = kind.lowercase()
        if (k == "video") return true
        val mime = mimeType.lowercase()
        return mime.startsWith("video/")
    }

    fun displayFileName(defaultExt: String = "jpg"): String =
        variants?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: "original.${extensionFromMime(defaultExt)}"

    fun toMediaUrl(cdnUrl: String, defaultExt: String = "jpg"): String =
        "$cdnUrl/media/$sha256/${displayFileName(defaultExt)}"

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
            LinkHostType.MEDIAFIRE -> 0
            LinkHostType.MEGA -> 1
            LinkHostType.DIRECT_VIDEO -> 2
            LinkHostType.CATBOX, LinkHostType.PIXELDRAIN, LinkHostType.GOFILE, LinkHostType.DRIVE -> 3
            LinkHostType.OTHER -> 4
        }
    }
}

private fun classifyLinkHost(url: String, lowerHost: String): LinkHostType {
    val pathNoQuery = url.substringBefore('?').lowercase()
    return when {
        lowerHost.contains("mediafire.com") -> LinkHostType.MEDIAFIRE
        lowerHost == "mega.nz" || lowerHost.endsWith(".mega.nz") ||
            lowerHost == "mega.co.nz" || lowerHost.endsWith(".mega.co.nz") -> LinkHostType.MEGA
        pathNoQuery.endsWith(".mp4") || pathNoQuery.endsWith(".webm") ||
            pathNoQuery.endsWith(".mov") || pathNoQuery.endsWith(".m4v") ||
            pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".mkv") -> LinkHostType.DIRECT_VIDEO
        lowerHost.contains("catbox.moe") -> LinkHostType.CATBOX
        lowerHost.contains("pixeldrain.com") -> LinkHostType.PIXELDRAIN
        lowerHost.contains("gofile.io") -> LinkHostType.GOFILE
        lowerHost.contains("drive.google.com") -> LinkHostType.DRIVE
        else -> LinkHostType.OTHER
    }
}
