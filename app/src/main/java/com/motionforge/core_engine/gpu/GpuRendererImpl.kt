package com.motionforge.core_engine.gpu

import android.app.Activity
import android.view.Surface
import com.motionforge.core_engine.jni.GpuBridge
import com.motionforge.domain.model.Layer
import java.util.logging.Logger

/**
 * Main GPU renderer implementation — Vulkan primary, GLES fallback.
 * Coordinates: init, frame rendering, quality management, thermal throttling.
 * M5: GPU Renderer
 */
class GpuRendererImpl(activity: Activity) : GpuRenderer {

    private val logger = Logger.getLogger(GpuRendererImpl::class.java.name)
    private val activityRef: Activity = activity

    private var backend: GpuRenderer.Backend = GpuRenderer.Backend.NONE
    private var currentQualityLevel: GpuRenderer.QualityLevel = GpuRenderer.QualityLevel.HIGH

    private var vulkan: VulkanInitializer? = null
    private var gles: GlesInitializer? = null
    private val frameStats = FrameTimingStats()
    private val thermalDetector = ThermalThrottleDetector(activity)

    private var isInitialized = false

    init {
        thermalDetector.onQualityChanged = { newLevel ->
            if (newLevel != currentQualityLevel) {
                currentQualityLevel = newLevel
                applyQualityLevel(newLevel)
            }
        }
        logger.info("GpuRendererImpl created")
    }

    override fun init(surface: Surface): Boolean {
        if (isInitialized) {
            logger.warning("init() called but renderer already initialized")
            return true
        }

        logger.info("Initializing GPU renderer...")

        // 1. Try Vulkan first
        if (VulkanInitializer.isSupported()) {
            logger.info("Vulkan supported — attempting Vulkan initialization")
            vulkan = VulkanInitializer(activityRef)
            val surfaceBounds = vulkan?.probeSupport() == true
            if (surfaceBounds && vulkan!!.initialize(surface)) {
                backend = GpuRenderer.Backend.VULKAN
                isInitialized = true
                logger.info("GPU renderer initialized with Vulkan backend")
                frameStats.start()
                return true
            } else {
                logger.warning("Vulkan initialization failed — falling back to GLES")
                vulkan = null
            }
        } else {
            logger.info("Vulkan not supported on this device")
        }

        // 2. Fall back to GLES
        if (GlesInitializer.isSupported()) {
            logger.info("Attempting GLES initialization as fallback")
            gles = GlesInitializer(activityRef)
            if (gles!!.initialize(surface)) {
                backend = GpuRenderer.Backend.GLES
                isInitialized = true
                logger.info("GPU renderer initialized with GLES backend")
                frameStats.start()
                return true
            } else {
                logger.severe("GLES initialization also failed — GPU rendering disabled")
                gles = null
            }
        } else {
            logger.severe("GLES not supported — GPU rendering unavailable")
        }

        isInitialized = false
        return false
    }

    override fun renderFrame(layers: List<Layer>, timestampMs: Long) {
        if (!isInitialized) return

        // 1. Check thermal throttling
        val qualityLevel = thermalDetector.checkAndUpdate()
        if (qualityLevel != currentQualityLevel) {
            currentQualityLevel = qualityLevel
            applyQualityLevel(qualityLevel)
        }

        // 2. Delegate to active backend
        try {
            when (backend) {
                GpuRenderer.Backend.VULKAN -> {
                    GpuBridge.getInstance().renderFrame(layers, timestampMs)
                }
                GpuRenderer.Backend.GLES -> {
                    GpuBridge.getInstance().renderFrame(layers, timestampMs)
                    gles?.swapBuffers()
                }
                GpuRenderer.Backend.NONE -> { /* no-op */ }
                else -> { /* no-op */ }
            }
        } catch (e: Throwable) {
            logger.severe("renderFrame threw: ${e.message}")
        }
    }

    override fun renderFrameToSurface(layers: List<Layer>, timestampMs: Long, targetSurface: Surface) {
        if (!isInitialized) return
        // Thermal and quality management applies to export rendering too
        val qualityLevel = thermalDetector.checkAndUpdate()
        if (qualityLevel != currentQualityLevel) {
            currentQualityLevel = qualityLevel
            applyQualityLevel(qualityLevel)
        }
        try {
            GpuBridge.getInstance().renderFrameToSurface(layers, timestampMs, targetSurface)
        } catch (e: Throwable) {
            logger.severe("renderFrameToSurface threw: ${e.message}")
        }
    }

    override fun setQualityLevel(level: GpuRenderer.QualityLevel) {
        if (level == currentQualityLevel) return
        currentQualityLevel = level
        applyQualityLevel(level)
        logger.info("Quality level set to $level")
    }

    override fun getRenderStats(): GpuRenderer.RenderStats {
        val base = frameStats.getStats()
        return base.copy(backend = backend)
    }

    override fun getBackend(): GpuRenderer.Backend = backend

    override fun cleanup() {
        if (!isInitialized) return
        isInitialized = false
        frameStats.stop()

        try {
            GpuBridge.getInstance().cleanup()
        } catch (e: Throwable) {
            logger.severe("GpuBridge cleanup failed: ${e.message}")
        }

        try {
            vulkan?.cleanup()
        } catch (e: Throwable) {
            logger.severe("Vulkan cleanup failed: ${e.message}")
        }

        try {
            gles?.cleanup()
        } catch (e: Throwable) {
            logger.severe("GLES cleanup failed: ${e.message}")
        }

        vulkan = null
        gles = null
        backend = GpuRenderer.Backend.NONE
        logger.info("GpuRendererImpl cleaned up")
    }

    private fun applyQualityLevel(level: GpuRenderer.QualityLevel) {
        try {
            GpuBridge.getInstance().setQualityLevel(level.ordinal)
        } catch (e: Throwable) {
            logger.warning("setQualityLevel failed: ${e.message}")
        }
    }

    companion object {
        private var instance: GpuRendererImpl? = null

        fun getInstance(activity: Activity): GpuRendererImpl {
            return instance ?: synchronized(this) {
                instance ?: GpuRendererImpl(activity).also { instance = it }
            }
        }

        fun resetInstance() {
            instance?.cleanup()
            instance = null
        }
    }
}

