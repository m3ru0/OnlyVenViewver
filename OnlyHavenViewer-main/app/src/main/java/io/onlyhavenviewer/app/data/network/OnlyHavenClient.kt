package io.onlyhavenviewer.app.data.network

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpStatusException(val code: Int, message: String = "Error HTTP $code") : IOException(message)

class OnlyHavenClient(
    private val context: Context,
    private val preferences: AppPreferences,
    val cookieJar: WebViewCookieJar,
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            }
        )
        .cookieJar(cookieJar)
        .addInterceptor(::headersInterceptor)
        .addInterceptor(AdaptiveRateLimitInterceptor())
        .cache(
            Cache(
                directory = File(context.externalCacheDir ?: context.cacheDir, "onlyhaven_http_cache"),
                maxSize = 40L * 1024L * 1024L,
            )
        )
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    // Cliente para Coil: sin doble almacenamiento en caché HTTP de OkHttp
    val imageOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .cacheControl(CacheControl.Builder().noStore().build())
                    .build()
            )
        }
        .build()

    private fun headersInterceptor(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val baseUrl = preferences.cachedSettings.normalizedBaseUrl
        val isApi = req.url.pathSegments.firstOrNull() == "api"
        val builder = req.newBuilder()

        if (req.header("User-Agent") == null) {
            builder.header("User-Agent", MOBILE_USER_AGENT)
        }
        if (req.header("Referer") == null) {
            builder.header("Referer", "$baseUrl/")
        }
        if (isApi) {
            builder.header("Accept", "application/json, text/plain, */*")
            builder.header("X-Requested-With", "XMLHttpRequest")
        }
        return chain.proceed(builder.build())
    }

    fun clearHttpCache() {
        runCatching { okHttpClient.cache?.evictAll() }
    }

    suspend fun fetchCreatorsPage(
        offset: Int,
        query: String,
        filter: ExploreFilter,
        forceRefresh: Boolean = false,
    ): OhCreatorsPageDto = withContext(Dispatchers.IO) {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("$API_PATH/creators")
            .addQueryParameter("o", offset.toString())
            .addQueryParameter("n", PAGE_LIMIT.toString())
            .addQueryParameter("sort", filter.sort.apiValue)
            .apply {
                query.trim().takeIf { it.isNotEmpty() }?.let { addQueryParameter("q", it) }
                filter.service.apiValue?.let { addQueryParameter("service", it) }
                filter.gender.apiValue?.let { addQueryParameter("gender", it) }
                filter.content.apiValue?.let { addQueryParameter("content", it) }
                filter.tag.trim().takeIf { it.isNotEmpty() }?.let { addQueryParameter("tag", it) }
            }
            .build()
            .toString()

        val cacheControl = if (forceRefresh) {
            CacheControl.Builder().noCache().build()
        } else {
            CacheControl.Builder().maxStale(5, TimeUnit.MINUTES).build()
        }
        val body = getString(url, cacheControl)
        json.decodeFromString(OhCreatorsPageDto.serializer(), body)
    }

    suspend fun fetchCreatorDetail(service: String, creatorId: String): CreatorDetail =
        withContext(Dispatchers.IO) {
            val profile = fetchCreatorProfileOrNull(service, creatorId)
            profile?.toCreatorDetail() ?: CreatorDetail(
                summary = CreatorSummary(
                    service = service,
                    id = creatorId,
                    name = creatorId,
                ),
                tags = emptyList(),
            )
        }

    suspend fun fetchCreatorPosts(
        service: String,
        creatorId: String,
        offset: Int,
        creatorName: String? = null,
    ): Pair<List<PostSummary>, Boolean> = withContext(Dispatchers.IO) {
        val settings = preferences.getCurrent()
        val url = settings.normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments(API_PATH)
            .addPathSegment(service)
            .addPathSegment("user")
            .addPathSegment(creatorId)
            .addPathSegment("posts")
            .addQueryParameter("o", offset.toString())
            .addQueryParameter("n", PAGE_LIMIT.toString())
            .addQueryParameter("compact", "1")
            .build()
            .toString()

        val raw = getStringWithRetry(url)
        val rawPosts = json.decodeFromString(OhCreatorPostsPageDto.serializer(), raw).posts
        val mapped = rawPosts
            .filter { !settings.hidePostsWithoutImages || it.hasImages() }
            .map {
                it.toSummary(
                    service = service,
                    creatorId = creatorId,
                    creatorName = creatorName,
                    baseUrl = settings.normalizedBaseUrl,
                    cdnUrl = settings.cdnUrl,
                )
            }
        mapped to (rawPosts.size == PAGE_LIMIT)
    }

    suspend fun fetchPostDetail(
        service: String,
        creatorId: String,
        postId: String,
        previewHint: PostSummary? = null,
    ): PostDetail = coroutineScope {
        val settings = preferences.getCurrent()
        val baseUrl = settings.normalizedBaseUrl
        val cdnUrl = settings.cdnUrl

        val creatorDeferred = async(Dispatchers.IO) {
            if (!previewHint?.creatorName.isNullOrBlank()) null
            else runCatching { fetchCreatorProfileOrNull(service, creatorId) }.getOrNull()
        }

        val postDeferred = async(Dispatchers.IO) {
            val url = baseUrl.toHttpUrl().newBuilder()
                .addPathSegments(API_PATH)
                .addPathSegment(service)
                .addPathSegment("user")
                .addPathSegment(creatorId)
                .addPathSegment("post")
                .addPathSegment(postId)
                .build()
                .toString()
            val raw = getStringWithRetry(url)
            json.decodeFromString(OhPostDetailDto.serializer(), raw)
        }

        val dto = postDeferred.await()
        val fetchedProfile = creatorDeferred.await()

        val creatorName = previewHint?.creatorName?.takeIf { it.isNotBlank() }
            ?: fetchedProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: fetchedProfile?.name?.takeIf { it.isNotBlank() }

        val images = dto.toImageItems(cdnUrl)
        val videos = dto.toVideoItems(cdnUrl)
        val caption = dto.captionText?.takeIf { it.isNotBlank() }
            ?: previewHint?.captionText.orEmpty()
        val links = extractExternalLinks(caption, baseUrl)

        val title = dto.title?.takeIf { it.isNotBlank() }
            ?: previewHint?.title?.takeIf { it.isNotBlank() }
            ?: formatPostTitle(dto.title, caption, postId)

        val publishedMs = if (dto.published > 0L) dto.published * 1000L
        else previewHint?.publishedMs ?: 0L

        val thumbPath = images.firstOrNull()?.url
            ?: previewHint?.thumbnailPath?.takeIf { it.isNotBlank() }
            ?: "/creator/$service/$creatorId/avatar.webp"

        val summary = PostSummary(
            service = service,
            creatorId = creatorId,
            postId = postId,
            title = title,
            creatorName = creatorName,
            captionText = caption.trim(),
            publishedMs = publishedMs,
            thumbnailPath = thumbPath,
            imageCount = images.size,
            videoCount = videos.size,
            linkCount = links.size,
        )

        PostDetail(
            summary = summary,
            images = images,
            videos = videos,
            externalLinks = links,
        )
    }

    suspend fun downloadMediaToGallery(
        url: String,
        suggestedName: String,
        isVideo: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = suggestedName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { if (isVideo) "video.mp4" else "image.jpg" }
            val ext = safeName.substringAfterLast('.', if (isVideo) "mp4" else "jpg").lowercase()
            val mimeType = when {
                isVideo && ext == "webm" -> "video/webm"
                isVideo && ext == "mov" -> "video/quicktime"
                isVideo -> "video/mp4"
                ext == "png" -> "image/png"
                ext == "webp" -> "image/webp"
                ext == "gif" -> "image/gif"
                else -> "image/jpeg"
            }

            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw HttpStatusException(resp.code)
                val bodyStream = resp.body?.byteStream() ?: throw IOException("Respuesta vacía")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val collection = if (isVideo) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    }
                    val relDir = if (isVideo) {
                        "${Environment.DIRECTORY_MOVIES}/OnlyHaven"
                    } else {
                        "${Environment.DIRECTORY_PICTURES}/OnlyHaven"
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(collection, values)
                        ?: throw IOException("No se pudo crear el archivo en galería")
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            bodyStream.copyTo(out)
                        } ?: throw IOException("No se pudo abrir el flujo de escritura")
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        context.contentResolver.update(uri, values, null, null)
                    } catch (e: Exception) {
                        context.contentResolver.delete(uri, null, null)
                        throw e
                    }
                    "Guardado en $relDir/$safeName"
                } else {
                    val baseDir = Environment.getExternalStoragePublicDirectory(
                        if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                    )
                    val targetDir = File(baseDir, "OnlyHaven").apply { mkdirs() }
                    val targetFile = File(targetDir, safeName)
                    FileOutputStream(targetFile).use { out -> bodyStream.copyTo(out) }
                    "Guardado en ${targetFile.absolutePath}"
                }
            }
        }
    }

    private fun fetchCreatorProfileOrNull(service: String, creatorId: String): OhCreatorProfileDto? {
        val baseUrl = preferences.cachedSettings.normalizedBaseUrl
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments(API_PATH)
            .addPathSegment(service)
            .addPathSegment("user")
            .addPathSegment(creatorId)
            .addPathSegment("profile")
            .build()
            .toString()

        val req = Request.Builder().url(url).get().build()
        return okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body?.string() ?: return null
            json.decodeFromString(OhCreatorProfileDto.serializer(), body)
        }
    }

    private fun getString(url: String, cacheControl: CacheControl? = null): String {
        val builder = Request.Builder().url(url).get()
        if (cacheControl != null) builder.cacheControl(cacheControl)
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            resp.body?.string() ?: throw IOException("Respuesta vacía")
        }
    }

    private suspend fun getStringWithRetry(url: String): String {
        var lastCode = 0
        repeat(3) { attempt ->
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    return resp.body?.string() ?: throw IOException("Respuesta vacía")
                }
                lastCode = resp.code
            }
            if (lastCode !in 500..599) throw HttpStatusException(lastCode)
            if (attempt < 2) delay((1L shl attempt) * 900L)
        }
        throw HttpStatusException(lastCode)
    }

    companion object {
        const val API_PATH = "api/v1"
        const val PAGE_LIMIT = 50
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
