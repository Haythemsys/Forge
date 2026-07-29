package com.motionforge.domain.usecase

import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.ExportCodec
import com.motionforge.domain.repository.ExportResolution
import com.motionforge.domain.repository.IExportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Use case: Export the composed video.
 * M6: Hardware Export
 */
class ExportVideoUseCase(
    private val exportRepository: IExportRepository
) {
    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress

    companion object {
        private val logger = Logger.getLogger(ExportVideoUseCase::class.java.name)
    }

    /**
     * Export the project as MP4.
     *
     * @param project Project to export
     * @param outputPath Target file path (should end in .mp4)
     * @param resolution Output resolution
     * @param fps Output frame rate
     * @param codec Video codec
     * @return Result with output file path, or error
     */
    suspend operator fun invoke(
        project: Project,
        outputPath: String,
        resolution: ExportResolution = ExportResolution.FHD_1080,
        fps: Int = 30,
        codec: ExportCodec = ExportCodec.H264
    ): Result<String> = withContext(Dispatchers.IO) {
        if (_isExporting.value) {
            logger.log(Level.WARNING, "ExportVideoUseCase: export already in progress")
            return@withContext Result.failure(Exception("Export already in progress"))
        }

        logger.log(Level.INFO, "ExportVideoUseCase: starting export — project=${project.id}, output=$outputPath, ${resolution.width}x${resolution.height}@${fps}fps")

        _isExporting.value = true
        _progress.value = 0f

        var result: Result<String> = Result.failure(Exception("not started"))
        try {
            result = exportRepository.export(
                projectId = project.id,
                outputPath = outputPath,
                resolution = resolution,
                fps = fps,
                codec = codec,
                onProgress = { p ->
                    _progress.value = p
                    logger.log(Level.INFO, "ExportVideoUseCase: progress=${(p * 100).toInt()}%")
                }
            )

            result.also {
                if (it.isSuccess) {
                    logger.log(Level.INFO, "ExportVideoUseCase: export complete — ${it.getOrNull()}")
                } else {
                    logger.log(Level.SEVERE, "ExportVideoUseCase: export failed")
                }
            }
        } finally {
            _isExporting.value = false
            _progress.value = 0f
        }

        result
    }

    suspend fun cancel(projectId: String) {
        logger.log(Level.INFO, "ExportVideoUseCase: cancelling export for project=$projectId")
        exportRepository.cancelExport(projectId)
        _isExporting.value = false
        _progress.value = 0f
    }
}
