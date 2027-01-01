package io.onlyhavenviewer.app.data.download

import android.app.Notification
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.onlyhavenviewer.app.R
import io.onlyhavenviewer.app.data.di.AppContainer
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return@withContext Result.failure()
        val rawUrl = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val rawFileName = inputData.getString(KEY_FILE_NAME) ?: "media"
        val creatorName = inputData.getString(KEY_CREATOR_NAME).orEmpty()
        val creatorId = inputData.getString(KEY_CREATOR_ID).orEmpty()
        val isVideo = inputData.getBoolean(KEY_IS_VIDEO, false)
        val resolveExternal = inputData.getBoolean(KEY_RESOLVE_EXTERNAL, false)

        val container = AppContainer.ensureInitialized(applicationContext)
        val store = container.store
        val client = container.client
        val prefs = container.preferences
        val resolver = container.externalLinkResolver
        val settings = prefs.getCurrent()

        DownloadScheduler.ensureNotificationChannel(applicationContext)
        val notifId = (downloadId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)

        var targetUrl = rawUrl
        var candidateName = rawFileName
        val extraHeaders = mutableMapOf<String, String>()
        var tempRawFile: File? = null
        var tempCompressedFile: File? = null

        try {
            val initialFileName = buildPrefixedFileName(creatorName, creatorId, candidateName, isVideo)
            store.upsertDownload(
                DownloadRecord(
                    id = downloadId,
                    workId = id.toString(),
                    url = rawUrl,
                    displayFileName = initialFileName,
                    creatorName = creatorName.ifBlank { creatorId },
                    creatorId = creatorId,
                    isVideo = isVideo,
                    status = if (resolveExternal) DownloadStatus.RESOLVING else DownloadStatus.DOWNLOADING,
                )
            )

            trySetForeground(
                notifId,
                applicationContext.getString(R.string.notif_download_title),
                initialFileName,
                progress = -1,
            )

            if (resolveExternal) {
                val resolved = resolver.resolve(rawUrl)
                if (resolved.requiresBrowser || resolved.downloadUrl.isNullOrBlank()) {
                    throw IOException(resolved.note ?: "Este enlace requiere abrirse en el WebView")
                }
                targetUrl = resolved.downloadUrl
                if (!resolved.fileName.isNullOrBlank()) {
                    candidateName = resolved.fileName
                }
                extraHeaders.putAll(resolved.headers)
            }

            val tmpDir = File(applicationContext.cacheDir, "ohv_dl_tmp").apply { mkdirs() }
            val rawFile = File(tmpDir, "raw_$downloadId.tmp")
            tempRawFile = rawFile

            val reqBuilder = Request.Builder().url(targetUrl).get()
            extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            var serverMime: String? = null
            var downloadedBytes = 0L
            var totalBytes = -1L

            client.mediaStreamOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Error HTTP ${resp.code} al descargar")
                }
                val body = resp.body ?: throw IOException("Respuesta vacía del servidor")
                serverMime = body.contentType()?.toString()
                totalBytes = body.contentLength()

                val effectiveName = buildPrefixedFileName(creatorName, creatorId, candidateName, isVideo)
                store.updateDownload(downloadId) {
                    it.copy(
                        displayFileName = effectiveName,
                        status = DownloadStatus.DOWNLOADING,
                        totalBytes = totalBytes,
                    )
                }

                var lastReportMs = 0L
                body.byteStream().use { input ->
                    FileOutputStream(rawFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        while (true) {
                            if (isStopped) throw IOException("Descarga cancelada")
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 450L) {
                                lastReportMs = now
                                val pct = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    -1
                                }
                                setProgress(
                                    workDataOf(
                                        PROGRESS_BYTES to downloadedBytes,
                                        PROGRESS_TOTAL to totalBytes,
                                        PROGRESS_PERCENT to pct,
                                    )
                                )
                                store.updateDownload(downloadId) {
                                    it.copy(
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                        progressPercent = pct.coerceAtLeast(0),
                                    )
                                }
                                updateProgressNotification(
                                    notifId = notifId,
                                    title = applicationContext.getString(R.string.notif_download_title),
                                    contentText = effectiveName,
                                    progress = pct,
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (isStopped) throw IOException("Descarga cancelada")

            var finalSourceFile: File = rawFile
            var finalFileName = buildPrefixedFileName(creatorName, creatorId, candidateName, isVideo)
            var finalMime = guessMimeType(finalFileName, isVideo, serverMime)
            var wasCompressed = false
            var compressedBytes = -1L
            val originalSize = rawFile.length()

            // Optimización automática si es video > 500 MB
            if (isVideo && settings.compressLargeVideos && originalSize > DownloadDefaults.COMPRESS_THRESHOLD_BYTES) {
                store.updateDownload(downloadId) {
                    it.copy(
                        status = DownloadStatus.COMPRESSING,
                        downloadedBytes = originalSize,
                        totalBytes = originalSize,
                        progressPercent = 0,
                    )
                }
                val compressTitle = applicationContext.getString(R.string.notif_compress_title)
                trySetForeground(
                    notifId = notifId,
                    title = compressTitle,
                    contentText = finalFileName,
                    progress = 0,
                )

                val outFile = File(tmpDir, "opt_$downloadId.mp4")
                tempCompressedFile = outFile
                val activeCompressName = finalFileName
                var lastPct = -1
                val compResult = VideoCompressor.compressUnder400Mb(
                    context = applicationContext,
                    inputFile = rawFile,
                    outputFile = outFile,
                    onProgress = { pct ->
                        if (!isStopped && pct != lastPct) {
                            lastPct = pct
                            updateProgressNotification(
                                notifId = notifId,
                                title = compressTitle,
                                contentText = "$activeCompressName · $pct%",
                                progress = pct,
                            )
                        }
                    },
                )

                compResult.onSuccess { res ->
                    if (res.compressedBytes in 1 until originalSize) {
                        finalSourceFile = res.outputFile
                        finalFileName = finalFileName.substringBeforeLast('.') + ".mp4"
                        finalMime = "video/mp4"
                        wasCompressed = true
                        compressedBytes = res.compressedBytes
                    }
                }
                // Si la compresión falla por falta de codec, se conserva el video original sin perder la descarga
            }

            store.updateDownload(downloadId) {
                it.copy(
                    status = DownloadStatus.SAVING,
                    displayFileName = finalFileName,
                    downloadedBytes = originalSize,
                    totalBytes = originalSize,
                    compressedBytes = compressedBytes,
                    wasCompressed = wasCompressed,
                    progressPercent = 99,
                )
            }

            val saved = saveToChosenFolderOrMediaStore(
                sourceFile = finalSourceFile,
                fileName = finalFileName,
                mimeType = finalMime,
                isVideo = isVideo,
                treeUriString = settings.downloadTreeUri,
                folderLabel = settings.downloadFolderLabel,
            )

            store.updateDownload(downloadId) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    displayFileName = finalFileName,
                    downloadedBytes = originalSize,
                    totalBytes = originalSize,
                    compressedBytes = compressedBytes,
                    wasCompressed = wasCompressed,
                    progressPercent = 100,
                    outputLocationLabel = saved.locationLabel,
                    outputUri = saved.uriString,
                )
            }

            postResultNotification(
                notifId = notifId,
                title = applicationContext.getString(R.string.notif_download_done),
                text = if (wasCompressed) {
                    "$finalFileName · ${formatFileSize(compressedBytes)} (optimizado)"
                } else {
                    "$finalFileName · ${saved.locationLabel}"
                },
                isError = false,
            )

            Result.success(workDataOf(KEY_OUTPUT_LABEL to saved.locationLabel))
        } catch (e: Exception) {
            val status = if (isStopped) DownloadStatus.CANCELLED else DownloadStatus.FAILED
            val msg = e.message?.takeIf { it.isNotBlank() } ?: "Error desconocido al descargar"
            store.updateDownload(downloadId) {
                it.copy(status = status, errorMessage = msg)
            }
            if (status == DownloadStatus.FAILED) {
                postResultNotification(
                    notifId = notifId,
                    title = applicationContext.getString(R.string.notif_download_failed),
                    text = msg,
                    isError = true,
                )
            }
            Result.failure(workDataOf(KEY_ERROR to msg))
        } finally {
            runCatching { tempRawFile?.delete() }
            runCatching { tempCompressedFile?.delete() }
        }
    }

    private data class SavedFile(
        val uriString: String,
        val locationLabel: String,
    )

    private fun saveToChosenFolderOrMediaStore(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        isVideo: Boolean,
        treeUriString: String,
        folderLabel: String,
    ): SavedFile {
        // 1. Si el usuario eligió una carpeta personalizada (SAF)
        if (treeUriString.isNotBlank()) {
            val safResult = runCatching {
                val treeUri = Uri.parse(treeUriString)
                val root = DocumentFile.fromTreeUri(applicationContext, treeUri)
                    ?: throw IOException("No se pudo acceder a la carpeta elegida")
                if (!root.canWrite()) {
                    throw IOException("Sin permisos de escritura en la carpeta elegida")
                }
                val doc = root.createFile(mimeType, fileName)
                    ?: throw IOException("No se pudo crear $fileName en la carpeta")
                applicationContext.contentResolver.openOutputStream(doc.uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: throw IOException("No se pudo abrir el flujo de escritura SAF")
                val label = folderLabel.ifBlank { root.name ?: "Carpeta elegida" }
                SavedFile(doc.uri.toString(), "$label/$fileName")
            }
            if (safResult.isSuccess) return safResult.getOrThrow()
        }

        // 2. Respaldo en MediaStore (Android 10+) o almacenamiento público (Android 8-9)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relDir = if (isVideo) {
                "${Environment.DIRECTORY_MOVIES}/OnlyHavenViewer"
            } else {
                "${Environment.DIRECTORY_PICTURES}/OnlyHavenViewer"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = applicationContext.contentResolver.insert(collection, values)
                ?: throw IOException("No se pudo crear el archivo en galería")
            try {
                applicationContext.contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: throw IOException("No se pudo escribir en galería")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                applicationContext.contentResolver.update(uri, values, null, null)
            } catch (e: Exception) {
                applicationContext.contentResolver.delete(uri, null, null)
                throw e
            }
            SavedFile(uri.toString(), "$relDir/$fileName")
        } else {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            )
            val targetDir = File(baseDir, "OnlyHavenViewer").apply { mkdirs() }
            val targetFile = File(targetDir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { out -> input.copyTo(out) }
            }
            SavedFile(Uri.fromFile(targetFile).toString(), targetFile.absolutePath)
        }
    }

    private suspend fun trySetForeground(
        notifId: Int,
        title: String,
        contentText: String,
        progress: Int,
    ) {
        val notification = buildProgressNotification(title, contentText, progress)
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
        runCatching { setForeground(info) }
    }

    private fun updateProgressNotification(
        notifId: Int,
        title: String,
        contentText: String,
        progress: Int,
    ) {
        val notification = buildProgressNotification(title, contentText, progress)
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
        }
    }

    private fun buildProgressNotification(
        title: String,
        contentText: String,
        progress: Int,
    ): Notification {
        return NotificationCompat.Builder(applicationContext, DownloadDefaults.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setColor(SCARLET_COLOR_INT)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress.coerceIn(0, 100), progress < 0)
            .build()
    }

    private fun postResultNotification(
        notifId: Int,
        title: String,
        text: String,
        isError: Boolean,
    ) {
        val notification = NotificationCompat.Builder(applicationContext, DownloadDefaults.CHANNEL_ID)
            .setSmallIcon(
                if (isError) android.R.drawable.stat_notify_error
                else android.R.drawable.stat_sys_download_done
            )
            .setColor(SCARLET_COLOR_INT)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_URL = "url"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_CREATOR_NAME = "creator_name"
        const val KEY_CREATOR_ID = "creator_id"
        const val KEY_IS_VIDEO = "is_video"
        const val KEY_RESOLVE_EXTERNAL = "resolve_external"

        const val KEY_OUTPUT_LABEL = "output_label"
        const val KEY_ERROR = "error"

        const val PROGRESS_BYTES = "progress_bytes"
        const val PROGRESS_TOTAL = "progress_total"
        const val PROGRESS_PERCENT = "progress_percent"

        private const val SCARLET_COLOR_INT = 0xFFF5332C.toInt()
    }
}
