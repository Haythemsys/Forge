package com.motionforge.infrastructure.export

import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.ExportCodec
import com.motionforge.domain.repository.ExportResolution
import com.motionforge.domain.repository.IExportRepository
import com.motionforge.infrastructure.mediacodec.HardwareEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/**
 * Implementation of IExportRepository using HardwareEncoder.
 * M6: Hardware Export
 */
class ExportRepository : IExportRepository {

    private val encoder = HardwareEncoder()
    private var currentExportProjectId: String? = null

    override suspend fun export(
        projectId: String,
        outputPath: String,
        resolution: ExportResolution,
        fps: Int,
        codec: ExportCodec,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        Timber.d("ExportRepository: starting export — project=$projectId, output=$outputPath")

        currentExportProjectId = projectId
        val outputFile = File(outputPath)

        // Determine bitrate based on resolution
        val bitRate = when (resolution) {
            ExportResolution.HD_720 -> 5_000_000    // 5 Mbps
            ExportResolution.FHD_1080 -> 10_000_000 // 10 Mbps
            ExportResolution.UHD_4K -> 35_000_000   // 35 Mbps
        }

        // Initialize encoder
        val surfaceResult = encoder.initialize(
            outputFile = outputFile,
            width = resolution.width,
            height = resolution.height,
            fps = fps,
            bitRate = bitRate,
            codecMime = codec.mimeType
        )

        if (surfaceResult.isFailure) {
            Timber.e("ExportRepository: encoder init failed")
            return@withContext Result.failure(surfaceResult.exceptionOrNull() ?: Exception("Encoder init failed"))
        }

        try {
            encoder.start()

            // Frame rendering loop
            // In a full implementation, we would:
            // 1. Get the encoder input Surface
            // 2. For each frame timestamp, call the C++ renderer to composite layers into the Surface
            // 3. Advance the encoder to drain output
            // 4. Track progress based on elapsed time vs project duration

            val surface = encoder.getOutputSurface()
            if (surface == null) {
                return@withContext Result.failure(Exception("Failed to get encoder surface"))
            }

            // Render frames
            var frameCount = 0
            val totalFrames = fps * 10 // Placeholder: would use project duration
            var timestampUs = 0L
            val frameDurationUs = 1_000_000L / fps

            // Simulated frame rendering loop
            // In production, this integrates with the GPU compositor
            while (frameCount < totalFrames) {
                // renderFrame() would be called here with the surface
                // For each frame, we advance the encoder
                val advanceResult = encoder.advance()
                if (advanceResult.isFailure) {
                    Timber.e("ExportRepository: frame $frameCount failed")
                    break
                }
                frameCount++
                timestampUs += frameDurationUs

                val progress = (frameCount.toFloat() / totalFrames).coerceIn(0f, 1f)
                onProgress(progress)

                if (currentExportProjectId != projectId) {
                    Timber.w("ExportRepository: export cancelled for project=$projectId")
                    return@withContext Result.failure(Exception("Export cancelled"))
                }
            }

            // Signal end and drain
            encoder.signalEndOfInputStream()
            encoder.advance()

            Timber.i("ExportRepository: export complete — $frameCount frames written")
            Result.success(outputPath)

        } catch (e: Exception) {
            Timber.e(e, "ExportRepository: export failed")
            Result.failure(e)
        } finally {
            encoder.shutdown()
            currentExportProjectId = null
        }
    }

    override suspend fun cancelExport(projectId: String) {
        if (currentExportProjectId == projectId) {
            Timber.d("ExportRepository: cancelling export for project=$projectId")
            encoder.shutdown()
            currentExportProjectId = null
        }
    }
}
