package io.onlyhavenviewer.app.data.download

data class VideoCompressionConfig(
    val thresholdBytes: Long = DEFAULT_THRESHOLD_BYTES,
    val targetMaxBytes: Long = DEFAULT_TARGET_MAX_BYTES,
    val audioBitrateBps: Int = 128_000,
    val frameRate: Int = 30,
    val iFrameIntervalSeconds: Int = 2,
    val maxWidth: Int = 1920,
    val maxHeight: Int = 1080
) {
    companion object {
        const val MB: Long = 1024L * 1024L
        const val DEFAULT_THRESHOLD_BYTES: Long = 500L * MB
        const val DEFAULT_TARGET_MAX_BYTES: Long = 390L * MB // Margen seguro bajo 400 MB
    }

    fun shouldCompress(fileSizeBytes: Long, isVideo: Boolean): Boolean {
        return isVideo && fileSizeBytes > thresholdBytes
    }

    fun calculateTargetVideoBitrateBps(durationMs: Long): Int {
        val safeDurationSec = (durationMs / 1000.0).coerceAtLeast(1.0)
        // Reservamos un 5% para el contenedor MP4 y los encabezados
        val usableBits = targetMaxBytes * 8.0 * 0.95
        val totalBitrate = (usableBits / safeDurationSec).toLong()
        val videoBitrate = (totalBitrate - audioBitrateBps).coerceIn(800_000L, 12_000_000L)
        return videoBitrate.toInt()
    }
}

sealed interface CompressionResult {
    data class Skipped(val reason: String, val fileSizeBytes: Long) : CompressionResult
    data class Compressed(
        val originalBytes: Long,
        val outputBytes: Long,
        val targetBitrateBps: Int,
        val outputPath: String
    ) : CompressionResult
    data class Failed(val error: Throwable) : CompressionResult
}
