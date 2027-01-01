package io.onlyhavenviewer.app.data.download

import java.text.Normalizer
import java.util.Locale

object DownloadDefaults {
    const val CHANNEL_ID = "onlyhaven_downloads"
    const val COMPRESS_THRESHOLD_BYTES = 500L * 1024L * 1024L   // > 500 MB dispara optimización
    const val TARGET_COMPRESSED_BYTES = 380L * 1024L * 1024L    // Meta segura debajo de 400 MB
    const val HARD_MAX_TARGET_BYTES = 398L * 1024L * 1024L
    const val MIN_VIDEO_BITRATE_BPS = 350_000
    const val MAX_VIDEO_BITRATE_BPS = 12_000_000
}

fun sanitizeFileSegment(raw: String, maxLen: Int = 48): String {
    val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
    return normalized
        .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
        .replace(Regex("""_+"""), "_")
        .trim('_', '.', '-')
        .take(maxLen)
        .ifBlank { "perfil" }
}

fun buildPrefixedFileName(
    creatorName: String?,
    creatorId: String,
    rawFileName: String,
    isVideo: Boolean,
): String {
    val fallbackExt = if (isVideo) "mp4" else "jpg"
    val cleanRaw = rawFileName.substringBefore('?').substringAfterLast('/')
    val dotIdx = cleanRaw.lastIndexOf('.')
    val basePart = if (dotIdx > 0) cleanRaw.substring(0, dotIdx) else cleanRaw
    val extPart = if (dotIdx > 0 && dotIdx < cleanRaw.length - 1) {
        cleanRaw.substring(dotIdx + 1).lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "")
    } else {
        fallbackExt
    }.ifBlank { fallbackExt }

    val prefix = sanitizeFileSegment(
        creatorName?.takeIf { it.isNotBlank() } ?: creatorId,
        maxLen = 36,
    )
    val safeBase = sanitizeFileSegment(basePart.ifBlank { if (isVideo) "video" else "imagen" }, maxLen = 72)
    val combined = if (safeBase.startsWith("${prefix}_", ignoreCase = true)) {
        "$safeBase.$extPart"
    } else {
        "${prefix}_$safeBase.$extPart"
    }
    return combined.take(140)
}

fun guessMimeType(fileName: String, isVideo: Boolean, headerMime: String? = null): String {
    val cleanHeader = headerMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    if (!cleanHeader.isNullOrBlank() && cleanHeader != "application/octet-stream") {
        return cleanHeader
    }
    val ext = fileName.substringAfterLast('.', if (isVideo) "mp4" else "jpg").lowercase(Locale.ROOT)
    return when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "gif" -> "image/gif"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "avif" -> "image/avif"
        "jpg", "jpeg" -> "image/jpeg"
        else -> if (isVideo) "video/mp4" else "image/jpeg"
    }
}

fun estimateTargetVideoBitrateBps(
    durationMs: Long,
    targetBytes: Long = DownloadDefaults.TARGET_COMPRESSED_BYTES,
    audioBitrateBps: Int = 128_000,
): Int {
    if (durationMs <= 0L) return 2_500_000
    val durationSec = durationMs / 1000.0
    // 6% de margen para contenedor MP4/moov y picos VBR
    val totalBitsPerSec = (targetBytes * 8.0 * 0.94) / durationSec
    val videoBps = (totalBitsPerSec - audioBitrateBps).toInt()
    return videoBps.coerceIn(
        DownloadDefaults.MIN_VIDEO_BITRATE_BPS,
        DownloadDefaults.MAX_VIDEO_BITRATE_BPS,
    )
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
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
