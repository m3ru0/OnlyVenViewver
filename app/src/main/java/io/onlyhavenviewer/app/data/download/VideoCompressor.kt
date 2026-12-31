package io.onlyhavenviewer.app.data.download

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

class VideoCompressor(
    private val config: VideoCompressionConfig = VideoCompressionConfig()
) {

    suspend fun compressIfNeeded(
        inputFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): CompressionResult = withContext(Dispatchers.IO) {
        val originalSize = inputFile.length()
        if (!config.shouldCompress(originalSize, isVideo = true)) {
            return@withContext CompressionResult.Skipped(
                reason = "Archivo <= 500 MB",
                fileSizeBytes = originalSize
            )
        }

        val durationMs = extractDurationMs(inputFile)
        val targetBitrate = config.calculateTargetVideoBitrateBps(durationMs)

        return@withContext runCatching {
            transcodeVideoTrack(
                inputFile = inputFile,
                outputFile = outputFile,
                targetVideoBitrate = targetBitrate,
                durationMs = durationMs,
                onProgress = onProgress
            )
            onProgress(1f)
            CompressionResult.Compressed(
                originalBytes = originalSize,
                outputBytes = outputFile.length(),
                targetBitrateBps = targetBitrate,
                outputPath = outputFile.absolutePath
            )
        }.getOrElse { error ->
            if (outputFile.exists()) outputFile.delete()
            CompressionResult.Failed(error)
        }
    }

    private fun extractDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 60_000L
        } catch (_: Throwable) {
            60_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun transcodeVideoTrack(
        inputFile: File,
        outputFile: File,
        targetVideoBitrate: Int,
        durationMs: Long,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(inputFile.absolutePath)

        val videoTrackIndex = findTrackIndex(extractor, "video/")
            ?: error("No se encontro pista de video en ${inputFile.name}")
        val audioTrackIndex = findTrackIndex(extractor, "audio/")

        val inputVideoFormat = extractor.getTrackFormat(videoTrackIndex)
        val width = inputVideoFormat.getInteger(MediaFormat.KEY_WIDTH)
        val height = inputVideoFormat.getInteger(MediaFormat.KEY_HEIGHT)
        val frameRate = if (inputVideoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
            inputVideoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(24, 60)
        } else {
            config.frameRate
        }

        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val outputFormat = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, targetVideoBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, config.iFrameIntervalSeconds)
        }

        val inputMime = inputVideoFormat.getString(MediaFormat.KEY_MIME) ?: mime
        val decoder = MediaCodec.createDecoderByType(inputMime)
        val encoder = MediaCodec.createEncoderByType(mime)

        if (outputFile.exists()) outputFile.delete()
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var muxerStarted = false
        var outVideoTrack = -1
        var outAudioTrack = -1

        try {
            encoder.configure(outputFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            decoder.configure(inputVideoFormat, null, null, 0)
            decoder.start()

            extractor.selectTrack(videoTrackIndex)
            val bufferInfo = MediaCodec.BufferInfo()
            val timeoutUs = 10_000L
            var inputDone = false
            var outputDone = false
            val durationUs = (durationMs * 1000L).coerceAtLeast(1L)

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                val decOutIdx = decoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (decOutIdx >= 0) {
                    val decBuf = decoder.getOutputBuffer(decOutIdx)
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                    if (decBuf != null && bufferInfo.size > 0) {
                        val encInIdx = encoder.dequeueInputBuffer(timeoutUs)
                        if (encInIdx >= 0) {
                            val encInBuf = encoder.getInputBuffer(encInIdx)
                            if (encInBuf != null) {
                                encInBuf.clear()
                                encInBuf.put(decBuf)
                                encoder.queueInputBuffer(
                                    encInIdx,
                                    0,
                                    bufferInfo.size,
                                    bufferInfo.presentationTimeUs,
                                    if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                                )
                            }
                        }
                    } else if (isEos) {
                        val encInIdx = encoder.dequeueInputBuffer(timeoutUs)
                        if (encInIdx >= 0) {
                            encoder.queueInputBuffer(
                                encInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        }
                    }
                    decoder.releaseOutputBuffer(decOutIdx, false)
                }

                val encOutIdx = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            outVideoTrack = muxer.addTrack(encoder.outputFormat)
                            if (audioTrackIndex != null) {
                                outAudioTrack = muxer.addTrack(extractor.getTrackFormat(audioTrackIndex))
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutIdx >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(encOutIdx)
                        if (encodedData != null && muxerStarted && bufferInfo.size > 0) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(outVideoTrack, encodedData, bufferInfo)
                            onProgress((bufferInfo.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 0.9f))
                        }
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                        encoder.releaseOutputBuffer(encOutIdx, false)
                    }
                }
            }

            if (audioTrackIndex != null && outAudioTrack >= 0 && muxerStarted) {
                extractor.unselectTrack(videoTrackIndex)
                extractor.selectTrack(audioTrackIndex)
                extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    val size = extractor.readSampleData(audioBuf, 0)
                    if (size < 0) break
                    audioInfo.offset = 0
                    audioInfo.size = size
                    audioInfo.presentationTimeUs = extractor.sampleTime
                    audioInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(outAudioTrack, audioBuf, audioInfo)
                    extractor.advance()
                }
            }
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }
}
