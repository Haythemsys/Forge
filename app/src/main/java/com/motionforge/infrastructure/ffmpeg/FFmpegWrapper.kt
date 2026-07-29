package com.motionforge.infrastructure.ffmpeg

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.antonkarpenko.ffmpegkit.FFmpegKit
import com.antonkarpenko.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * FFmpeg wrapper using the community-maintained antonkarpenko/ffmpeg-kit fork.
 * Handles proxy generation and metadata extraction.
 * M1: Proxy Pipeline
 */
class FFmpegWrapper(private val context: Context) {

    companion object {
        private const val PROXY_WIDTH = 1280
        private const val PROXY_HEIGHT = 720
        private const val PROXY_FPS = 60
        private const val PROXY_CRF = 23
        private const val PROXY_CODEC = "libx264"
        private const val AUDIO_CODEC = "aac"
        private const val AUDIO_BITRATE = "128k"
        private const val TIMEOUT_SECONDS = 120L
    }

    /**
     * Generate a 720p proxy from a source video.
     * Uses synchronous FFmpegKit.execute() (blocking, but reliable).
     */
    suspend fun generateProxy(
        sourceUri: String,
        outputDir: File,
        progressCallback: ((Float) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val outputFileName = proxyFileName(sourceUri)
        val outputFile = File(outputDir, outputFileName)

        // Skip if proxy already exists
        if (outputFile.exists()) {
            return@withContext Result.success(outputFile)
        }

        val inputPath = resolveInputPath(sourceUri)
        val command = buildProxyCommand(inputPath, outputFile.absolutePath)

        val session = FFmpegKit.execute(command)
        val returnCode = session.returnCode

        if (!ReturnCode.isSuccess(returnCode)) {
            val failTrace = session.failStackTrace ?: "exit code ${returnCode?.value}"
            return@withContext Result.failure(Exception("FFmpeg failed: $failTrace"))
        }

        if (!outputFile.exists()) {
            return@withContext Result.failure(Exception("Proxy file not created"))
        }

        Result.success(outputFile)
    }

    /**
     * Get media metadata using Android's MediaMetadataRetriever
     * (no FFmpeg dependency needed for basic metadata).
     */
    suspend fun getMediaInfo(uri: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(uri)

            val width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: 0

            val height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: 0

            val durationStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )
            val durationMs = durationStr?.toLongOrNull() ?: 0L

            val frameRateStr = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE
            )
            val fps = frameRateStr?.toFloatOrNull() ?: 30f

            val mimeType = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_MIMETYPE
            ) ?: "video/mp4"
            val codec = mimeType.substringAfter("/").uppercase()

            val hasAudio = true // Assume audio unless proven otherwise

            retriever.release()

            Result.success(
                MediaInfo(
                    width = width,
                    height = height,
                    durationMs = durationMs,
                    fps = fps,
                    codec = codec,
                    hasAudio = hasAudio
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Cancel all running FFmpeg sessions.
     */
    fun cancelAll() {
        FFmpegKit.cancel()
    }

    private fun proxyFileName(sourceUri: String): String {
        val hash = sourceUri.hashCode().toString(16)
        return "proxy_${hash}.mp4"
    }

    private fun resolveInputPath(uri: String): String {
        return when {
            uri.startsWith("content://") -> uri
            uri.startsWith("file://") -> uri.removePrefix("file://")
            uri.startsWith("/") -> uri
            else -> uri
        }
    }

    private fun buildProxyCommand(inputPath: String, outputPath: String): String {
        return buildString {
            append("-y ")
            append("-hide_banner ")
            append("-loglevel error ")
            append("-i \"$inputPath\" ")
            append("-vf \"scale=")
            append("$PROXY_WIDTH:$PROXY_HEIGHT")
            append(":force_original_aspect_ratio=decrease,")
            append("pad=$PROXY_WIDTH:$PROXY_HEIGHT:(ow-iw)/2:(oh-ih)/2,")
            append("setsar=1\" ")
            append("-c:v $PROXY_CODEC ")
            append("-preset ultrafast ")
            append("-crf $PROXY_CRF ")
            append("-r $PROXY_FPS ")
            append("-c:a $AUDIO_CODEC ")
            append("-b:a $AUDIO_BITRATE ")
            append("-movflags +faststart ")
            append("\"$outputPath\"")
        }
    }

    data class MediaInfo(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val fps: Float,
        val codec: String,
        val hasAudio: Boolean
    )
}
