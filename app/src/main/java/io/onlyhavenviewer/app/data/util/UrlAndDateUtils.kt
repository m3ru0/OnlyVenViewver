package io.onlyhavenviewer.app.data.util

import io.onlyhavenviewer.app.data.model.MediaType
import java.net.URI
import java.net.URLDecoder
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object UrlUtils {

    private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "mov", "mkv", "avi", "m3u8", "ts")
    private val GIF_EXTENSIONS = setOf("gif")
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "avif", "bmp")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
    private val MULTI_UNDERSCORE = Regex("_+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalizeBaseUrl(raw: String, fallback: String = "https://cum.st"): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return fallback
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = URI(withScheme)
            val scheme = if (uri.scheme.equals("http", true)) "https" else (uri.scheme ?: "https")
            val host = uri.host ?: return@runCatching fallback
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            "$scheme://$host$port"
        }.getOrDefault(fallback)
    }

    fun resolveUrl(baseUrl: String, candidate: String?): String {
        val raw = candidate?.trim().orEmpty()
        if (raw.isBlank()) return ""
        if (raw.startsWith("data:", true) || raw.startsWith("javascript:", true)) return ""
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
        if (raw.startsWith("//")) return "https:$raw"
        return runCatching {
            URI(normalizeBaseUrl(baseUrl) + "/").resolve(raw).toString()
        }.getOrDefault("")
    }

    fun extractHost(url: String): String? = runCatching {
        URI(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.")
    }.getOrNull()

    fun isSameDomain(url: String, baseUrl: String): Boolean {
        val host = extractHost(url) ?: return false
        val baseHost = extractHost(baseUrl) ?: return false
        return host == baseHost || host.endsWith(".$baseHost")
    }

    fun extractExtension(url: String): String {
        val clean = url.substringBefore('#').substringBefore('?')
        val lastSegment = clean.substringAfterLast('/')
        val dotIndex = lastSegment.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex >= lastSegment.length - 1) return ""
        val ext = lastSegment.substring(dotIndex + 1).lowercase(Locale.ROOT)
        return if (ext.length in 2..5 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    fun guessMediaType(url: String, mimeType: String? = null): MediaType {
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        when {
            mime.contains("gif") -> return MediaType.GIF
            mime.startsWith("video/") || mime.contains("mpegurl") -> return MediaType.VIDEO
            mime.startsWith("audio/") -> return MediaType.AUDIO
            mime.startsWith("image/") -> return MediaType.IMAGE
        }
        val ext = extractExtension(url)
        return when {
            ext in GIF_EXTENSIONS -> MediaType.GIF
            ext in VIDEO_EXTENSIONS -> MediaType.VIDEO
            ext in AUDIO_EXTENSIONS -> MediaType.AUDIO
            ext in IMAGE_EXTENSIONS -> MediaType.IMAGE
            url.contains(".m3u8", true) || url.contains("mime=video", true) -> MediaType.VIDEO
            else -> MediaType.LINK
        }
    }

    fun isHlsUrl(url: String, mimeType: String? = null): Boolean {
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return url.substringBefore('?').endsWith(".m3u8", true) ||
            mime.contains("mpegurl")
    }

    fun guessMimeType(url: String, type: MediaType = guessMediaType(url)): String {
        return when (extractExtension(url)) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "m3u8" -> "application/x-mpegURL"
            "gif" -> "image/gif"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "avif" -> "image/avif"
            "jpg", "jpeg" -> "image/jpeg"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            else -> when (type) {
                MediaType.VIDEO -> "video/mp4"
                MediaType.GIF -> "image/gif"
                MediaType.IMAGE -> "image/jpeg"
                MediaType.AUDIO -> "audio/mpeg"
                MediaType.LINK -> "application/octet-stream"
            }
        }
    }

    fun defaultExtensionFor(type: MediaType): String = when (type) {
        MediaType.VIDEO -> "mp4"
        MediaType.GIF -> "gif"
        MediaType.IMAGE -> "jpg"
        MediaType.AUDIO -> "mp3"
        MediaType.LINK -> "bin"
    }

    fun sanitizeFileSegment(raw: String, maxLength: Int = 48): String {
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val normalized = Normalizer.normalize(decoded, Normalizer.Form.NFD)
            .replace(DIACRITICS_REGEX, "")
        val cleaned = normalized
            .replace(INVALID_FILE_CHARS, "_")
            .replace(WHITESPACE_REGEX, "_")
            .replace(MULTI_UNDERSCORE, "_")
            .trim('_', '.', ' ')
            .take(maxLength)
        return cleaned.ifBlank { "media" }
    }

    /**
     * Generates filenames prefixed with the creator profile name, as required for downloads.
     * Example: `creator_name_post123_01.mp4`
     */
    fun buildPrefixedFileName(
        profileName: String,
        rawTitleOrName: String,
        sourceUrl: String,
        mediaType: MediaType,
        index: Int = 0
    ): String {
        val prefix = sanitizeFileSegment(profileName, maxLength = 36)
        val ext = extractExtension(sourceUrl).ifBlank { defaultExtensionFor(mediaType) }
        val urlBaseName = sourceUrl
            .substringBefore('#')
            .substringBefore('?')
            .substringAfterLast('/')
            .substringBeforeLast('.')
        val coreRaw = rawTitleOrName.ifBlank { urlBaseName }.ifBlank { "item" }
        val core = sanitizeFileSegment(coreRaw, maxLength = 42)
        val suffix = if (index > 0) "_${index.toString().padStart(2, '0')}" else ""
        return "${prefix}_${core}${suffix}.${ext}"
    }

    fun stableId(seed: String): String {
        val clean = seed.trim().lowercase(Locale.ROOT)
        val hash = abs(clean.hashCode()).toString(36)
        val tail = sanitizeFileSegment(clean.substringAfterLast('/').substringBefore('?'), 20)
        return "${tail}_${hash}"
    }
}

