package com.motionforge.infrastructure.export

import android.content.Context
import android.media.MediaMetadataRetriever
import com.motionforge.domain.model.ExportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.logging.Logger

/**
 * Validates the exported MP4 file integrity.
 * M6: Hardware Export
 */
class ExportValidator(private val context: Context) {

    private val logger = Logger.getLogger(ExportValidator::class.java.name)

    sealed class ValidationResult {
        data class Valid(
            val filePath: String,
            val sizeBytes: Long,
            val durationMs: Long
        ) : ValidationResult()

        data class Invalid(val reason: String) : ValidationResult()
    }

    /**
     * Validate the exported file:
     * 1. File exists
     * 2. File size > 0
     * 3. Can retrieve duration (mediacodec format valid)
     */
    suspend fun validate(filePath: String): ValidationResult = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)

            if (!file.exists()) {
                logger.severe("Export validation failed: file does not exist")
                return@withContext ValidationResult.Invalid("File does not exist")
            }

            if (file.length() == 0L) {
                logger.severe("Export validation failed: file is empty")
                return@withContext ValidationResult.Invalid("File is empty (0 bytes)")
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(filePath)
                val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (durationStr == null) {
                    logger.severe("Export validation failed: could not read duration")
                    return@withContext ValidationResult.Invalid("Could not read video duration")
                }
                val durationMs = durationStr.toLongOrNull() ?: 0L
                if (durationMs == 0L) {
                    logger.severe("Export validation failed: duration is 0")
                    return@withContext ValidationResult.Invalid("Video duration is 0ms — file may be corrupted")
                }
                logger.info("Export validation passed: ${file.length()} bytes, ${durationMs}ms")
                ValidationResult.Valid(filePath, file.length(), durationMs)
            } catch (e: Exception) {
                logger.severe("Export validation failed: ${e.message}")
                ValidationResult.Invalid("Could not read video metadata: ${e.message}")
            } finally {
                try { retriever.release() } catch (e: Exception) { /* ignore */ }
            }
        } catch (e: Exception) {
            logger.severe("Export validation exception: ${e.message}")
            ValidationResult.Invalid("Validation error: ${e.message}")
        }
    }
}
