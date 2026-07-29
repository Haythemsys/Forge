package com.motionforge.core_engine.gpu

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import com.motionforge.domain.model.Project
import java.util.logging.Logger

/**
 * Monitors device temperature and reduces rendering quality when hot.
 * M5: GPU Renderer
 */
class ThermalThrottleDetector(private val context: Context) {

    companion object {
        private val logger = Logger.getLogger(ThermalThrottleDetector::class.java.name)

        const val THROTTLE_TEMP_C = 42.0f  // Start throttling
        const val RESTORE_TEMP_C = 38.0f   // Restore quality
        const val CHECK_INTERVAL_MS = 2000L  // Check every 2s

        // Thermal status codes (PowerManager)
        const val STATUS_NONE = 0
        const val STATUS_LIGHT = 1
        const val STATUS_MODERATE = 2
        const val STATUS_SEVERE = 3
        const val STATUS_CRITICAL = 4
        const val STATUS_EMERGENCY = 5
        const val STATUS_SHUTDOWN = 6
    }

    private var powerManager: PowerManager? = null
    private var lastUpdateTime: Long = 0L
    private var currentLevel: GpuRenderer.QualityLevel = GpuRenderer.QualityLevel.HIGH
    private var isThrottled: Boolean = false
    private var lastNotifiedLevel: GpuRenderer.QualityLevel? = null

    // Callbacks
    var onQualityChanged: ((GpuRenderer.QualityLevel) -> Unit)? = null
    var onThermalStatusChanged: ((Int, Float) -> Unit)? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            logger.info("ThermalManager initialized (API ${Build.VERSION.SDK_INT})")
        } else {
            logger.warning("ThermalManager: API < 29, thermal monitoring unavailable")
        }
    }

    /**
     * Check current temperature and update quality if needed.
     * Call this every frame or on a timer.
     * @return the quality level that should be used
     */
    fun checkAndUpdate(): GpuRenderer.QualityLevel {
        val now = System.currentTimeMillis()
        if (now - lastUpdateTime < CHECK_INTERVAL_MS) {
            return currentLevel
        }
        lastUpdateTime = now

        val (status, temp) = getCurrentThermalStatus()
        onThermalStatusChanged?.invoke(status, temp)

        val newLevel = computeQualityLevel(status, temp)
        if (newLevel != currentLevel) {
            val previousLevel = currentLevel
            currentLevel = newLevel
            isThrottled = newLevel.ordinal > GpuRenderer.QualityLevel.HIGH.ordinal

            logger.info(
                "Thermal: status=$status, temp=${String.format("%.1f", temp)}°C, " +
                "quality: $previousLevel -> $newLevel" +
                if (isThrottled) " [THROTTLED]" else ""
            )

            // Notify user once per throttle level change
            if (isThrottled && lastNotifiedLevel != newLevel) {
                lastNotifiedLevel = newLevel
                notifyUser(newLevel)
            } else if (!isThrottled && lastNotifiedLevel != null) {
                lastNotifiedLevel = null
            }

            onQualityChanged?.invoke(newLevel)
        }

        return currentLevel
    }

    /**
     * Force a specific quality level (e.g., from user settings).
     */
    fun forceQualityLevel(level: GpuRenderer.QualityLevel) {
        if (level != currentLevel) {
            currentLevel = level
            isThrottled = level.ordinal > GpuRenderer.QualityLevel.HIGH.ordinal
            lastNotifiedLevel = if (isThrottled) level else null
            onQualityChanged?.invoke(level)
            logger.info("Thermal: quality forced to $level")
        }
    }

    /**
     * Reset to HIGH quality (e.g., when user dismisses throttle).
     */
    fun reset() {
        forceQualityLevel(GpuRenderer.QualityLevel.HIGH)
        logger.info("Thermal: quality reset to HIGH")
    }

    /**
     * Get current thermal status and temperature.
     * @return Pair(thermalStatus, temperatureCelsius)
     */
    private fun getCurrentThermalStatus(): Pair<Int, Float> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            try {
                val status = powerManager!!.currentThermalStatus
                // Temperature is not directly available without PowerManager APIs
                // Estimate based on thermal status
                val tempC = when (status) {
                    STATUS_NONE -> 30f
                    STATUS_LIGHT -> 38f
                    STATUS_MODERATE -> 42f
                    STATUS_SEVERE -> 48f
                    STATUS_CRITICAL -> 55f
                    STATUS_EMERGENCY -> 65f
                    STATUS_SHUTDOWN -> 80f
                    else -> 30f
                }
                return status to tempC
            } catch (e: Throwable) {
                logger.warning("Failed to read thermal status: ${e.message}")
            }
        }
        return STATUS_NONE to 30f
    }

    private fun computeQualityLevel(status: Int, tempC: Float): GpuRenderer.QualityLevel {
        // Throttle based on temperature or system thermal status
        return when {
            status >= STATUS_SEVERE || tempC >= 55f -> GpuRenderer.QualityLevel.MINIMAL
            status >= STATUS_MODERATE || tempC >= THROTTLE_TEMP_C -> GpuRenderer.QualityLevel.LOW
            status >= STATUS_LIGHT || tempC >= 40f -> GpuRenderer.QualityLevel.MEDIUM
            else -> GpuRenderer.QualityLevel.HIGH
        }
    }

    private fun notifyUser(level: GpuRenderer.QualityLevel) {
        val message = when (level) {
            GpuRenderer.QualityLevel.LOW -> "Device warm — reducing preview quality"
            GpuRenderer.QualityLevel.MINIMAL -> "Device hot — minimal preview quality"
            else -> return
        }
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            // ignore
        }
    }

    fun getCurrentLevel(): GpuRenderer.QualityLevel = currentLevel
    fun isCurrentlyThrottled(): Boolean = isThrottled
}
