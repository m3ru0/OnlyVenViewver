package io.onlyhavenviewer.app.data.network

import android.content.Context
import io.onlyhavenviewer.app.data.model.CreatorDetail
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.DeepLinkTarget
import io.onlyhavenviewer.app.data.model.ExploreFilter
import io.onlyhavenviewer.app.data.model.FavoriteCreatorRecord
import io.onlyhavenviewer.app.data.model.FavoritePostRecord
import io.onlyhavenviewer.app.data.model.PostDetail
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.model.parseOnlyHavenUrl
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpStatusException(val code: Int, message: String = "Error HTTP $code") : IOException(message)

data class RemoteAccountFavorites(
    val loggedIn: Boolean,
    val creators: List<FavoriteCreatorRecord> = emptyList(),
    val posts: List<FavoritePostRecord> = emptyList(),
    val note: String = "",
)

class OnlyHavenClient(
    context: Context,
    private val preferences: AppPreferences,
    val cookieJar: WebViewCookieJar,
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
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
                maxSize = 48L * 1024L * 1024L,
            )
        )
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Cliente para Coil: sin doble almacenamiento en caché HTTP
    val imageOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .cacheControl(CacheControl.Builder().noStore().build())
                    .build()
            )
        }
        .build()

    // Cliente para descargas grandes y streaming Media3 (sin caché de cuerpo HTTP)
    val mediaStreamOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .cache(null)
        .readTimeout(5, TimeUnit.MINUTES)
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

    fun defaultMediaHeaders(): Map<String, String> = mapOf(
        "User-Agent" to MOBILE_USER_AGENT,
        "Referer" to "${preferences.cachedSettings.normalizedBaseUrl}/",
    )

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
        limit: Int = PAGE_LIMIT,
    ): Pair<List<PostSummary>, Boolean> = withContext(Dispatchers.IO) {
        val settings = preferences.getCurrent()
        val safeLimit = limit.coerceIn(1, PAGE_LIMIT)
        val url = settings.normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments(API_PATH)
            .addPathSegment(service)
            .addPathSegment("user")
            .addPathSegment(creatorId)
            .addPathSegment("posts")
            .addQueryParameter("o", offset.toString())
            .addQueryParameter("n", safeLimit.toString())
            .addQueryParameter("compact", "1")
            .build()
            .toString()

        val raw = getStringWithRetry(url)
        val rawPosts = json.decodeFromString(OhCreatorPostsPageDto.serializer(), raw).posts
        val mapped = rawPosts
            .filter { !settings.hidePostsWithoutImages || it.hasImageOrVideo() }
            .map {
                it.toSummary(
                    service = service,
                    creatorId = creatorId,
                    creatorName = creatorName,
                    baseUrl = settings.normalizedBaseUrl,
                    cdnUrl = settings.cdnUrl,
                )
            }
        mapped to (rawPosts.size == safeLimit)
    }

    /**
     * Construye el Feed cronológico consultando las publicaciones recientes
     * de los perfiles favoritos con concurrencia acotada (Semaphore).
     */
    suspend fun fetchFavoriteCreatorsFeed(
        favoriteCreators: List<FavoriteCreatorRecord>,
        postsPerCreator: Int = 10,
    ): List<PostSummary> = coroutineScope {
        if (favoriteCreators.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(4)
        val results = favoriteCreators.map { creator ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching {
                        val (posts, _) = fetchCreatorPosts(
                            service = creator.service,
                            creatorId = creator.creatorId,
                            offset = 0,
                            creatorName = creator.name,
                            limit = postsPerCreator,
                        )
                        posts
                    }.getOrDefault(emptyList())
                }
            }
        }.awaitAll()

        val deduped = LinkedHashMap<String, PostSummary>()
        results.flatten()
            .sortedByDescending { it.publishedMs }
            .forEach { post -> deduped.putIfAbsent(post.key, post) }
        deduped.values.toList()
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

    /**
     * Intenta sincronizar perfiles y posts guardados desde la sesión activa
     * del WebView (cookies compartidas). Si el sitio no expone esos endpoints
     * o no hay sesión válida, responde con detalle sin alterar favoritos locales.
     */
    suspend fun fetchAccountFavorites(): RemoteAccountFavorites = withContext(Dispatchers.IO) {
        val settings = preferences.getCurrent()
        val baseUrl = settings.normalizedBaseUrl
        val hasCookies = cookieJar.hasSessionCookies(baseUrl)
        val now = System.currentTimeMillis()
        val foundCreators = LinkedHashMap<String, FavoriteCreatorRecord>()
        val foundPosts = LinkedHashMap<String, FavoritePostRecord>()

        val jsonCandidates = listOf(
            "$baseUrl/$API_PATH/account/favorites",
            "$baseUrl/$API_PATH/favorites",
            "$baseUrl/$API_PATH/account/bookmarks",
        )
        var anyAuthSuccess = false

        for (endpoint in jsonCandidates) {
            runCatching {
                val req = Request.Builder()
                    .url(endpoint)
                    .cacheControl(CacheControl.Builder().noCache().build())
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("{")) return@use
                    val dto = json.decodeFromString(OhAccountFavoritesDto.serializer(), body)
                    anyAuthSuccess = true
                    dto.creators.forEach { c ->
                        val summary = c.toSummary()
                        foundCreators[summary.key] = FavoriteCreatorRecord(
                            key = summary.key,
                            service = summary.service,
                            creatorId = summary.id,
                            name = summary.name,
                            handle = summary.handle,
                            avatarPath = summary.avatarPath,
                            favedAtMs = now,
                            syncedFromAccount = true,
                        )
                    }
                    dto.posts.forEach { p ->
                        val cId = p.creatorId.ifBlank { p.user }
                        val pId = p.postId.ifBlank { p.id }
                        if (p.service.isNotBlank() && cId.isNotBlank() && pId.isNotBlank()) {
                            val key = "${p.service}:$cId:$pId"
                            foundPosts[key] = FavoritePostRecord(
                                key = key,
                                service = p.service,
                                creatorId = cId,
                                postId = pId,
                                title = formatPostTitle(p.title, p.captionText, pId),
                                creatorName = p.creatorName,
                                thumbnailPath = p.thumbnail?.takeIf { it.isNotBlank() }
                                    ?: "/creator/${p.service}/$cId/avatar.webp",
                                captionText = p.captionText?.trim().orEmpty(),
                                publishedMs = if (p.published > 0L) p.published * 1000L else 0L,
                                favedAtMs = now,
                                syncedFromAccount = true,
                            )
                        }
                    }
                }
            }
            if (foundCreators.isNotEmpty() || foundPosts.isNotEmpty()) break
        }

        // Respaldo HTML vía cookies del WebView (enlaces /creators/{service}/{id}[/post/{postId}])
        if (foundCreators.isEmpty() && foundPosts.isEmpty() && hasCookies) {
            val htmlCandidates = listOf("$baseUrl/account/favorites", "$baseUrl/favorites", "$baseUrl/bookmarks")
            for (pageUrl in htmlCandidates) {
                runCatching {
                    val req = Request.Builder()
                        .url(pageUrl)
                        .cacheControl(CacheControl.Builder().noCache().build())
                        .get()
                        .build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val finalPath = resp.request.url.encodedPath.lowercase()
                        if (finalPath.contains("login") || finalPath.contains("signin")) return@use
                        val html = resp.body?.string().orEmpty()
                        val doc = Jsoup.parse(html, pageUrl)
                        doc.select("a[href*=\"/creators/\"]").forEach { a ->
                            val href = a.attr("abs:href")
                            val target = parseOnlyHavenUrl(href) ?: return@forEach
                            val textLabel = a.text().trim().take(80)
                            val thumb = a.selectFirst("img")?.attr("abs:src").orEmpty()
                            when (target) {
                                is DeepLinkTarget.Creator -> {
                                    val key = "${target.service}:${target.creatorId}"
                                    if (!foundCreators.containsKey(key)) {
                                        foundCreators[key] = FavoriteCreatorRecord(
                                            key = key,
                                            service = target.service,
                                            creatorId = target.creatorId,
                                            name = textLabel.ifBlank { target.creatorId },
                                            avatarPath = "/creator/${target.service}/${target.creatorId}/avatar.webp",
                                            favedAtMs = now,
                                            syncedFromAccount = true,
                                        )
                                    }
                                }
                                is DeepLinkTarget.Post -> {
                                    val key = "${target.service}:${target.creatorId}:${target.postId}"
                                    if (!foundPosts.containsKey(key)) {
                                        foundPosts[key] = FavoritePostRecord(
                                            key = key,
                                            service = target.service,
                                            creatorId = target.creatorId,
                                            postId = target.postId,
                                            title = textLabel.ifBlank { "Post ${target.postId}" },
                                            thumbnailPath = thumb.ifBlank {
                                                "/creator/${target.service}/${target.creatorId}/avatar.webp"
                                            },
                                            favedAtMs = now,
                                            syncedFromAccount = true,
                                        )
                                    }
                                }
                            }
                        }
                        if (foundCreators.isNotEmpty() || foundPosts.isNotEmpty()) {
                            anyAuthSuccess = true
                        }
                    }
                }
                if (anyAuthSuccess) break
            }
        }

        val loggedIn = hasCookies || anyAuthSuccess
        val note = when {
            foundCreators.isNotEmpty() || foundPosts.isNotEmpty() ->
                "Encontrados ${foundCreators.size} perfiles y ${foundPosts.size} posts."
            !loggedIn ->
                "No se detectó sesión iniciada. Inicia sesión en el WebView primero."
            else ->
                "Sesión activa detectada, pero el servidor no devolvió favoritos sincronizables."
        }

        RemoteAccountFavorites(
            loggedIn = loggedIn,
            creators = foundCreators.values.toList(),
            posts = foundPosts.values.toList(),
            note = note,
        )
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
