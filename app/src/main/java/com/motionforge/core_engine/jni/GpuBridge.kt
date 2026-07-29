package com.motionforge.core_engine.jni

import android.view.Surface
import com.motionforge.core_engine.gpu.GpuRenderer
import com.motionforge.domain.model.Layer
import java.util.logging.Logger

/**
 * JNI bridge between Kotlin and C++ GPU renderer.
 * M5: GPU Renderer
 */
class GpuBridge private constructor() {

    private var nativeRenderer: Long = 0L
    private var isInitialized: Boolean = false

    companion object {
        private val logger = Logger.getLogger(GpuBridge::class.java.name)

        init {
            try {
                System.loadLibrary("motionforge_gpu")
                logger.info("Native GPU library loaded successfully")
            } catch (e: UnsatisfiedLinkError) {
                logger.warning("Native GPU library not found: ${e.message}. GPU rendering will be disabled.")
            }
        }

        @Volatile
        private var instance: GpuBridge? = null

        fun getInstance(): GpuBridge {
            return instance ?: synchronized(this) {
                instance ?: GpuBridge().also { instance = it }
            }
        }
    }

    /**
     * Initialize native renderer with the given surface.
     * @return true if initialization succeeded
     */
    fun initRenderer(surface: Surface): Boolean {
        return try {
            val result = nativeInit(nativeRenderer, surface)
            isInitialized = result
            if (result) {
                logger.info("GPU renderer initialized successfully")
            } else {
                logger.warning("GPU renderer initialization returned false")
            }
            result
        } catch (e: Exception) {
            logger.severe("GPU renderer init failed: ${e.message}")
            false
        }
    }

    /**
     * Render a frame with layers at the given timestamp.
     */
    fun renderFrame(layers: List<Layer>, timestampMs: Long) {
        if (!isInitialized) {
            logger.warning("renderFrame called but renderer not initialized")
            return
        }
        try {
            nativeRenderFrame(nativeRenderer, timestampMs)
        } catch (e: Exception) {
            logger.severe("renderFrame failed: ${e.message}")
        }
    }

    /**
     * Render a frame to a specific target Surface (used by export pipeline).
     */
    fun renderFrameToSurface(layers: List<Layer>, timestampMs: Long, targetSurface: Surface) {
        if (!isInitialized) {
            logger.warning("renderFrameToSurface called but renderer not initialized")
            return
        }
        try {
            nativeRenderFrameToSurface(nativeRenderer, timestampMs, targetSurface)
        } catch (e: Exception) {
            logger.severe("renderFrameToSurface failed: ${e.message}")
        }
    }

    /**
     * Update quality level: 0=HIGH, 1=MEDIUM, 2=LOW, 3=MINIMAL
     */
    fun setQualityLevel(levelIndex: Int) {
        try {
            nativeSetQualityLevel(nativeRenderer, levelIndex)
        } catch (e: Exception) {
            logger.severe("setQualityLevel failed: ${e.message}")
        }
    }

    /**
     * Get average frame time in milliseconds.
     */
    fun getAverageFrameTimeMs(): Float {
        return try {
            nativeGetAvgFrameTimeMs(nativeRenderer)
        } catch (e: Exception) {
            0f
        }
    }

    /**
     * Cleanup native resources.
     */
    fun cleanup() {
        try {
            if (isInitialized) {
                nativeCleanup(nativeRenderer)
                isInitialized = false
                logger.info("GPU renderer cleaned up")
            }
        } catch (e: Exception) {
            logger.severe("GPU renderer cleanup failed: ${e.message}")
        }
    }

    fun isInitialized(): Boolean = isInitialized

    // ─── Native methods (JNI) ────────────────────────────────────────────────

    private external fun nativeInit(rendererPtr: Long, surface: Surface): Boolean
    private external fun nativeRenderFrame(rendererPtr: Long, timestampMs: Long)
    private external fun nativeRenderFrameToSurface(rendererPtr: Long, timestampMs: Long, targetSurface: Surface)
    private external fun nativeSetQualityLevel(rendererPtr: Long, levelIndex: Int)
    private external fun nativeGetAvgFrameTimeMs(rendererPtr: Long): Float
    private external fun nativeCleanup(rendererPtr: Long)
}
