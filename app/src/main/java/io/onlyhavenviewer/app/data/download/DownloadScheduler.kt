package io.onlyhavenviewer.app.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.onlyhavenviewer.app.R
import io.onlyhavenviewer.app.data.local.LocalJsonStore
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.DownloadStatus
import java.util.UUID

class DownloadScheduler(
    private val context: Context,
    private val store: LocalJsonStore,
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    suspend fun enqueueDownload(
        url: String,
        suggestedFileName: String,
        creatorName: String?,
        creatorId: String,
        isVideo: Boolean,
        resolveExternal: Boolean = false,
    ): String {
        ensureNotificationChannel(context)
        val downloadId = UUID.randomUUID().toString()
        val displayName = buildPrefixedFileName(creatorName, creatorId, suggestedFileName, isVideo)

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_DOWNLOAD_ID to downloadId,
                    DownloadWorker.KEY_URL to url,
                    DownloadWorker.KEY_FILE_NAME to suggestedFileName,
                    DownloadWorker.KEY_CREATOR_NAME to (creatorName ?: creatorId),
                    DownloadWorker.KEY_CREATOR_ID to creatorId,
                    DownloadWorker.KEY_IS_VIDEO to isVideo,
                    DownloadWorker.KEY_RESOLVE_EXTERNAL to resolveExternal,
                )
            )
            .addTag(TAG_ALL_DOWNLOADS)
            .addTag("ohv_dl_$downloadId")
            .build()

        store.upsertDownload(
            DownloadRecord(
                id = downloadId,
                workId = request.id.toString(),
                url = url,
                displayFileName = displayName,
                creatorName = creatorName?.takeIf { it.isNotBlank() } ?: creatorId,
                creatorId = creatorId,
                isVideo = isVideo,
                status = DownloadStatus.QUEUED,
            )
        )

        workManager.enqueueUniqueWork(
            "ohv_download_$downloadId",
            ExistingWorkPolicy.KEEP,
            request,
        )
        return downloadId
    }

    suspend fun cancelDownload(downloadId: String) {
        workManager.cancelUniqueWork("ohv_download_$downloadId")
        store.updateDownload(downloadId) {
            it.copy(status = DownloadStatus.CANCELLED)
        }
    }

    companion object {
        const val TAG_ALL_DOWNLOADS = "onlyhaven_downloads"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(DownloadDefaults.CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                DownloadDefaults.CHANNEL_ID,
                context.getString(R.string.channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
