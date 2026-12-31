package io.onlyhavenviewer.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.dataStore by preferencesDataStore(name = "onlyhaven_settings")

enum class ReaderMode(val value: String, val label: String) {
    VERTICAL("vertical", "Vertical continua"),
    HORIZONTAL("horizontal", "Páginas horizontales");

    companion object {
        fun fromValue(v: String?): ReaderMode = entries.firstOrNull { it.value == v } ?: VERTICAL
    }
}

enum class ThemeMode(val value: String, val label: String) {
    SYSTEM("system", "Sistema"),
    LIGHT("light", "Claro"),
    DARK("dark", "Oscuro");

    companion object {
        fun fromValue(v: String?): ThemeMode = entries.firstOrNull { it.value == v } ?: DARK
    }
}

data class UserSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val hidePostsWithoutImages: Boolean = false,
    val readerMode: ReaderMode = ReaderMode.VERTICAL,
    val autoPlayVideos: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val creatorPostPageLimit: Int = 5,
) {
    val normalizedBaseUrl: String
        get() = normalizeBaseUrl(baseUrl)

    val imgUrl: String
        get() {
            val http = normalizedBaseUrl.toHttpUrlOrNull() ?: return "https://img.cum.st"
            val host = http.host.removePrefix("www.")
            return "${http.scheme}://img.$host"
        }

    val cdnUrl: String
        get() {
            val http = normalizedBaseUrl.toHttpUrlOrNull() ?: return "https://cdn.cum.st"
            val host = http.host.removePrefix("www.")
            return "${http.scheme}://cdn.$host"
        }

    companion object {
        const val DEFAULT_BASE_URL = "https://cum.st"

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            val withScheme = when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.isNotBlank() -> "https://$trimmed"
                else -> DEFAULT_BASE_URL
            }
            val parsed = withScheme.toHttpUrlOrNull() ?: return DEFAULT_BASE_URL
            return "${parsed.scheme}://${parsed.host}"
        }
    }
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val HIDE_POSTS_WITHOUT_IMAGES = booleanPreferencesKey("hide_posts_without_images")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val AUTO_PLAY_VIDEOS = booleanPreferencesKey("auto_play_videos")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CREATOR_POST_PAGE_LIMIT = intPreferencesKey("creator_post_page_limit")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            baseUrl = prefs[Keys.BASE_URL] ?: UserSettings.DEFAULT_BASE_URL,
            hidePostsWithoutImages = prefs[Keys.HIDE_POSTS_WITHOUT_IMAGES] ?: false,
            readerMode = ReaderMode.fromValue(prefs[Keys.READER_MODE]),
            autoPlayVideos = prefs[Keys.AUTO_PLAY_VIDEOS] ?: true,
            themeMode = ThemeMode.fromValue(prefs[Keys.THEME_MODE]),
            creatorPostPageLimit = (prefs[Keys.CREATOR_POST_PAGE_LIMIT] ?: 5).coerceIn(1, 25),
        )
    }

    @Volatile
    var cachedSettings: UserSettings = UserSettings()
        private set

    suspend fun getCurrent(): UserSettings {
        val current = settingsFlow.first()
        cachedSettings = current
        return current
    }

    fun updateCache(settings: UserSettings) {
        cachedSettings = settings
    }

    suspend fun setBaseUrl(raw: String) {
        val normalized = UserSettings.normalizeBaseUrl(raw)
        context.dataStore.edit { it[Keys.BASE_URL] = normalized }
        cachedSettings = cachedSettings.copy(baseUrl = normalized)
    }

    suspend fun setHidePostsWithoutImages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_POSTS_WITHOUT_IMAGES] = enabled }
        cachedSettings = cachedSettings.copy(hidePostsWithoutImages = enabled)
    }

    suspend fun setReaderMode(mode: ReaderMode) {
        context.dataStore.edit { it[Keys.READER_MODE] = mode.value }
        cachedSettings = cachedSettings.copy(readerMode = mode)
    }

    suspend fun setAutoPlayVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_VIDEOS] = enabled }
        cachedSettings = cachedSettings.copy(autoPlayVideos = enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.value }
        cachedSettings = cachedSettings.copy(themeMode = mode)
    }

    suspend fun setCreatorPostPageLimit(pages: Int) {
        val clamped = pages.coerceIn(1, 25)
        context.dataStore.edit { it[Keys.CREATOR_POST_PAGE_LIMIT] = clamped }
        cachedSettings = cachedSettings.copy(creatorPostPageLimit = clamped)
    }
}
