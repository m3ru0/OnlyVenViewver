package io.onlyhavenviewer.app.data.download

import android.content.Context
import io.onlyhavenviewer.app.data.model.AppSettings
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.data.model.MediaItem
import io.onlyhavenviewer.app.data.model.MediaType
import io.onlyhavenviewer.app.data.network.OhvHttpClient
import io.onlyhavenviewer.app.data.util.UrlAndDateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class DownloadTaskState(
    val id: String,
    val title: String,
    val profileName: String,
    val mediaType: MediaType,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val outputPath: String? = null,
    val message: String? = null
)

class OnlyHavenDownloadManager(
    private val context: Context,
    private val httpClient: OhvHttpClient,
    private val safStorage: SafStorageManager = SafStorageManager(context),
    private val videoCompressor: VideoCompressor = VideoCompressor()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow<List<DownloadTaskState>>(emptyList())
    val tasks: StateFlow<List<DownloadTaskState>> = _tasks.asStateFlow()

    fun enqueue(
        item: MediaItem,
        profileName: String,
        settings: AppSettings,
        onRecordUpdated: (DownloadRecord) -> Unit = {}
    ): String {
        val taskId = UUID.randomUUID().toString()
        val initial = DownloadTaskState(
            id = taskId,
            title = item.fileName ?: "archivo_${item.id}",
            profileName = profileName,
            mediaType = item.type,
            status = DownloadStatus.QUEUED
        )
        _tasks.update { listOf(initial) + it }

        scope.launch {
            executeTask(
                taskId = taskId,
                item = item,
                profileName = profileName,
                settings = settings,
                onRecordUpdated = onRecordUpdated
            )
        }
        return taskId
    }

    private suspend fun executeTask(
        taskId: String,
        item: MediaItem,
        profileName: String,
        settings: AppSettings,
        onRecordUpdated: (DownloadRecord) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "ohv_downloads").apply { mkdirs() }
        val originalName = item.fileName
            ?: UrlAndDateUtils.extractFileName(item.url)
            ?: "media_${item.id}.bin"
        val tempDownloadFile = File(cacheDir, "${taskId}_raw_$originalName")
        val tempCompressedFile = File(cacheDir, "${taskId}_comp_$originalName")

        try {
            updateTask(taskId) { it.copy(status = DownloadStatus.DOWNLOADING, progress = 0f) }

            val requestBuilder = Request.Builder().url(item.url)
            httpClient.headersFor(item.url).forEach { (k, v) -> requestBuilder.header(k, v) }

            httpClient.downloadClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} al descargar $originalName")
                }
                val body = response.body ?: error("Respuesta vacia para $originalName")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                FileOutputStream(tempDownloadFile).use { fos ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            val p = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes) else 0f
                            updateTask(taskId) {
                                it.copy(
                                    progress = p.coerceIn(0f, 1f),
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                        fos.flush()
                    }
                }
            }

            var finalSource = tempDownloadFile
            var note: String? = null
            if (settings.autoCompressLargeVideos && item.type == MediaType.VIDEO) {
                if (tempDownloadFile.length() > VideoCompressionConfig.DEFAULT_THRESHOLD_BYTES) {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.COMPRESSING,
                            progress = 0f,
                            message = "Comprimiendo video (>500 MB -> <400 MB)..."
                        )
                    }
                    when (val result = videoCompressor.compressIfNeeded(tempDownloadFile, tempCompressedFile) { p ->
                        updateTask(taskId) { it.copy(progress = p) }
                    }) {
                        is CompressionResult.Compressed -> {
                            finalSource = tempCompressedFile
                            note = "Comprimido a ${result.outputBytes / (1024 * 1024)} MB"
                        }
                        is CompressionResult.Skipped -> {
                            note = result.reason
                        }
                        is CompressionResult.Failed -> {
                            note = "Compresion omitida: ${result.error.message}"
                        }
                    }
                }
            }

            val mimeType = item.mimeType ?: UrlAndDateUtils.guessMimeType(originalName)
            val target = safStorage.createTarget(
                treeUriString = settings.downloadFolderUri,
                profileName = profileName,
                originalFileName = originalName,
                mimeType = mimeType,
                useSubfolderPerProfile = settings.useSubfolderPerProfile,
                useProfilePrefix = settings.useProfilePrefix
            )

            safStorage.writeFileToTarget(finalSource, target)

            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    outputPath = target.relativePath,
                    message = note ?: "Guardado en ${target.relativePath}"
                )
            }

            onRecordUpdated(
                DownloadRecord(
                    id = taskId,
                    mediaId = item.id,
                    profileName = profileName,
                    fileName = target.displayName,
                    savedPath = target.relativePath,
                    sizeBytes = finalSource.length(),
                    status = DownloadStatus.COMPLETED,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } catch (t: Throwable) {
            updateTask(taskId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    message = t.message ?: "Error desconocido"
                )
            }
            onRecordUpdated(
                DownloadRecord(
                    id = taskId,
                    mediaId = item.id,
                    profileName = profileName,
                    fileName = originalName,
                    savedPath = "",
                    sizeBytes = 0L,
                    status = DownloadStatus.FAILED,
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } finally {
            if (tempDownloadFile.exists()) tempDownloadFile.delete()
            if (tempCompressedFile.exists()) tempCompressedFile.delete()
        }
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.COMPRESSING
            }
        }
    }

    private fun updateTask(id: String, transform: (DownloadTaskState) -> DownloadTaskState) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }
}
