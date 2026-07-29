package com.motionforge.core_engine.gpu

import android.view.Choreographer
import java.util.logging.Logger

/**
 * Frame timing statistics using Android Choreographer.
 * Monitors real-time FPS and frame time distribution.
 * M5: GPU Renderer
 */
class FrameTimingStats {

    companion object {
        private val logger = Logger.getLogger(FrameTimingStats::class.java.name)
        private const val BUFFER_SIZE = 60  // Rolling window for avg calculation
        private const val FRAME_TIME_LOG_THRESHOLD_MS = 18f  // >16.6ms = missed 60fps target
    }

    // Rolling buffer of recent frame times (ms)
    private val frameTimeBuffer = FloatArray(BUFFER_SIZE)
    private var bufferIndex = 0
    private var sampleCount = 0

    // Previous frame timestamp
    private var lastFrameTimeNs = 0L

    // Stats
    var droppedFrames = 0
        private set

    private var minFrameTimeMs = Float.MAX_VALUE
    private var maxFrameTimeMs = 0f
    private var avgFrameTimeMs = 0f

    private var isRunning = false

    private val choreographer = Choreographer.getInstance()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning) return

            val frameTimeMs = if (lastFrameTimeNs > 0) {
                (frameTimeNanos - lastFrameTimeNs) / 1_000_000f
            } else {
                0f
            }
            lastFrameTimeNs = frameTimeNanos

            if (frameTimeMs > 0) {
                recordFrameTime(frameTimeMs)
            }

            // Re-register for next frame
            choreographer.postFrameCallback(this)
        }
    }

    /**
     * Start frame timing collection.
     */
    fun start() {
        if (isRunning) return
        isRunning = true
        lastFrameTimeNs = 0L
        logger.info("FrameTimingStats: started")
        choreographer.postFrameCallback(frameCallback)
    }

    /**
     * Stop frame timing collection.
     */
    fun stop() {
        if (!isRunning) return
        isRunning = false
        choreographer.removeFrameCallback(frameCallback)
        logger.info("FrameTimingStats: stopped — avg=${String.format("%.2f", avgFrameTimeMs)}ms, " +
            "min=${String.format("%.2f", minFrameTimeMs)}ms, max=${String.format("%.2f", maxFrameTimeMs)}ms, " +
            "dropped=$droppedFrames")
    }

    /**
     * Record a frame time measurement.
     */
    private fun recordFrameTime(frameTimeMs: Float) {
        // Update rolling buffer
        frameTimeBuffer[bufferIndex] = frameTimeMs
        bufferIndex = (bufferIndex + 1) % BUFFER_SIZE
        sampleCount++

        // Update stats
        if (frameTimeMs < minFrameTimeMs) minFrameTimeMs = frameTimeMs
        if (frameTimeMs > maxFrameTimeMs) maxFrameTimeMs = frameTimeMs

        // Compute rolling average
        val count = minOf(sampleCount, BUFFER_SIZE)
        avgFrameTimeMs = frameTimeBuffer.take(count).average().toFloat()

        // Count dropped frames (> 2x target frame time)
        if (frameTimeMs > FRAME_TIME_LOG_THRESHOLD_MS * 2) {
            droppedFrames++
            if (droppedFrames % 30 == 0) {
                logger.warning("Frame timing: ${droppedFrames} dropped frames, avg=${String.format("%.2f", avgFrameTimeMs)}ms")
            }
        } else if (frameTimeMs > FRAME_TIME_LOG_THRESHOLD_MS) {
            // Log occasionally for slow frames
            if (sampleCount % 120 == 0) {
                logger.info("Frame timing: avg=${String.format("%.2f", avgFrameTimeMs)}ms (target 16.6ms for 60fps)")
            }
        }
    }

    /**
     * Get current frame stats as GpuRenderer.RenderStats.
     */
    fun getStats(): GpuRenderer.RenderStats {
        return GpuRenderer.RenderStats(
            avgFrameTimeMs = avgFrameTimeMs,
            minFrameTimeMs = if (minFrameTimeMs == Float.MAX_VALUE) 0f else minFrameTimeMs,
            maxFrameTimeMs = maxFrameTimeMs,
            droppedFrames = droppedFrames,
            backend = GpuRenderer.Backend.NONE  // Set by GpuRendererImpl
        )
    }

    /**
     * Reset all statistics.
     */
    fun reset() {
        frameTimeBuffer.fill(0f)
        bufferIndex = 0
        sampleCount = 0
        minFrameTimeMs = Float.MAX_VALUE
        maxFrameTimeMs = 0f
        avgFrameTimeMs = 0f
        droppedFrames = 0
        lastFrameTimeNs = 0L
    }

    /**
     * Check if currently maintaining 60fps target.
     */
    fun isStable60fps(): Boolean {
        return avgFrameTimeMs > 0f && avgFrameTimeMs <= FRAME_TIME_LOG_THRESHOLD_MS
    }
}