object DateUtils {

    private val RELATIVE_NUMBER_REGEX = Regex(
        """(\d+)\s*(s|sec|secs|second|seconds|seg|segundo|segundos|m|min|mins|minute|minutes|minuto|minutos|h|hr|hrs|hour|hours|hora|horas|d|day|days|dia|días|dias|w|wk|week|weeks|semana|semanas|mo|month|months|mes|meses|y|yr|year|years|año|años|ano|anos)""",
        RegexOption.IGNORE_CASE
    )

    private val LOCAL_DATE_TIME_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm")
    )

    private val LOCAL_DATE_FORMATTERS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    )

    fun parseFlexibleEpochMs(raw: String?, nowMs: Long = System.currentTimeMillis()): Long {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return 0L

        // Numeric epoch seconds or milliseconds
        text.toLongOrNull()?.let { numeric ->
            return when {
                numeric > 1_000_000_000_000L -> numeric
                numeric > 1_000_000_000L -> numeric * 1000L
                else -> 0L
            }
        }

        // ISO-8601 instant / offset datetime
        runCatching { return Instant.parse(text).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli() }

        // Common datetime patterns
        val cleaned = text.replace('T', ' ').substringBefore('.').trim()
        for (fmt in LOCAL_DATE_TIME_FORMATTERS) {
            runCatching {
                return LocalDateTime.parse(cleaned, fmt)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }
        }

        // Common date-only patterns
        val dateOnly = cleaned.substringBefore(' ').trim()
        for (fmt in LOCAL_DATE_FORMATTERS) {
            runCatching {
                return LocalDate.parse(dateOnly, fmt)
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }
        }

        // Relative expressions ("2 hours ago", "hace 3 días", "ayer", "yesterday")
        val lower = text.lowercase(Locale.ROOT)
        if (lower.contains("just now") || lower.contains("ahora")) return nowMs
        if (lower.contains("yesterday") || lower.contains("ayer")) return nowMs - 86_400_000L
        if (lower.contains("today") || lower.contains("hoy")) return nowMs - 3_600_000L

        val match = RELATIVE_NUMBER_REGEX.find(lower)
        if (match != null) {
            val amount = match.groupValues[1].toLongOrNull() ?: return 0L
            val unit = match.groupValues[2]
            val multiplierMs = when {
                unit.startsWith("s") && !unit.startsWith("sem") -> 1_000L
                unit.startsWith("m") && !unit.startsWith("mes") && !unit.startsWith("mo") -> 60_000L
                unit.startsWith("h") -> 3_600_000L
                unit.startsWith("d") -> 86_400_000L
                unit.startsWith("w") || unit.startsWith("sem") -> 604_800_000L
                unit.startsWith("mo") || unit.startsWith("mes") -> 2_592_000_000L
                unit.startsWith("y") || unit.startsWith("a") -> 31_536_000_000L
                else -> 0L
            }
            if (multiplierMs > 0L) return nowMs - (amount * multiplierMs)
        }

        return 0L
    }

    fun formatRelativeEs(epochMs: Long, fallbackLabel: String = ""): String {
        if (epochMs <= 0L) return fallbackLabel
        val diff = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
            minutes < 1 -> "Ahora"
            minutes < 60 -> "Hace ${minutes}m"
            hours < 24 -> "Hace ${hours}h"
            days < 7 -> "Hace ${days}d"
            days < 30 -> "Hace ${days / 7} sem"
            else -> runCatching {
                Instant.ofEpochMilli(epochMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("es", "CO")))
            }.getOrDefault(fallbackLabel)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
