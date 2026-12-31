package io.onlyhavenviewer.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.onlyhavenviewer.app.data.model.AppSettings
import io.onlyhavenviewer.app.data.util.UrlUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.ohvSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ohv_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val CUSTOM_UA = stringPreferencesKey("custom_user_agent")
        val DOWNLOAD_TREE_URI = stringPreferencesKey("download_tree_uri")
        val SUBFOLDER_PER_PROFILE = booleanPreferencesKey("subfolder_per_profile")
        val AUTO_COMPRESS_VIDEOS = booleanPreferencesKey("auto_compress_videos")
        val COMPRESS_THRESHOLD_MB = intPreferencesKey("compress_threshold_mb")
        val COMPRESS_TARGET_MB = intPreferencesKey("compress_target_mb")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val BLUR_PREVIEWS = booleanPreferencesKey("blur_previews")
        val AUTO_REFRESH_FEED = booleanPreferencesKey("auto_refresh_feed")
        val SYNC_AFTER_LOGIN = booleanPreferencesKey("sync_after_login")
        val SELECTOR_CONFIG_JSON = stringPreferencesKey("selector_config_json")
        val LAST_FEED_REFRESH = longPreferencesKey("last_feed_refresh_ms")
        val SESSION_LOGGED_IN = booleanPreferencesKey("session_logged_in")
        val SESSION_ACCOUNT_NAME = stringPreferencesKey("session_account_name")
        val SESSION_LAST_SYNC = longPreferencesKey("session_last_sync_ms")
    }

    val settingsFlow: Flow<AppSettings> = context.ohvSettingsDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            AppSettings(
                baseUrl = prefs[Keys.BASE_URL] ?: AppSettings.DEFAULT_BASE_URL,
                customUserAgent = prefs[Keys.CUSTOM_UA].orEmpty(),
                downloadTreeUri = prefs[Keys.DOWNLOAD_TREE_URI].orEmpty(),
                subfolderPerProfile = prefs[Keys.SUBFOLDER_PER_PROFILE] ?: true,
                autoCompressVideos = prefs[Keys.AUTO_COMPRESS_VIDEOS] ?: true,
                compressThresholdMb = prefs[Keys.COMPRESS_THRESHOLD_MB]
                    ?: AppSettings.DEFAULT_COMPRESS_THRESHOLD_MB,
                compressTargetMb = prefs[Keys.COMPRESS_TARGET_MB]
                    ?: AppSettings.DEFAULT_COMPRESS_TARGET_MB,
                gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 2).coerceIn(2, 4),
                blurPreviews = prefs[Keys.BLUR_PREVIEWS] ?: false,
                autoRefreshFeedOnStart = prefs[Keys.AUTO_REFRESH_FEED] ?: true,
                syncFavoritesAfterLogin = prefs[Keys.SYNC_AFTER_LOGIN] ?: true,
                selectorConfigJson = prefs[Keys.SELECTOR_CONFIG_JSON].orEmpty(),
                lastFeedRefreshEpochMs = prefs[Keys.LAST_FEED_REFRESH] ?: 0L
            )
        }

    val sessionMetaFlow: Flow<Triple<Boolean, String, Long>> = context.ohvSettingsDataStore.data
        .catch { ex -> if (ex is IOException) emit(emptyPreferences()) else throw ex }
        .map { prefs ->
            Triple(
                prefs[Keys.SESSION_LOGGED_IN] ?: false,
                prefs[Keys.SESSION_ACCOUNT_NAME].orEmpty(),
                prefs[Keys.SESSION_LAST_SYNC] ?: 0L
            )
        }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun setBaseUrl(raw: String) {
        val clean = UrlUtils.normalizeBaseUrl(raw, AppSettings.DEFAULT_BASE_URL)
        context.ohvSettingsDataStore.edit { it[Keys.BASE_URL] = clean }
    }

    suspend fun setCustomUserAgent(ua: String) {
        context.ohvSettingsDataStore.edit { it[Keys.CUSTOM_UA] = ua.trim() }
    }

    suspend fun setDownloadTreeUri(uriString: String) {
        context.ohvSettingsDataStore.edit { it[Keys.DOWNLOAD_TREE_URI] = uriString.trim() }
    }

    suspend fun setSubfolderPerProfile(enabled: Boolean) {
        context.ohvSettingsDataStore.edit { it[Keys.SUBFOLDER_PER_PROFILE] = enabled }
    }

    suspend fun setAutoCompressVideos(enabled: Boolean) {
        context.ohvSettingsDataStore.edit { it[Keys.AUTO_COMPRESS_VIDEOS] = enabled }
    }

    suspend fun setCompressionLimits(thresholdMb: Int, targetMb: Int) {
        val safeThreshold = thresholdMb.coerceIn(100, 2000)
        val safeTarget = targetMb.coerceIn(50, safeThreshold - 20)
        context.ohvSettingsDataStore.edit {
            it[Keys.COMPRESS_THRESHOLD_MB] = safeThreshold
            it[Keys.COMPRESS_TARGET_MB] = safeTarget
        }
    }

    suspend fun setGridColumns(columns: Int) {
        context.ohvSettingsDataStore.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(2, 4) }
    }

    suspend fun setBlurPreviews(enabled: Boolean) {
        context.ohvSettingsDataStore.edit { it[Keys.BLUR_PREVIEWS] = enabled }
    }

    suspend fun setAutoRefreshFeed(enabled: Boolean) {
        context.ohvSettingsDataStore.edit { it[Keys.AUTO_REFRESH_FEED] = enabled }
    }

    suspend fun setSyncAfterLogin(enabled: Boolean) {
        context.ohvSettingsDataStore.edit { it[Keys.SYNC_AFTER_LOGIN] = enabled }
    }

    suspend fun setSelectorConfigJson(rawJson: String) {
        context.ohvSettingsDataStore.edit { it[Keys.SELECTOR_CONFIG_JSON] = rawJson.trim() }
    }

    suspend fun setLastFeedRefresh(epochMs: Long) {
        context.ohvSettingsDataStore.edit { it[Keys.LAST_FEED_REFRESH] = epochMs }
    }

    suspend fun updateSessionMeta(isLoggedIn: Boolean, accountName: String, lastSyncMs: Long) {
        context.ohvSettingsDataStore.edit {
            it[Keys.SESSION_LOGGED_IN] = isLoggedIn
            it[Keys.SESSION_ACCOUNT_NAME] = accountName.trim()
            if (!isLoggedIn) {
                it.remove(Keys.SESSION_LAST_SYNC)
            } else if (lastSyncMs > 0L) {
                it[Keys.SESSION_LAST_SYNC] = lastSyncMs
            }
        }
    }
}
