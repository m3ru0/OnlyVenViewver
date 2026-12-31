package io.onlyhavenviewer.app.data.source

import io.onlyhavenviewer.app.data.model.MediaType
import io.onlyhavenviewer.app.data.model.ResolvedMedia
import io.onlyhavenviewer.app.data.network.OhvHttpClient
import io.onlyhavenviewer.app.data.util.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URLDecoder

/**
 * Resolves direct playable/downloadable URLs from redirects, HTML meta tags,
 * <video>/<source> elements and embedded script URLs while keeping cookies & Referer intact.
 */
class ExternalLinkResolver(
    private val httpClient: OhvHttpClient
) {
    private val mediaUrlRegex = Regex(
        """https?://[^\s"'<>\\]+?\.(?:mp4|m3u8|webm|mov|mkv|gif|jpe?g|png|webp|avif)(?:\?[^\s"'<>\\]*)?""",
        RegexOption.IGNORE_CASE
    )

    private val escapedSlashRegex = Regex("""\\/""")

    suspend fun resolve(rawUrl: String, referer: String? = null): ResolvedMedia = withContext(Dispatchers.IO) {
        val cleanedUrl = rawUrl.trim()
        val initialType = UrlUtils.guessMediaType(cleanedUrl)

        // Direct media URLs only need a lightweight HEAD/range check for MIME and size
        if (initialType in setOf(MediaType.VIDEO, MediaType.GIF, MediaType.IMAGE, MediaType.AUDIO)) {
            val head = runCatching { httpClient.headInfo(cleanedUrl, referer) }.getOrNull()
            val finalUrl = head?.finalUrl ?: cleanedUrl
            val finalType = UrlUtils.guessMediaType(finalUrl, head?.contentType)
            return@withContext ResolvedMedia(
                directUrl = finalUrl,
                type = finalType,
                mimeType = head?.contentType ?: UrlUtils.guessMimeType(finalUrl, finalType),
                sizeBytes = (head?.contentLength ?: 0L).coerceAtLeast(0L),
                fileNameHint = extractFileNameHint(finalUrl),
                referer = referer,
                isHls = UrlUtils.isHlsUrl(finalUrl, head?.contentType)
            )
        }

        // Probe headers first in case an extensionless link redirects straight to a media file
        val head = runCatching { httpClient.headInfo(cleanedUrl, referer) }.getOrNull()
        val headType = head?.contentType?.lowercase().orEmpty()
        if (head != null && (
                headType.startsWith("video/") ||
                    headType.startsWith("image/") ||
                    headType.startsWith("audio/") ||
                    headType.contains("mpegurl")
                )
        ) {
            val detected = UrlUtils.guessMediaType(head.finalUrl, head.contentType)
            return@withContext ResolvedMedia(
                directUrl = head.finalUrl,
                type = detected,
                mimeType = head.contentType,
                sizeBytes = head.contentLength.coerceAtLeast(0L),
                fileNameHint = extractFileNameHint(head.finalUrl),
                referer = referer,
                isHls = UrlUtils.isHlsUrl(head.finalUrl, head.contentType)
            )
        }

        // Otherwise fetch HTML and extract direct media candidates
        val response = httpClient.getText(head?.finalUrl ?: cleanedUrl, referer = referer)
        val doc = Jsoup.parse(response.body, response.url)

        val candidates = linkedSetOf<String>()
        fun addCandidate(raw: String?) {
            val abs = UrlUtils.resolveUrl(response.url, raw)
            if (abs.isNotBlank()) candidates.add(abs)
        }

        // 1. Direct <video> / <source>
        doc.select("video source[src], video[src]").forEach { addCandidate(it.attr("src")) }
        // 2. OpenGraph / Twitter meta tags
        doc.select(
            "meta[property='og:video'], meta[property='og:video:url'], " +
                "meta[property='og:video:secure_url'], meta[name='twitter:player:stream']"
        ).forEach { addCandidate(it.attr("content")) }
        // 3. Explicit download links
        doc.select("a[download][href], a[href*='.mp4'], a[href*='.m3u8'], a[href*='.webm'], a[href*='.zip']")
            .forEach { addCandidate(it.attr("href")) }
        // 4. Embedded script URLs (handles escaped JSON slashes)
        val unescaped = response.body.replace(escapedSlashRegex, "/")
        mediaUrlRegex.findAll(unescaped).forEach { match ->
            candidates.add(match.value.trimEnd('"', '\'', ')', ',', ';'))
        }
        // 5. Fallback og:image
        doc.select("meta[property='og:image']").forEach { addCandidate(it.attr("content")) }

        // Prefer video/HLS streams over static preview images
        val bestUrl = candidates.firstOrNull { UrlUtils.guessMediaType(it) == MediaType.VIDEO }
            ?: candidates.firstOrNull { UrlUtils.guessMediaType(it) == MediaType.GIF }
            ?: candidates.firstOrNull { UrlUtils.guessMediaType(it) == MediaType.IMAGE }
            ?: response.url

        val bestHead = runCatching { httpClient.headInfo(bestUrl, response.url) }.getOrNull()
        val finalUrl = bestHead?.finalUrl ?: bestUrl
        val resolvedType = UrlUtils.guessMediaType(finalUrl, bestHead?.contentType)

        ResolvedMedia(
            directUrl = finalUrl,
            type = resolvedType,
            mimeType = bestHead?.contentType ?: UrlUtils.guessMimeType(finalUrl, resolvedType),
            sizeBytes = (bestHead?.contentLength ?: 0L).coerceAtLeast(0L),
            fileNameHint = extractFileNameHint(finalUrl),
            referer = response.url,
            isHls = UrlUtils.isHlsUrl(finalUrl, bestHead?.contentType)
        )
    }

    private fun extractFileNameHint(url: String): String? {
        val raw = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        if (raw.isBlank()) return null
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }
}
