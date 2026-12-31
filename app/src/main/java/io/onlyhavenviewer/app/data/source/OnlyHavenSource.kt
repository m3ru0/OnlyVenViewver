package io.onlyhavenviewer.app.data.source

import io.onlyhavenviewer.app.data.model.CreatorProfile
import io.onlyhavenviewer.app.data.model.MediaItem
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.MediaType
import io.onlyhavenviewer.app.data.model.PagedResult
import io.onlyhavenviewer.app.data.model.PostMediaFilter
import io.onlyhavenviewer.app.data.model.ProfileSort
import io.onlyhavenviewer.app.data.network.CloudflareChallengeException
import io.onlyhavenviewer.app.data.network.OhvHttpClient
import io.onlyhavenviewer.app.data.util.DateUtils
import io.onlyhavenviewer.app.data.util.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

/**
 * Primary Keiyoushi-inspired source extractor for OnlyHaven.
 * Tries JSON endpoints when available and automatically falls back to layered Jsoup
 * + embedded JSON/OpenGraph HTML parsing so it adapts cleanly across layouts & mirrors.
 */
class OnlyHavenSource(
    private val httpClient: OhvHttpClient,
    private val baseUrlProvider: () -> String,
    private val configProvider: () -> OnlyHavenSelectorConfig
) : OhvParsedSource {

    override val id: String = "onlyhaven_primary"
    override val name: String get() = configProvider().sourceName
    override val baseUrl: String get() = UrlUtils.normalizeBaseUrl(baseUrlProvider())

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val userUrlRegex = Regex("""/([^/]+)/user/([^/?#]+)""")
    private val genericProfileRegex = Regex("""/(?:creator|profile|model|u)/([^/?#]+)""")
    private val postIdRegex = Regex("""/post/([^/?#]+)""")

    override fun popularProfilesUrl(page: Int, sort: ProfileSort): String {
        val cfg = configProvider()
        val p = page.coerceAtLeast(1)
        val path = cfg.popularPathTemplate
            .replace("{page}", p.toString())
            .replace("{offset}", ((p - 1) * cfg.pageSize).toString())
            .replace("{sort}", sort.queryKey)
        return UrlUtils.resolveUrl(baseUrl, path)
    }

    override fun searchProfilesUrl(query: String, page: Int, sort: ProfileSort): String {
        val cfg = configProvider()
        val p = page.coerceAtLeast(1)
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val path = cfg.searchPathTemplate
            .replace("{query}", encoded)
            .replace("{page}", p.toString())
            .replace("{offset}", ((p - 1) * cfg.pageSize).toString())
            .replace("{sort}", sort.queryKey)
        return UrlUtils.resolveUrl(baseUrl, path)
    }

    override fun profilePostsUrl(profile: CreatorProfile, page: Int): String {
        if (profile.profileUrl.isNotBlank() && page <= 1) {
            return UrlUtils.resolveUrl(baseUrl, profile.profileUrl)
        }
        val cfg = configProvider()
        val offset = ((page.coerceAtLeast(1) - 1) * cfg.pageSize)
        val path = cfg.profilePathTemplate
            .replace("{service}", profile.service.ifBlank { "onlyhaven" })
            .replace("{id}", profile.id)
            .replace("{offset}", offset.toString())
            .replace("{page}", page.coerceAtLeast(1).toString())
        return UrlUtils.resolveUrl(baseUrl, path)
    }

    override suspend fun fetchPopularProfiles(
        page: Int,
        sort: ProfileSort
    ): PagedResult<CreatorProfile> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        // 1. Optional JSON creators endpoint (cached/paginated locally)
        if (cfg.apiCreatorsPath.isNotBlank() && page == 1) {
            val apiResult = runCatching {
                val url = UrlUtils.resolveUrl(baseUrl, cfg.apiCreatorsPath)
                val resp = httpClient.getText(url, accept = "application/json")
                parseCreatorsJson(resp.body)
            }
            apiResult.exceptionOrNull()?.let { if (it is CloudflareChallengeException) throw it }
            val list = apiResult.getOrNull().orEmpty()
            if (list.isNotEmpty()) {
                val sorted = sortProfiles(list, sort)
                val slice = sorted.take(cfg.pageSize)
                return@withContext PagedResult(
                    items = slice,
                    page = 1,
                    hasNextPage = sorted.size > cfg.pageSize
                )
            }
        }

        // 2. HTML fallback via Keiyoushi-style selectors
        val url = popularProfilesUrl(page, sort)
        val resp = httpClient.getText(url)
        val doc = Jsoup.parse(resp.body, resp.url)
        val profiles = parseProfilesFromDocument(doc, cfg)
        val nextUrl = extractNextPageUrl(doc, cfg)
        PagedResult(
            items = sortProfiles(profiles, sort),
            page = page,
            hasNextPage = nextUrl != null || profiles.size >= cfg.pageSize,
            nextPageUrl = nextUrl
        )
    }

    override suspend fun searchProfiles(
        query: String,
        page: Int,
        sort: ProfileSort
    ): PagedResult<CreatorProfile> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext fetchPopularProfiles(page, sort)

        val cfg = configProvider()
        // Direct URL pasted into search bar -> jump straight into creator parsing
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            val direct = buildProfileFromUrl(trimmed)
            if (direct != null) {
                return@withContext PagedResult(listOf(direct), page = 1, hasNextPage = false)
            }
        }

        // Try HTML search endpoint first
        val searchResult = runCatching {
            val url = searchProfilesUrl(trimmed, page, sort)
            val resp = httpClient.getText(url)
            val doc = Jsoup.parse(resp.body, resp.url)
            val items = parseProfilesFromDocument(doc, cfg)
            val nextUrl = extractNextPageUrl(doc, cfg)
            PagedResult(items = items, page = page, hasNextPage = nextUrl != null, nextPageUrl = nextUrl)
        }
        searchResult.exceptionOrNull()?.let { if (it is CloudflareChallengeException) throw it }
        val htmlPage = searchResult.getOrNull()
        if (htmlPage != null && htmlPage.items.isNotEmpty()) {
            return@withContext htmlPage.copy(items = sortProfiles(htmlPage.items, sort))
        }

        // Fallback: filter creators.txt JSON index
        val apiList = runCatching {
            val url = UrlUtils.resolveUrl(baseUrl, cfg.apiCreatorsPath)
            val resp = httpClient.getText(url, accept = "application/json")
            parseCreatorsJson(resp.body)
        }.getOrDefault(emptyList())

        val lowerQuery = trimmed.lowercase()
        val matched = sortProfiles(
            apiList.filter {
                it.name.lowercase().contains(lowerQuery) ||
                    it.id.lowercase().contains(lowerQuery) ||
                    it.service.lowercase().contains(lowerQuery)
            },
            sort
        )
        val fromIndex = (page - 1) * cfg.pageSize
        val slice = if (fromIndex in matched.indices) {
            matched.subList(fromIndex, (fromIndex + cfg.pageSize).coerceAtMost(matched.size))
        } else {
            emptyList()
        }
        PagedResult(
            items = slice,
            page = page,
            hasNextPage = fromIndex + cfg.pageSize < matched.size
        )
    }

    override suspend fun fetchProfilePosts(
        profile: CreatorProfile,
        page: Int,
        filter: PostMediaFilter
    ): PagedResult<MediaPost> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val offset = (page.coerceAtLeast(1) - 1) * cfg.pageSize

        // 1. Try API posts endpoint
        if (cfg.apiProfilePostsTemplate.isNotBlank()) {
            val apiPath = cfg.apiProfilePostsTemplate
                .replace("{service}", profile.service.ifBlank { "onlyhaven" })
                .replace("{id}", profile.id)
                .replace("{offset}", offset.toString())
                .replace("{page}", page.coerceAtLeast(1).toString())
            val apiRes = runCatching {
                val url = UrlUtils.resolveUrl(baseUrl, apiPath)
                val resp = httpClient.getText(url, referer = profile.profileUrl, accept = "application/json")
                parsePostsJson(resp.body, profile)
            }
            apiRes.exceptionOrNull()?.let { if (it is CloudflareChallengeException) throw it }
            val jsonPosts = apiRes.getOrNull().orEmpty()
            if (jsonPosts.isNotEmpty()) {
                return@withContext PagedResult(
                    items = applyPostFilter(jsonPosts, filter),
                    page = page,
                    hasNextPage = jsonPosts.size >= cfg.pageSize
                )
            }
        }

        // 2. HTML fallback
        val url = profilePostsUrl(profile, page)
        val resp = httpClient.getText(url, referer = "$baseUrl/")
        val doc = Jsoup.parse(resp.body, resp.url)
        val posts = parsePostsFromDocument(doc, profile, cfg)
        val nextUrl = extractNextPageUrl(doc, cfg)
        PagedResult(
            items = applyPostFilter(posts, filter),
            page = page,
            hasNextPage = nextUrl != null || posts.size >= cfg.pageSize,
            nextPageUrl = nextUrl
        )
    }

    override suspend fun fetchPostDetail(post: MediaPost): MediaPost = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val resp = httpClient.getText(post.postUrl, referer = "$baseUrl/")
        val trimmed = resp.body.trim()
        if (trimmed.startsWith("{")) {
            val parsed = parseSinglePostJson(trimmed, post)
            if (parsed != null) return@withContext parsed
        }
        val doc = Jsoup.parse(resp.body, resp.url)
        parsePostDetailFromDocument(doc, post, cfg)
    }

    override suspend fun fetchAccountFavoriteProfiles(): List<CreatorProfile> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        // 1. JSON API favorites
        val apiRes = runCatching {
            val url = UrlUtils.resolveUrl(baseUrl, cfg.apiFavoriteCreatorsPath)
            val resp = httpClient.getText(url, accept = "application/json")
            parseCreatorsJson(resp.body)
        }
        apiRes.exceptionOrNull()?.let { if (it is CloudflareChallengeException) throw it }
        val apiProfiles = apiRes.getOrNull().orEmpty()
        if (apiProfiles.isNotEmpty()) return@withContext apiProfiles

        // 2. HTML account favorites page
        val htmlUrl = UrlUtils.resolveUrl(baseUrl, cfg.favoritesPathTemplate)
        val resp = httpClient.getText(htmlUrl)
        val doc = Jsoup.parse(resp.body, resp.url)
        parseProfilesFromDocument(doc, cfg)
    }

    override suspend fun fetchAccountFavoritePosts(): List<MediaPost> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        val apiRes = runCatching {
            val url = UrlUtils.resolveUrl(baseUrl, cfg.apiFavoritePostsPath)
            val resp = httpClient.getText(url, accept = "application/json")
            parsePostsJson(resp.body, null)
        }
        apiRes.exceptionOrNull()?.let { if (it is CloudflareChallengeException) throw it }
        val apiPosts = apiRes.getOrNull().orEmpty()
        if (apiPosts.isNotEmpty()) return@withContext apiPosts

        val htmlUrl = UrlUtils.resolveUrl(baseUrl, cfg.favoritePostsPathTemplate)
        val resp = httpClient.getText(htmlUrl)
        val doc = Jsoup.parse(resp.body, resp.url)
        parsePostsFromDocument(doc, null, cfg)
    }

    // ------------------- HTML Parsers -------------------

    private fun parseProfilesFromDocument(
        doc: Document,
        cfg: OnlyHavenSelectorConfig
    ): List<CreatorProfile> {
        val seen = linkedMapOf<String, CreatorProfile>()
        val elements = doc.select(cfg.profileCardSelector)

        elements.forEach { el ->
            val linkEl = if (el.tagName().equals("a", true)) el else el.selectFirst("a[href]") ?: return@forEach
            val href = UrlUtils.resolveUrl(doc.baseUri(), linkEl.attr("href"))
            if (href.isBlank()) return@forEach

            val (service, id) = extractServiceAndId(href) ?: return@forEach
            val name = el.selectFirst(cfg.profileNameSelector)?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: el.attr("data-name").takeIf { it.isNotBlank() }
                ?: linkEl.attr("title").takeIf { it.isNotBlank() }
                ?: id

            val imgEl = el.selectFirst("img")
            val avatar = UrlUtils.resolveUrl(
                doc.baseUri(),
                imgEl?.attr("data-src")?.ifBlank { imgEl.attr("src") }
            ).takeIf { it.isNotBlank() }

            val updatedRaw = el.attr("data-updated")
                .ifBlank { el.selectFirst("time")?.attr("datetime").orEmpty() }
                .ifBlank { el.selectFirst("time")?.text().orEmpty() }

            val postCount = el.attr("data-posts").toIntOrNull()
                ?: Regex("""(\d+)""").find(el.selectFirst(".count, .posts-count")?.text().orEmpty())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: 0

            val profile = CreatorProfile(
                id = id,
                name = name,
                service = service,
                profileUrl = href,
                avatarUrl = avatar,
                postCount = postCount,
                updatedEpochMs = DateUtils.parseFlexibleEpochMs(updatedRaw)
            )
            seen.putIfAbsent(profile.key, profile)
        }

        // Broad anchor fallback if custom selectors matched zero items
        if (seen.isEmpty()) {
            doc.select("a[href]").forEach { a ->
                val href = UrlUtils.resolveUrl(doc.baseUri(), a.attr("href"))
                val (service, id) = extractServiceAndId(href) ?: return@forEach
                val text = a.text().trim().ifBlank { id }
                if (text.length > 64) return@forEach
                val profile = CreatorProfile(
                    id = id,
                    name = text,
                    service = service,
                    profileUrl = href,
                    avatarUrl = UrlUtils.resolveUrl(doc.baseUri(), a.selectFirst("img")?.attr("src"))
                        .takeIf { it.isNotBlank() }
                )
                seen.putIfAbsent(profile.key, profile)
            }
        }
        return seen.values.toList()
    }

    private fun parsePostsFromDocument(
        doc: Document,
        owner: CreatorProfile?,
        cfg: OnlyHavenSelectorConfig
    ): List<MediaPost> {
        val seen = linkedMapOf<String, MediaPost>()
        val cards = doc.select(cfg.postCardSelector)

        cards.forEach { card ->
            val anchor = if (card.tagName().equals("a", true)) card else card.selectFirst("a[href]") ?: return@forEach
            val postUrl = UrlUtils.resolveUrl(doc.baseUri(), anchor.attr("href"))
            if (postUrl.isBlank()) return@forEach

            val (urlService, urlProfileId) = extractServiceAndId(postUrl) ?: (null to null)
            val service = owner?.service ?: card.attr("data-service").ifBlank { urlService ?: "onlyhaven" }
            val profileId = owner?.id ?: card.attr("data-user").ifBlank { urlProfileId ?: "unknown" }
            val profileName = owner?.name ?: card.attr("data-user-name").ifBlank { profileId }
            val profileKey = "${service.lowercase()}:${profileId.trim()}"

            val postId = card.attr("data-id")
                .ifBlank { postIdRegex.find(postUrl)?.groupValues?.getOrNull(1).orEmpty() }
                .ifBlank { UrlUtils.stableId(postUrl) }

            val title = card.selectFirst(cfg.postTitleSelector)?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: anchor.attr("title").ifBlank { "Publicación #$postId" }

            val dateEl = card.selectFirst(cfg.postDateSelector)
            val dateRaw = dateEl?.attr("datetime")?.ifBlank { dateEl.text() }
                ?: card.attr("data-published")
            val epochMs = DateUtils.parseFlexibleEpochMs(dateRaw)

            val imgEl = card.selectFirst("img")
            val cover = UrlUtils.resolveUrl(
                doc.baseUri(),
                imgEl?.attr("data-src")?.ifBlank { imgEl.attr("src") }
            ).takeIf { it.isNotBlank() }

            val attachmentsText = card.selectFirst(".post-card__footer, .attachments, .count")?.text().orEmpty()
            val mediaCount = Regex("""(\d+)""").find(attachmentsText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: if (cover != null) 1 else 0
            val looksVideo = card.select("video, .video-badge, .fa-video, [data-type='video']").isNotEmpty() ||
                attachmentsText.contains("video", ignoreCase = true)

            val post = MediaPost(
                id = postId,
                profileKey = profileKey,
                profileId = profileId,
                profileName = profileName,
                profileService = service,
                profileAvatarUrl = owner?.avatarUrl,
                postUrl = postUrl,
                title = title,
                coverUrl = cover,
                publishedEpochMs = epochMs,
                publishedLabel = dateRaw.trim(),
                mediaCount = mediaCount,
                videoCount = if (looksVideo) 1 else 0
            )
            seen.putIfAbsent(post.key, post)
        }
        return seen.values.toList()
    }

    private fun parsePostDetailFromDocument(
        doc: Document,
        base: MediaPost,
        cfg: OnlyHavenSelectorConfig
    ): MediaPost {
        val container: Element = doc.selectFirst(cfg.postMediaContainerSelector) ?: doc.body()
        val mediaItems = mutableListOf<MediaItem>()
        val seenUrls = linkedSetOf<String>()
        val externalLinks = linkedSetOf<String>()

        fun addItem(rawUrl: String?, preview: String? = null, forcedType: MediaType? = null, title: String = "") {
            val url = UrlUtils.resolveUrl(doc.baseUri(), rawUrl)
            if (url.isBlank() || !seenUrls.add(url)) return
            val type = forcedType ?: UrlUtils.guessMediaType(url)
            if (type == MediaType.LINK) {
                if (!UrlUtils.isSameDomain(url, baseUrl)) externalLinks.add(url)
                return
            }
            val absPreview = UrlUtils.resolveUrl(doc.baseUri(), preview).takeIf { it.isNotBlank() }
            mediaItems.add(
                MediaItem(
                    id = UrlUtils.stableId(url),
                    url = url,
                    previewUrl = absPreview ?: if (type == MediaType.IMAGE || type == MediaType.GIF) url else base.coverUrl,
                    type = type,
                    title = title,
                    extension = UrlUtils.extractExtension(url),
                    isExternal = !UrlUtils.isSameDomain(url, baseUrl),
                    originalHost = UrlUtils.extractHost(url),
                    referer = doc.baseUri()
                )
            )
        }

        // Videos first (so video posts surface players cleanly)
        container.select("video").forEach { video ->
            val poster = video.attr("poster")
            val directSrc = video.attr("src")
            if (directSrc.isNotBlank()) addItem(directSrc, poster, MediaType.VIDEO)
            video.select("source[src]").forEach { src ->
                addItem(src.attr("src"), poster, MediaType.VIDEO)
            }
        }

        // Full-res linked attachments & images
        container.select("a.fileThumb[href], a.post__attachment-link[href], a[download][href]").forEach { a ->
            val thumb = a.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } }
            val href = a.attr("href")
            addItem(href, thumb, title = a.text().trim())
        }

        // Inline gallery images
        container.select("img").forEach { img ->
            val src = img.attr("data-src").ifBlank { img.attr("src") }
            if (src.isBlank() || src.contains("avatar", true) || src.contains("icon", true)) return@forEach
            val parentHref = img.parent()?.takeIf { it.tagName().equals("a", true) }?.attr("href")
            val candidate = if (!parentHref.isNullOrBlank() && UrlUtils.guessMediaType(parentHref) != MediaType.LINK) {
                parentHref
            } else {
                src
            }
            addItem(candidate, src)
        }

        // External host links inside post content
        container.select("a[href]").forEach { a ->
            val abs = UrlUtils.resolveUrl(doc.baseUri(), a.attr("href"))
            if (abs.startsWith("http") && !UrlUtils.isSameDomain(abs, baseUrl) &&
                !abs.contains("patreon.com") && !abs.contains("twitter.com") && !abs.contains("x.com")
            ) {
                if (UrlUtils.guessMediaType(abs) != MediaType.LINK) {
                    addItem(abs, title = a.text().trim())
                } else {
                    externalLinks.add(abs)
                }
            }
        }

        // Meta tags fallback
        if (mediaItems.isEmpty()) {
            doc.select("meta[property='og:video'], meta[property='og:video:url']").forEach {
                addItem(it.attr("content"), forcedType = MediaType.VIDEO)
            }
            doc.select("meta[property='og:image']").forEach {
                addItem(it.attr("content"), forcedType = MediaType.IMAGE)
            }
        }

        val title = doc.selectFirst(".post__title, h1")?.text()?.trim()
            ?.takeIf { it.isNotBlank() } ?: base.title
        val desc = doc.selectFirst(".post__content, .post-body, .description")?.text()?.trim()
            ?.take(2000).orEmpty()
        val dateRaw = doc.selectFirst("time[datetime], .post__published")?.let {
            it.attr("datetime").ifBlank { it.text() }
        }.orEmpty()
        val parsedEpoch = DateUtils.parseFlexibleEpochMs(dateRaw).takeIf { it > 0L } ?: base.publishedEpochMs
        val tags = doc.select("a.tag, .post__tags a, [rel='tag']").map { it.text().trim() }
            .filter { it.isNotBlank() }.distinct()

        return base.copy(
            title = title,
            description = desc.ifBlank { base.description },
            coverUrl = base.coverUrl ?: mediaItems.firstOrNull()?.previewUrl,
            publishedEpochMs = parsedEpoch,
            publishedLabel = dateRaw.ifBlank { base.publishedLabel },
            items = mediaItems,
            externalLinks = externalLinks.toList(),
            mediaCount = mediaItems.size,
            videoCount = mediaItems.count { it.type == MediaType.VIDEO },
            tags = if (tags.isNotEmpty()) tags else base.tags,
            detailLoaded = true
        )
    }

    // ------------------- JSON Parsers -------------------

    private fun parseCreatorsJson(raw: String): List<CreatorProfile> {
        val array = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.str("id") ?: obj.str("user") ?: return@mapNotNull null
            val service = obj.str("service") ?: "onlyhaven"
            val name = obj.str("name") ?: obj.str("username") ?: id
            val updated = (obj["updated"] as? JsonPrimitive)?.longOrNull
                ?.let { if (it < 1_000_000_000_000L) it * 1000L else it }
                ?: DateUtils.parseFlexibleEpochMs(obj.str("updated"))
            val avatar = obj.str("avatar")?.let { UrlUtils.resolveUrl(baseUrl, it) }
            val profileUrl = UrlUtils.resolveUrl(baseUrl, "/$service/user/$id")
            CreatorProfile(
                id = id,
                name = name,
                service = service,
                profileUrl = profileUrl,
                avatarUrl = avatar?.takeIf { it.isNotBlank() },
                postCount = (obj["posts"] as? JsonPrimitive)?.intOrNull ?: 0,
                updatedEpochMs = updated
            )
        }
    }

    private fun parsePostsJson(raw: String, owner: CreatorProfile?): List<MediaPost> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["posts"] as? JsonArray) ?: (root["results"] as? JsonArray) ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            buildPostFromJson(obj, owner)
        }
    }

    private fun parseSinglePostJson(raw: String, fallback: MediaPost): MediaPost? {
        val obj = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
        val postObj = obj["post"] as? JsonObject ?: obj
        return buildPostFromJson(postObj, null, fallback)?.copy(detailLoaded = true)
    }

    private fun buildPostFromJson(
        obj: JsonObject,
        owner: CreatorProfile?,
        fallback: MediaPost? = null
    ): MediaPost? {
        val id = obj.str("id") ?: fallback?.id ?: return null
        val service = owner?.service ?: obj.str("service") ?: fallback?.profileService ?: "onlyhaven"
        val userId = owner?.id ?: obj.str("user") ?: fallback?.profileId ?: "unknown"
        val profileKey = "${service.lowercase()}:${userId.trim()}"
        val profileName = owner?.name ?: obj.str("user_name") ?: fallback?.profileName ?: userId
        val title = obj.str("title") ?: fallback?.title ?: "Publicación #$id"
        val content = obj.str("content") ?: fallback?.description.orEmpty()
        val pubRaw = obj.str("published") ?: obj.str("added") ?: fallback?.publishedLabel.orEmpty()
        val epochMs = DateUtils.parseFlexibleEpochMs(pubRaw).takeIf { it > 0L } ?: fallback?.publishedEpochMs ?: 0L

        val items = mutableListOf<MediaItem>()
        val seenUrls = linkedSetOf<String>()
        fun pushFileObj(fileObj: JsonObject?) {
            val path = fileObj?.str("path") ?: fileObj?.str("url") ?: return
            val fullUrl = UrlUtils.resolveUrl(baseUrl, path)
            if (fullUrl.isBlank() || !seenUrls.add(fullUrl)) return
            val type = UrlUtils.guessMediaType(fullUrl)
            items.add(
                MediaItem(
                    id = UrlUtils.stableId(fullUrl),
                    url = fullUrl,
                    previewUrl = if (type == MediaType.IMAGE || type == MediaType.GIF) fullUrl else null,
                    type = type,
                    title = fileObj.str("name").orEmpty(),
                    extension = UrlUtils.extractExtension(fullUrl),
                    referer = "$baseUrl/"
                )
            )
        }
        pushFileObj(obj["file"] as? JsonObject)
        (obj["attachments"] as? JsonArray)?.forEach { pushFileObj(it as? JsonObject) }

        val postUrl = UrlUtils.resolveUrl(baseUrl, "/$service/user/$userId/post/$id")
        val cover = items.firstOrNull { it.type == MediaType.IMAGE || it.type == MediaType.GIF }?.url
            ?: fallback?.coverUrl

        return MediaPost(
            id = id,
            profileKey = profileKey,
            profileId = userId,
            profileName = profileName,
            profileService = service,
            profileAvatarUrl = owner?.avatarUrl ?: fallback?.profileAvatarUrl,
            postUrl = postUrl,
            title = title,
            description = content,
            coverUrl = cover,
            publishedEpochMs = epochMs,
            publishedLabel = pubRaw,
            mediaCount = items.size.coerceAtLeast(fallback?.mediaCount ?: 0),
            videoCount = items.count { it.type == MediaType.VIDEO },
            items = if (items.isNotEmpty()) items else fallback?.items.orEmpty(),
            detailLoaded = items.isNotEmpty()
        )
    }

    // ------------------- Helpers -------------------

    private fun extractServiceAndId(url: String): Pair<String, String>? {
        userUrlRegex.find(url)?.let { m ->
            return m.groupValues[1].lowercase() to m.groupValues[2]
        }
        genericProfileRegex.find(url)?.let { m ->
            return "onlyhaven" to m.groupValues[1]
        }
        return null
    }

    private fun buildProfileFromUrl(url: String): CreatorProfile? {
        val (service, id) = extractServiceAndId(url) ?: return null
        return CreatorProfile(
            id = id,
            name = id,
            service = service,
            profileUrl = UrlUtils.resolveUrl(baseUrl, url)
        )
    }

    private fun extractNextPageUrl(doc: Document, cfg: OnlyHavenSelectorConfig): String? {
        val next = doc.selectFirst(cfg.nextPageSelector) ?: return null
        val href = UrlUtils.resolveUrl(doc.baseUri(), next.attr("href"))
        return href.takeIf { it.isNotBlank() && it != doc.baseUri() }
    }

    private fun sortProfiles(list: List<CreatorProfile>, sort: ProfileSort): List<CreatorProfile> =
        when (sort) {
            ProfileSort.RECENT -> list.sortedByDescending { it.updatedEpochMs }
            ProfileSort.POPULAR -> list.sortedByDescending { it.postCount }
            ProfileSort.NAME -> list.sortedBy { it.name.lowercase() }
            ProfileSort.FAVORITES -> list.sortedByDescending { it.addedAtEpochMs }
        }

    private fun applyPostFilter(posts: List<MediaPost>, filter: PostMediaFilter): List<MediaPost> =
        when (filter) {
            PostMediaFilter.ALL -> posts
            PostMediaFilter.VIDEOS -> posts.filter { it.hasVideo }
            PostMediaFilter.IMAGES -> posts.filter {
                it.items.any { m -> m.type == MediaType.IMAGE } || !it.hasVideo
            }
            PostMediaFilter.GIFS -> posts.filter { it.items.any { m -> m.type == MediaType.GIF } }
            PostMediaFilter.LINKS -> posts.filter { it.externalLinks.isNotEmpty() }
        }

    private fun JsonObject.str(key: String): String? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return prim.contentOrNull?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }
}
