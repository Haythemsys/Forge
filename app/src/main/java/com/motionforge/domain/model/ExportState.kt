package com.motionforge.domain.model

/**
 * Real-time export progress and status.
 * M6: Hardware Export
 */
sealed class ExportState {

    /** Export has not started yet */
    data object Idle : ExportState()

    /** Export is running */
    data class InProgress(
        val progress: Float,        // 0.0 to 1.0
        val currentFrame: Int,
        val totalFrames: Int,
        val elapsedMs: Long,
        val etaMs: Long,
        val currentFps: Float,      // encoding speed (should be >= 30fps)
        val currentFileSizeBytes: Long,
        val estimatedTotalBytes: Long
    ) : ExportState() {

        val progressPercent: Int get() = (progress * 100).toInt().coerceIn(0, 100)
        val elapsedSeconds: Long get() = elapsedMs / 1000
        val etaSeconds: Long get() = etaMs / 1000
        val fileSizeMb: Float get() = currentFileSizeBytes / (1024f * 1024f)
        val estimatedTotalMb: Float get() = estimatedTotalBytes / (1024f * 1024f)
    }

    /** Export completed successfully */
    data class Success(
        val filePath: String,
        val fileSizeBytes: Long,
        val durationMs: Long,
        val totalFrames: Int,
        val averageFps: Float
    ) : ExportState()

    /** Export failed with an error */
    data class Error(
        val message: String,
        val code: ErrorCode,
        val partialFilePath: String? = null
    ) : ExportState()

    /** Export was cancelled by the user */
    data class Cancelled(
        val filePath: String? = null
    ) : ExportState()

    enum class ErrorCode {
        CODEC_INIT_FAILED,
        MUXER_START_FAILED,
        SURFACE_CREATION_FAILED,
        NO_INPUT_SURFACE,
        ENCODE_ERROR,
        AUDIO_ERROR,
        FILE_WRITE_ERROR,
        VALIDATION_FAILED,
        CANCELLED,
        OUT_OF_MEMORY,
        UNKNOWN
    }
}
