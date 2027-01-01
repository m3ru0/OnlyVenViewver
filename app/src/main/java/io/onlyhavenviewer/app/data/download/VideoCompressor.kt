package io.onlyhavenviewer.app.data.download

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CompressionResult(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val appliedBitrateBps: Int,
)

@OptIn(UnstableApi::class)
object VideoCompressor {

    private data class VideoProbe(
        val durationMs: Long,
        val width: Int,
        val height: Int,
    )

    private fun probeVideo(file: File): VideoProbe {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            VideoProbe(durationMs = duration, width = width, height = height)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Optimiza un video pesado (>500 MB) mediante Media3 Transformer (H.264 + AAC)
     * calculando bitrate objetivo para dejarlo por debajo de 400 MB con calidad limpia.
     * Solo reduce resolución a 1080p en el lado corto si el original es mayor (p. ej. 4K).
     */
    suspend fun compressUnder400Mb(
        context: Context,
        inputFile: File,
        outputFile: File,
        onProgress: (Int) -> Unit = {},
    ): Result<CompressionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val originalBytes = inputFile.length()
            val probe = probeVideo(inputFile)
            if (probe.durationMs <= 0L) {
                throw IllegalStateException("No se pudo leer la duración del video para optimizarlo")
            }

            if (outputFile.exists()) outputFile.delete()
            outputFile.parentFile?.mkdirs()

            val audioBps = if (probe.durationMs > 90L * 60L * 1000L) 96_000 else 128_000
            val targetBitrate = estimateTargetVideoBitrateBps(
                durationMs = probe.durationMs,
                targetBytes = DownloadDefaults.TARGET_COMPRESSED_BYTES,
                audioBitrateBps = audioBps,
            )

            val shortSide = minOf(probe.width, probe.height)
            val videoEffects: List<Effect> = if (shortSide > 1080) {
                val targetW = ((((probe.width.toLong() * 1080L + shortSide / 2) / shortSide).toInt() / 2) * 2).coerceAtLeast(2)
                val targetH = ((((probe.height.toLong() * 1080L + shortSide / 2) / shortSide).toInt() / 2) * 2).coerceAtLeast(2)
                listOf(
                    Presentation.createForWidthAndHeight(
                        targetW,
                        targetH,
                        Presentation.LAYOUT_SCALE_TO_FIT
                    )
                )
            } else {
                emptyList()
            }
            // Transformer exige invocación y consulta de progreso en el Main Looper
            withContext(Dispatchers.Main.immediate) {
                coroutineScope {
                    val progressScope = this
                    var progressJob: Job? = null
                    suspendCancellableCoroutine<Unit> { cont ->
                    val videoSettings = VideoEncoderSettings.Builder()
                        .setBitrate(targetBitrate)
                        .build()

                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(videoSettings)
                        .setEnableFallback(true)
                        .build()

                    val transformer = Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult,
                            ) {
                                progressJob?.cancel()
                                onProgress(100)
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                progressJob?.cancel()
                                if (cont.isActive) cont.resumeWithException(exportException)
                            }
                        })
                        .build()

                    val mediaItem = MediaItem.fromUri(Uri.fromFile(inputFile))
                    val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()

                    val progressHolder = ProgressHolder()
                    progressJob = progressScope.launch {
                        while (isActive && cont.isActive) {
                            val state = transformer.getProgress(progressHolder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(progressHolder.progress.coerceIn(0, 99))
                            }
                            delay(450L)
                        }
                    }

                    cont.invokeOnCancellation {
                        progressJob?.cancel()
                        runCatching { transformer.cancel() }
                        runCatching { outputFile.delete() }
                    }

                        transformer.start(editedMediaItem, outputFile.absolutePath)
                    }
                }
            }

            val finalSize = outputFile.length()
            if (!outputFile.exists() || finalSize <= 0L) {
                throw IllegalStateException("El archivo optimizado quedó vacío")
            }

            CompressionResult(
                outputFile = outputFile,
                originalBytes = originalBytes,
                compressedBytes = finalSize,
                appliedBitrateBps = targetBitrate,
            )
        }
    }
}
