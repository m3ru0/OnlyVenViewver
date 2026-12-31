package io.onlyhavenviewer.app.data.source

import io.onlyhavenviewer.app.data.model.CreatorProfile
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.PagedResult
import io.onlyhavenviewer.app.data.model.PostMediaFilter
import io.onlyhavenviewer.app.data.model.ProfileSort

/**
 * Lightweight Keiyoushi-style Filter hierarchy tailored for profile & post queries.
 */
sealed class OhvFilter<V>(val name: String, var state: V) {
    class Text(name: String, value: String = "") : OhvFilter<String>(name, value)
    class Select<T>(name: String, val options: List<T>, selectedIndex: Int = 0) :
        OhvFilter<Int>(name, selectedIndex) {
        val selected: T get() = options.getOrElse(state) { options.first() }
    }
    class Toggle(name: String, checked: Boolean = false) : OhvFilter<Boolean>(name, checked)
}

class OhvFilterList(private val filters: List<OhvFilter<*>>) : List<OhvFilter<*>> by filters {
    inline fun <reified T : OhvFilter<*>> findFirst(): T? = firstOrNull { it is T } as? T
}

/**
 * Architectural contract modeled after Keiyoushi's ParsedHttpSource:
 * isolates request building from HTML/JSON parsing so future mirrors or
 * extra sources can plug in cleanly.
 */
interface OhvParsedSource {
    val id: String
    val name: String
    val baseUrl: String

    fun defaultFilters(): OhvFilterList = OhvFilterList(
        listOf(
            OhvFilter.Select("Orden", ProfileSort.entries, 0),
            OhvFilter.Select("Contenido", PostMediaFilter.entries, 0)
        )
    )

    fun popularProfilesUrl(page: Int, sort: ProfileSort = ProfileSort.POPULAR): String
    fun searchProfilesUrl(query: String, page: Int, sort: ProfileSort = ProfileSort.RECENT): String
    fun profilePostsUrl(profile: CreatorProfile, page: Int): String

    suspend fun fetchPopularProfiles(page: Int, sort: ProfileSort = ProfileSort.POPULAR): PagedResult<CreatorProfile>
    suspend fun searchProfiles(query: String, page: Int, sort: ProfileSort = ProfileSort.RECENT): PagedResult<CreatorProfile>
    suspend fun fetchProfilePosts(
        profile: CreatorProfile,
        page: Int,
        filter: PostMediaFilter = PostMediaFilter.ALL
    ): PagedResult<MediaPost>
    suspend fun fetchPostDetail(post: MediaPost): MediaPost
    suspend fun fetchAccountFavoriteProfiles(): List<CreatorProfile>
    suspend fun fetchAccountFavoritePosts(): List<MediaPost>
}
