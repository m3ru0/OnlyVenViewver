package io.onlyhavenviewer.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val customUserAgent: String = "",
    val downloadTreeUri: String = "",
    val subfolderPerProfile: Boolean = true,
    val autoCompressVideos: Boolean = true,
    val compressThresholdMb: Int = DEFAULT_COMPRESS_THRESHOLD_MB,
    val compressTargetMb: Int = DEFAULT_COMPRESS_TARGET_MB,
    val gridColumns: Int = 2,
    val blurPreviews: Boolean = false,
    val autoRefreshFeedOnStart: Boolean = true,
    val syncFavoritesAfterLogin: Boolean = true,
    val selectorConfigJson: String = "",
    val lastFeedRefreshEpochMs: Long = 0L
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://cum.st"
        const val DEFAULT_COMPRESS_THRESHOLD_MB = 500
        const val DEFAULT_COMPRESS_TARGET_MB = 380
    }
}

@Serializable
data class SessionState(
    val isLoggedIn: Boolean = false,
    val accountName: String = "",
    val cookieCount: Int = 0,
    val hasCloudflareClearance: Boolean = false,
    val userAgent: String = "",
    val lastSyncEpochMs: Long = 0L,
    val lastSyncError: String? = null
)

@Serializable
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPRESSING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class DownloadRecord(
    val id: String,
    val postKey: String,
    val profileKey: String,
    val profileName: String,
    val sourceUrl: String,
    val referer: String? = null,
    val fileName: String,
    val mimeType: String = "application/octet-stream",
    val savedUri: String? = null,
    val mediaType: MediaType = MediaType.IMAGE,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val originalBytes: Long = 0L,
    val finalBytes: Long = 0L,
    val wasCompressed: Boolean = false,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)
