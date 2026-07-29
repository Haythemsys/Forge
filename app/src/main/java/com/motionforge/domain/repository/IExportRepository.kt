package com.motionforge.domain.repository

/**
 * Repository interface for hardware-accelerated video export.
 */
interface IExportRepository {
    suspend fun export(
        projectId: String,
        outputPath: String,
        resolution: ExportResolution,
        fps: Int,
        codec: ExportCodec,
        onProgress: (Float) -> Unit
    ): Result<String>

    suspend fun cancelExport(projectId: String)
}

enum class ExportResolution(val width: Int, val height: Int) {
    HD_720(1280, 720),
    FHD_1080(1920, 1080),
    UHD_4K(3840, 2160)
}

enum class ExportCodec(val mimeType: String, val displayName: String) {
    H264("video/avc", "H.264"),
    HEVC("video/hevc", "H.265/HEVC")
}
