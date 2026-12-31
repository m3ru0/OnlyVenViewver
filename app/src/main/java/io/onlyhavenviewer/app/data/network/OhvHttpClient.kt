package io.onlyhavenviewer.app.data.network

import android.content.Context
import android.webkit.WebSettings
import io.onlyhavenviewer.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit

data class HeadInfo(
    val finalUrl: String,
    val contentType: String?,
    val contentLength: Long
)

data class HttpTextResponse(
    val url: String,
    val code: Int,
    val body: String,
    val contentType: String?
)

class OhvHttpClient(
    context: Context,
    val cookieBridge: CookieBridge,
    private val baseUrlProvider: () -> String,
    private val userAgentProvider: () -> String
) {
    private val defaultUserAgent: String = runCatching {
        WebSettings.getDefaultUserAgent(context.applicationContext)
    }.getOrDefault(FALLBACK_UA)

    private val headerInterceptor = Interceptor { chain ->
        val original = chain.request()
        val base = baseUrlProvider().trimEnd('/')
        val builder = original.newBuilder()
        if (original.header("User-Agent").isNullOrBlank()) {
            builder.header("User-Agent", currentUserAgent())
        }
        if (original.header("Accept").isNullOrBlank()) {
            builder.header("Accept", DEFAULT_ACCEPT)
        }
        if (original.header("Accept-Language").isNullOrBlank()) {
            builder.header("Accept-Language", "es-CO,es;q=0.9,en-US;q=0.8,en;q=0.7")
        }
        if (original.header("Referer").isNullOrBlank() && base.isNotBlank()) {
            builder.header("Referer", "$base/")
        }
        chain.proceed(builder.build())
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieBridge)
        .addInterceptor(headerInterceptor)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                )
            }
        }
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    /** Longer read timeout & zero body logging for large (>500 MB) downloads in Block 4. */
    val downloadClient: OkHttpClient = client.newBuilder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .apply {
            interceptors().removeAll { it is HttpLoggingInterceptor }
        }
        .build()

    fun currentUserAgent(): String {
        val custom = userAgentProvider().trim()
        return custom.ifBlank { defaultUserAgent }
    }

    /** Ready-to-use headers for Coil ImageRequest and Media3 DefaultHttpDataSource. */
    fun buildHeadersForUrl(url: String, referer: String? = null): Map<String, String> {
        val map = linkedMapOf<String, String>()
        map["User-Agent"] = currentUserAgent()
        val effectiveReferer = referer?.takeIf { it.isNotBlank() }
            ?: "${baseUrlProvider().trimEnd('/')}/"
        map["Referer"] = effectiveReferer
        val cookies = cookieBridge.getRawCookieHeader(url)
            ?: cookieBridge.getRawCookieHeader(baseUrlProvider())
        if (!cookies.isNullOrBlank()) {
            map["Cookie"] = cookies
        }
        return map
    }

    suspend fun getText(
        url: String,
        referer: String? = null,
        accept: String? = null
    ): HttpTextResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .apply {
                if (!referer.isNullOrBlank()) header("Referer", referer)
                if (!accept.isNullOrBlank()) header("Accept", accept)
            }
            .get()
            .build()

        client.newCall(req).execute().use { response ->
            val finalUrl = response.request.url.toString()
            val bodyText = response.body?.string().orEmpty()
            if (isCloudflareChallenge(response, bodyText)) {
                throw CloudflareChallengeException(finalUrl)
            }
            if (response.code == 401) {
                throw AuthRequiredException(finalUrl)
            }
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, finalUrl)
            }
            HttpTextResponse(
                url = finalUrl,
                code = response.code,
                body = bodyText,
                contentType = response.header("Content-Type")
            )
        }
    }

    suspend fun headInfo(url: String, referer: String? = null): HeadInfo = withContext(Dispatchers.IO) {
        val headReq = Request.Builder()
            .url(url)
            .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
            .head()
            .build()

        runCatching {
            client.newCall(headReq).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 405 && resp.code != 403) {
                    throw HttpStatusException(resp.code, resp.request.url.toString())
                }
                if (resp.code == 405 || resp.code == 403) {
                    throw IOException("Fallback to ranged GET")
                }
                HeadInfo(
                    finalUrl = resp.request.url.toString(),
                    contentType = resp.header("Content-Type"),
                    contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                )
            }
        }.getOrElse {
            // Many CDNs reject HEAD; probe with Range: bytes=0-0
            val rangeReq = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-0")
                .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
                .get()
                .build()
            client.newCall(rangeReq).execute().use { resp ->
                val rangeTotal = resp.header("Content-Range")
                    ?.substringAfter('/', missingDelimiterValue = "")
                    ?.toLongOrNull()
                HeadInfo(
                    finalUrl = resp.request.url.toString(),
                    contentType = resp.header("Content-Type"),
                    contentLength = rangeTotal ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                )
            }
        }
    }

    private fun isCloudflareChallenge(response: Response, body: String): Boolean {
        if (response.header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true) {
            return true
        }
        if (response.code !in setOf(403, 503, 429)) return false
        val server = response.header("Server").orEmpty().lowercase()
        val hasCfHint = server.contains("cloudflare") || response.header("cf-ray") != null
        val lowerBody = body.take(8_000).lowercase()
        val markers = listOf(
            "just a moment...",
            "cf-browser-verification",
            "challenge-platform",
            "attention required! | cloudflare",
            "enable javascript and cookies to continue"
        )
        return (hasCfHint && markers.any { lowerBody.contains(it) }) ||
            lowerBody.contains("__cf_chl_")
    }

    companion object {
        private const val DEFAULT_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.7"
        private const val FALLBACK_UA =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
