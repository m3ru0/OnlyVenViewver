package io.onlyhavenviewer.app.data.network

import io.onlyhavenviewer.app.data.model.LinkHostType
import io.onlyhavenviewer.app.data.model.ResolvedExternalMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLDecoder

class ExternalLinkResolver(
    private val okHttpClient: OkHttpClient,
) {
    private val mediaFireDirectRegex = Regex("""https?://download\d*\.mediafire\.com/[^"'\s<>]+""")
    private val pixeldrainIdRegex = Regex("""/(?:u|l|api/file)/([A-Za-z0-9_-]+)""")
    private val driveFileIdRegex = Regex("""/file/d/([A-Za-z0-9_-]+)""")

    suspend fun resolve(rawUrl: String): ResolvedExternalMedia = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        val parsed = cleanUrl.toHttpUrlOrNull()
            ?: return@withContext ResolvedExternalMedia(
                originalUrl = cleanUrl,
                requiresBrowser = true,
                note = "Enlace no válido",
            )
        val host = parsed.host.lowercase()
        val hostType = classifyLinkHost(cleanUrl, host)

        when (hostType) {
            LinkHostType.MEGA -> ResolvedExternalMedia(
                originalUrl = cleanUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "MEGA cifra los archivos en el navegador; ábrelo en el WebView integrado.",
            )

            LinkHostType.GOFILE -> ResolvedExternalMedia(
                originalUrl = cleanUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "Gofile requiere token de sesión web; ábrelo en el WebView integrado.",
            )

            LinkHostType.CATBOX -> {
                val head = probeHead(cleanUrl, mapOf("Referer" to "https://catbox.moe/"))
                ResolvedExternalMedia(
                    originalUrl = cleanUrl,
                    playUrl = cleanUrl,
                    downloadUrl = cleanUrl,
                    fileName = parsed.pathSegments.lastOrNull(),
                    mimeType = head.mimeType,
                    contentLengthBytes = head.contentLength,
                    headers = mapOf("Referer" to "https://catbox.moe/"),
                    hostType = hostType,
                )
            }

            LinkHostType.PIXELDRAIN -> resolvePixeldrain(cleanUrl, hostType)

            LinkHostType.MEDIAFIRE -> resolveMediaFire(cleanUrl, hostType)

            LinkHostType.DRIVE -> resolveGoogleDrive(cleanUrl, hostType)

            LinkHostType.DIRECT_VIDEO -> {
                val head = probeHead(cleanUrl, emptyMap())
                val finalUrl = head.finalUrl ?: cleanUrl
                ResolvedExternalMedia(
                    originalUrl = cleanUrl,
                    playUrl = finalUrl,
                    downloadUrl = finalUrl,
                    fileName = finalUrl.substringBefore('?').substringAfterLast('/').takeIf { it.isNotBlank() },
                    mimeType = head.mimeType ?: guessVideoMimeFromUrl(finalUrl),
                    contentLengthBytes = head.contentLength,
                    hostType = hostType,
                )
            }

            LinkHostType.OTHER -> {
                val head = probeHead(cleanUrl, emptyMap())
                val isMedia = head.mimeType?.let {
                    it.startsWith("video/", true) ||
                        it.startsWith("image/", true) ||
                        it.contains("mpegurl", true)
                } == true
                if (isMedia) {
                    val finalUrl = head.finalUrl ?: cleanUrl
                    ResolvedExternalMedia(
                        originalUrl = cleanUrl,
                        playUrl = finalUrl,
                        downloadUrl = finalUrl,
                        fileName = finalUrl.substringBefore('?').substringAfterLast('/').takeIf { it.isNotBlank() },
                        mimeType = head.mimeType,
                        contentLengthBytes = head.contentLength,
                        hostType = if (head.mimeType?.startsWith("video/", true) == true) {
                            LinkHostType.DIRECT_VIDEO
                        } else {
                            LinkHostType.OTHER
                        },
                    )
                } else {
                    ResolvedExternalMedia(
                        originalUrl = cleanUrl,
                        hostType = hostType,
                        requiresBrowser = true,
                        note = "El enlace no apunta a un archivo directo; ábrelo en el WebView.",
                    )
                }
            }
        }
    }

    private fun resolvePixeldrain(rawUrl: String, hostType: LinkHostType): ResolvedExternalMedia {
        val id = pixeldrainIdRegex.find(rawUrl)?.groupValues?.getOrNull(1)
            ?: return ResolvedExternalMedia(
                originalUrl = rawUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "No se encontró el ID de Pixeldrain.",
            )
        if (rawUrl.contains("/l/")) {
            return ResolvedExternalMedia(
                originalUrl = rawUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "Es una lista de Pixeldrain; ábrela en el WebView.",
            )
        }
        val playUrl = "https://pixeldrain.com/api/file/$id"
        val dlUrl = "$playUrl?download"
        val head = probeHead(playUrl, mapOf("Referer" to "https://pixeldrain.com/"))
        return ResolvedExternalMedia(
            originalUrl = rawUrl,
            playUrl = playUrl,
            downloadUrl = dlUrl,
            fileName = head.dispositionFileName ?: id,
            mimeType = head.mimeType,
            contentLengthBytes = head.contentLength,
            headers = mapOf("Referer" to "https://pixeldrain.com/"),
            hostType = hostType,
        )
    }

    private fun resolveMediaFire(rawUrl: String, hostType: LinkHostType): ResolvedExternalMedia {
        val parsedHost = rawUrl.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
        val directMatch = if (parsedHost.startsWith("download") && parsedHost.contains("mediafire")) {
            rawUrl
        } else {
            runCatching {
                val req = Request.Builder()
                    .url(rawUrl)
                    .header("Referer", "https://www.mediafire.com/")
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val html = resp.body?.string().orEmpty()
                    val doc = Jsoup.parse(html, rawUrl)
                    doc.selectFirst("#downloadButton, a[aria-label=\"Download file\"]")
                        ?.attr("abs:href")
                        ?.takeIf { it.startsWith("http") }
                        ?: mediaFireDirectRegex.find(html)?.value
                }
            }.getOrNull()
        }

        if (directMatch.isNullOrBlank()) {
            return ResolvedExternalMedia(
                originalUrl = rawUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "MediaFire pidió verificación o cambió la página; ábrelo en el WebView.",
            )
        }

        val head = probeHead(directMatch, mapOf("Referer" to "https://www.mediafire.com/"))
        val fileName = head.dispositionFileName
            ?: directMatch.substringBefore('?').substringAfterLast('/').takeIf { it.isNotBlank() }
        return ResolvedExternalMedia(
            originalUrl = rawUrl,
            playUrl = directMatch,
            downloadUrl = directMatch,
            fileName = fileName,
            mimeType = head.mimeType ?: guessVideoMimeFromUrl(fileName.orEmpty()),
            contentLengthBytes = head.contentLength,
            headers = mapOf("Referer" to "https://www.mediafire.com/"),
            hostType = hostType,
        )
    }

    private fun resolveGoogleDrive(rawUrl: String, hostType: LinkHostType): ResolvedExternalMedia {
        val id = driveFileIdRegex.find(rawUrl)?.groupValues?.getOrNull(1)
            ?: rawUrl.toHttpUrlOrNull()?.queryParameter("id")
        if (id.isNullOrBlank()) {
            return ResolvedExternalMedia(
                originalUrl = rawUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "No se pudo extraer el ID de Google Drive.",
            )
        }
        val directUrl = "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
        val head = probeHead(directUrl, emptyMap())
        val isHtml = head.mimeType?.contains("text/html", ignoreCase = true) == true
        if (isHtml) {
            return ResolvedExternalMedia(
                originalUrl = rawUrl,
                hostType = hostType,
                requiresBrowser = true,
                note = "Google Drive pidió confirmación o inicio de sesión; ábrelo en el WebView.",
            )
        }
        return ResolvedExternalMedia(
            originalUrl = rawUrl,
            playUrl = directUrl,
            downloadUrl = directUrl,
            fileName = head.dispositionFileName ?: "drive_$id",
            mimeType = head.mimeType,
            contentLengthBytes = head.contentLength,
            hostType = hostType,
        )
    }

    private data class HeadProbe(
        val finalUrl: String? = null,
        val mimeType: String? = null,
        val contentLength: Long = -1L,
        val dispositionFileName: String? = null,
    )

    private fun probeHead(url: String, headers: Map<String, String>): HeadProbe {
        return runCatching {
            val builder = Request.Builder().url(url).head()
            headers.forEach { (k, v) -> builder.header(k, v) }
            okHttpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use HeadProbe()
                val disposition = resp.header("Content-Disposition")
                val filename = parseDispositionFilename(disposition)
                HeadProbe(
                    finalUrl = resp.request.url.toString(),
                    mimeType = resp.header("Content-Type")?.substringBefore(';')?.trim(),
                    contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L,
                    dispositionFileName = filename,
                )
            }
        }.getOrDefault(HeadProbe())
    }

    private fun parseDispositionFilename(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*=UTF-8''([^;]+)""", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return runCatching {
                URLDecoder.decode(utf8Match.groupValues[1].trim(), "UTF-8")
            }.getOrNull()
        }
        val plainMatch = Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.getOrNull(1)?.trim()
    }

    private fun guessVideoMimeFromUrl(urlOrName: String): String? {
        val ext = urlOrName.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "m3u8" -> "application/x-mpegURL"
            else -> null
        }
    }
}
