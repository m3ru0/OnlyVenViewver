package io.onlyhavenviewer.app.data.prefs

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.dataStore by preferencesDataStore(name = "onlyhavenviewer_settings")

enum class ReaderMode(val value: String, val label: String) {
    VERTICAL("vertical", "Vertical continua"),
    HORIZONTAL("horizontal", "Páginas horizontales");

    companion object {
        fun fromValue(v: String?): ReaderMode = entries.firstOrNull { it.value == v } ?: VERTICAL
    }
}

data class UserSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val hidePostsWithoutImages: Boolean = false,
    val readerMode: ReaderMode = ReaderMode.VERTICAL,
    val autoPlayVideos: Boolean = true,
    val compressLargeVideos: Boolean = true,
    val downloadTreeUri: String = "",
    val downloadFolderLabel: String = "",
    val creatorPostPageLimit: Int = 5,
    val feedPostsPerCreator: Int = 10,
    val lastAccountSyncMs: Long = 0L,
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

    val hasCustomDownloadFolder: Boolean
        get() = downloadTreeUri.isNotBlank()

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
        val COMPRESS_LARGE_VIDEOS = booleanPreferencesKey("compress_large_videos")
        val DOWNLOAD_TREE_URI = stringPreferencesKey("download_tree_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val CREATOR_POST_PAGE_LIMIT = intPreferencesKey("creator_post_page_limit")
        val FEED_POSTS_PER_CREATOR = intPreferencesKey("feed_posts_per_creator")
        val LAST_ACCOUNT_SYNC_MS = longPreferencesKey("last_account_sync_ms")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            baseUrl = prefs[Keys.BASE_URL] ?: UserSettings.DEFAULT_BASE_URL,
            hidePostsWithoutImages = prefs[Keys.HIDE_POSTS_WITHOUT_IMAGES] ?: false,
            readerMode = ReaderMode.fromValue(prefs[Keys.READER_MODE]),
            autoPlayVideos = prefs[Keys.AUTO_PLAY_VIDEOS] ?: true,
            compressLargeVideos = prefs[Keys.COMPRESS_LARGE_VIDEOS] ?: true,
            downloadTreeUri = prefs[Keys.DOWNLOAD_TREE_URI].orEmpty(),
            downloadFolderLabel = prefs[Keys.DOWNLOAD_FOLDER_LABEL].orEmpty(),
            creatorPostPageLimit = (prefs[Keys.CREATOR_POST_PAGE_LIMIT] ?: 5).coerceIn(1, 25),
            feedPostsPerCreator = (prefs[Keys.FEED_POSTS_PER_CREATOR] ?: 10).coerceIn(3, 30),
            lastAccountSyncMs = prefs[Keys.LAST_ACCOUNT_SYNC_MS] ?: 0L,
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

    suspend fun setCompressLargeVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COMPRESS_LARGE_VIDEOS] = enabled }
        cachedSettings = cachedSettings.copy(compressLargeVideos = enabled)
    }

    suspend fun setDownloadFolder(treeUri: Uri?) {
        if (treeUri == null) {
            context.dataStore.edit {
                it[Keys.DOWNLOAD_TREE_URI] = ""
                it[Keys.DOWNLOAD_FOLDER_LABEL] = ""
            }
            cachedSettings = cachedSettings.copy(downloadTreeUri = "", downloadFolderLabel = "")
            return
        }
        val docName = runCatching { DocumentFile.fromTreeUri(context, treeUri)?.name }.getOrNull()
        val label = docName?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfter(':')?.takeIf { it.isNotBlank() }
            ?: "Carpeta seleccionada"
        val uriString = treeUri.toString()
        context.dataStore.edit {
            it[Keys.DOWNLOAD_TREE_URI] = uriString
            it[Keys.DOWNLOAD_FOLDER_LABEL] = label
        }
        cachedSettings = cachedSettings.copy(
            downloadTreeUri = uriString,
            downloadFolderLabel = label,
        )
    }

    suspend fun setCreatorPostPageLimit(pages: Int) {
        val clamped = pages.coerceIn(1, 25)
        context.dataStore.edit { it[Keys.CREATOR_POST_PAGE_LIMIT] = clamped }
        cachedSettings = cachedSettings.copy(creatorPostPageLimit = clamped)
    }

    suspend fun setFeedPostsPerCreator(limit: Int) {
        val clamped = limit.coerceIn(3, 30)
        context.dataStore.edit { it[Keys.FEED_POSTS_PER_CREATOR] = clamped }
        cachedSettings = cachedSettings.copy(feedPostsPerCreator = clamped)
    }

    suspend fun setLastAccountSyncMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_ACCOUNT_SYNC_MS] = timestampMs }
        cachedSettings = cachedSettings.copy(lastAccountSyncMs = timestampMs)
    }
}
