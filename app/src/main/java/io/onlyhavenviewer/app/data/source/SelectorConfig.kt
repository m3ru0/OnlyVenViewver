package io.onlyhavenviewer.app.data.source

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Keiyoushi-inspired runtime-editable selector & endpoint profile.
 * Allows adjusting paths or CSS selectors from Settings without recompiling if the site layout shifts.
 */
@Serializable
data class OnlyHavenSelectorConfig(
    val sourceName: String = "OnlyHaven",
    // Page paths relative to AppSettings.baseUrl
    val popularPathTemplate: String = "/artists?page={page}&sort={sort}",
    val searchPathTemplate: String = "/artists?q={query}&page={page}&sort={sort}",
    val profilePathTemplate: String = "/{service}/user/{id}?o={offset}",
    val favoritesPathTemplate: String = "/account/favorites/artists",
    val favoritePostsPathTemplate: String = "/account/favorites/posts",
    val pageSize: Int = 50,
    // Optional JSON API paths (tried cleanly before HTML fallback)
    val apiCreatorsPath: String = "/api/v1/creators.txt",
    val apiProfilePostsTemplate: String = "/api/v1/{service}/user/{id}/posts?o={offset}",
    val apiFavoriteCreatorsPath: String = "/api/v1/account/favorites?type=artist",
    val apiFavoritePostsPath: String = "/api/v1/account/favorites?type=post",
    // CSS selectors for Jsoup HTML extraction
    val profileCardSelector: String =
        "a.user-card, article.user-card, div.card-list__items a[href*='/user/'], a[href*='/creator/'], a[href*='/profile/']",
    val profileNameSelector: String =
        ".user-card__name, .card__title, h2, h3, strong",
    val postCardSelector: String =
        "article.post-card, div.post-card, article[data-id], div.card-list__items article, a.post-card__link",
    val postTitleSelector: String =
        ".post-card__header, .post__title, h1, h2, h3, .title",
    val postDateSelector: String =
        "time[datetime], time, .timestamp, .post-card__footer time, .post__published",
    val postMediaContainerSelector: String =
        ".post__files, .post__content, .post-body, .gallery, main, article",
    val nextPageSelector: String =
        "a.next, a[rel='next'], a.paginator__next, li.next a, a:matchesOwn(^(Next|Siguiente|›|»)$)"
) {
    companion object {
        private val configJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        fun fromJsonOrDefault(raw: String): OnlyHavenSelectorConfig {
            if (raw.isBlank()) return OnlyHavenSelectorConfig()
            return runCatching {
                configJson.decodeFromString<OnlyHavenSelectorConfig>(raw)
            }.getOrDefault(OnlyHavenSelectorConfig())
        }

        fun toPrettyJson(config: OnlyHavenSelectorConfig): String =
            Json {
                prettyPrint = true
                encodeDefaults = true
            }.encodeToString(serializer(), config)
    }
}
