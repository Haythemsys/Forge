package com.motionforge.core_engine.gpu

import android.view.Surface
import com.motionforge.domain.model.Layer

/**
 * GPU Renderer interface — Vulkan 1.3 primary, GLES 3.2 fallback.
 * M5: GPU Renderer
 */
interface GpuRenderer {

    enum class Backend {
        VULKAN,
        GLES,
        NONE
    }

    enum class QualityLevel(val width: Int, val height: Int, val fps: Int) {
        HIGH(1920, 1080, 60),
        MEDIUM(1280, 720, 60),
        LOW(854, 480, 30),
        MINIMAL(640, 480, 15)
    }

    data class RenderStats(
        val avgFrameTimeMs: Float = 0f,
        val minFrameTimeMs: Float = 0f,
        val maxFrameTimeMs: Float = 0f,
        val droppedFrames: Int = 0,
        val backend: Backend = Backend.NONE
    )

    /**
     * Initialize the GPU renderer on the given Surface.
     * Returns true if successful, false otherwise.
     */
    fun init(surface: Surface): Boolean

    /**
     * Render a frame with the given layers at the specified timestamp (ms).
     */
    fun renderFrame(layers: List<Layer>, timestampMs: Long)

    /**
     * Render a frame to a specific Surface (for export pipeline / MediaCodec input).
     * Uses the same layer composition pipeline as the preview renderer.
     */
    fun renderFrameToSurface(layers: List<Layer>, timestampMs: Long, targetSurface: Surface)

    /**
     * Update the rendering quality level.
     */
    fun setQualityLevel(level: QualityLevel)

    /**
     * Get current rendering statistics.
     */
    fun getRenderStats(): RenderStats

    /**
     * Get the active backend (VULKAN, GLES, or NONE).
     */
    fun getBackend(): Backend

    /**
     * Release all GPU resources.
     */
    fun cleanup()
}
