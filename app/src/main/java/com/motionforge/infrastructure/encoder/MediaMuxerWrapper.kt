package com.motionforge.infrastructure.encoder

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import com.motionforge.domain.model.ExportSettings
import java.io.File
import java.nio.ByteBuffer
import java.util.logging.Logger

/**
 * Wraps Android MediaMuxer for multiplexed MP4 output.
 * M6: Hardware Export
 *
 * Combines the H.264/HEVC video track from MediaCodecEncoder
 * with audio tracks from AudioLayerPlayer into a single MP4 file.
 */
class MediaMuxerWrapper(
    private val outputFile: File,
    @Suppress("UNUSED_PARAMETER") private val settings: ExportSettings
) {
    private val logger = Logger.getLogger(MediaMuxerWrapper::class.java.name)

    private var muxer: MediaMuxer? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var started = false

    // Track format hints (set by client before start)
    private var videoFormat: MediaFormat? = null
    private var audioFormat: MediaFormat? = null

    // Accumulated file size
    private var totalBytesWritten = 0L

    // Reusable BufferInfo for writing
    private val videoBufferInfo = MediaCodec.BufferInfo()
    private val audioBufferInfo = MediaCodec.BufferInfo()

    val isStarted: Boolean get() = started

    /**
     * Set the video track format hint obtained from MediaCodecEncoder output format.
     * Must be called before start().
     */
    fun setVideoTrackFormat(format: MediaFormat) {
        videoFormat = format
    }

    /**
     * Set the audio track format hint for an audio stream.
     * Must be called before start().
     */
    fun setAudioTrackFormat(format: MediaFormat) {
        audioFormat = format
    }

    /**
     * Start the muxer. Track formats must already be set via set*TrackFormat().
     */
    fun start(): Result<Unit> {
        return try {
            val muxer = MediaMuxer(
                outputFile.absolutePath,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                } else {
                    @Suppress("DEPRECATION")
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                }
            )

            videoFormat?.let { fmt ->
                videoTrackIndex = muxer.addTrack(fmt)
                logger.info("Video track added: index=$videoTrackIndex, format=$fmt")
            }
            audioFormat?.let { fmt ->
                audioTrackIndex = muxer.addTrack(fmt)
                logger.info("Audio track added: index=$audioTrackIndex, format=$fmt")
            }

            muxer.start()
            this.muxer = muxer
            started = true
            logger.info("Muxer started: ${outputFile.absolutePath}")
            Result.success(Unit)
        } catch (e: Exception) {
            logger.severe("Failed to start muxer: ${e.message}")
            deletePartialFile()
            Result.failure(MuxerException("Muxer start failed: ${e.message}"))
        }
    }

    /**
     * Write an encoded video buffer to the muxer.
     * Uses the BufferInfo-based writeSampleData (API 26+).
     */
    fun writeVideoSample(data: ByteBuffer, size: Int, presentationTimeUs: Long, isKeyFrame: Boolean): Result<Unit> {
        if (!started || videoTrackIndex < 0) {
            return Result.failure(MuxerException("Muxer not started or no video track"))
        }
        val m = muxer ?: return Result.failure(MuxerException("Muxer is null"))
        return try {
            videoBufferInfo.offset = 0
            videoBufferInfo.size = size
            videoBufferInfo.presentationTimeUs = presentationTimeUs
            videoBufferInfo.flags = if (isKeyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            m.writeSampleData(videoTrackIndex, data, videoBufferInfo)
            totalBytesWritten += size
            Result.success(Unit)
        } catch (e: Exception) {
            logger.severe("Video write failed: ${e.message}")
            Result.failure(MuxerException("Video write failed: ${e.message}"))
        }
    }

    /**
     * Write an encoded audio buffer to the muxer.
     */
    fun writeAudioSample(data: ByteBuffer, size: Int, presentationTimeUs: Long): Result<Unit> {
        if (!started || audioTrackIndex < 0) {
            return Result.failure(MuxerException("Muxer not started or no audio track"))
        }
        val m = muxer ?: return Result.failure(MuxerException("Muxer is null"))
        return try {
            audioBufferInfo.offset = 0
            audioBufferInfo.size = size
            audioBufferInfo.presentationTimeUs = presentationTimeUs
            audioBufferInfo.flags = 0
            m.writeSampleData(audioTrackIndex, data, audioBufferInfo)
            totalBytesWritten += size
            Result.success(Unit)
        } catch (e: Exception) {
            logger.severe("Audio write failed: ${e.message}")
            Result.failure(MuxerException("Audio write failed: ${e.message}"))
        }
    }

    /** Current output file size in bytes. */
    fun getFileSizeBytes(): Long = totalBytesWritten

    /**
     * Stop the muxer safely.
     */
    fun stop() {
        if (!started) return
        try {
            muxer?.stop()
            logger.info("Muxer stopped. Total bytes: $totalBytesWritten")
        } catch (e: Exception) {
            logger.warning("Error stopping muxer: ${e.message}")
        }
        started = false
    }

    fun release() {
        stop()
        try {
            muxer?.release()
        } catch (e: Exception) {
            logger.warning("Error releasing muxer: ${e.message}")
        }
        muxer = null
    }

    /**
     * Delete the partial output file if the export was interrupted.
     */
    fun deletePartialFile() {
        try {
            if (outputFile.exists()) {
                val deleted = outputFile.delete()
                logger.info("Deleted partial file ${outputFile.name}: $deleted")
            }
        } catch (e: Exception) {
            logger.warning("Failed to delete partial file: ${e.message}")
        }
    }

    val outputPath: String get() = outputFile.absolutePath

    /** Muxer-specific exceptions. */
    class MuxerException(message: String) : Exception(message)
}
