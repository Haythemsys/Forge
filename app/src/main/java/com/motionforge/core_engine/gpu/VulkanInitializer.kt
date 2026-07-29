package com.motionforge.core_engine.gpu

import android.app.Activity
import android.os.Build
import android.view.Surface
import java.util.logging.Logger

/**
 * Vulkan 1.3 initialization and management.
 * M5: GPU Renderer
 */
class VulkanInitializer(private val activity: Activity) {

    companion object {
        private val logger = Logger.getLogger(VulkanInitializer::class.java.name)
        private const val VULKAN_API_VERSION = 0x00010300 // Vulkan 1.3

        fun isSupported(): Boolean {
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        }

        fun getVulkanExtensions(): List<String> {
            if (!isSupported()) return emptyList()
            return try {
                nativeGetInstanceExtensions().split(",").filter { it.isNotBlank() }
            } catch (e: Throwable) {
                logger.warning("Failed to get Vulkan extensions: ${e.message}")
                emptyList()
            }
        }

        @JvmStatic
        private external fun nativeGetInstanceExtensions(): String
        @JvmStatic
        private external fun nativeEnumeratePhysicalDevices(activity: Activity): Int
        @JvmStatic
        private external fun nativeCreateInstance(appName: String, apiVersion: Int, extensions: String): Long
        @JvmStatic
        private external fun nativeDestroyInstance(instance: Long)
        @JvmStatic
        private external fun nativeGetPhysicalDevice(instance: Long, index: Int): Long
        @JvmStatic
        private external fun nativeGetDeviceName(physicalDevice: Long): String
        @JvmStatic
        private external fun nativeGetQueueFamilyIndices(physicalDevice: Long, surface: Surface): Int
        @JvmStatic
        private external fun nativeCreateLogicalDevice(physicalDevice: Long, gQueue: Int, pQueue: Int): Long
        @JvmStatic
        private external fun nativeDestroyDevice(device: Long)
        @JvmStatic
        private external fun nativeDeviceWaitIdle(device: Long)
        @JvmStatic
        private external fun nativeCreateCommandPool(device: Long, queueFamily: Int): Long
        @JvmStatic
        private external fun nativeDestroyCommandPool(device: Long, pool: Long)
        @JvmStatic
        private external fun nativeGetSurfaceCapabilities(physicalDevice: Long, surface: Surface): Int
        @JvmStatic
        private external fun nativeGetSurfaceFormats(physicalDevice: Long, surface: Surface): IntArray
        @JvmStatic
        private external fun nativeGetDisplayMode(physicalDevice: Long, surface: Surface): Long
        @JvmStatic
        private external fun nativeCreateSwapchain(device: Long, surface: Surface, format: Int, w: Int, h: Int): Long
        @JvmStatic
        private external fun nativeDestroySwapchain(device: Long, swapchain: Long)
        @JvmStatic
        private external fun nativeCreateRenderPass(device: Long, format: Int): Long
        @JvmStatic
        private external fun nativeDestroyRenderPass(device: Long, renderPass: Long)
    }

    // Device state
    private var physicalDevice: Long = 0L
    private var logicalDevice: Long = 0L
    private var commandPool: Long = 0L
    private var swapchain: Long = 0L
    private var renderPass: Long = 0L
    private var surfaceFormat: Int = 0

    // Queue indices
    private var graphicsQueueIndex: Int = -1
    private var presentQueueIndex: Int = -1

    val isInitialized: Boolean
        get() = logicalDevice != 0L && swapchain != 0L

    fun probeSupport(): Boolean {
        if (!isSupported()) {
            logger.info("Vulkan not supported: API < 29")
            return false
        }
        return try {
            val count = nativeEnumeratePhysicalDevices(activity)
            if (count > 0) {
                logger.info("Vulkan supported: $count device(s) available")
                true
            } else {
                logger.info("Vulkan: no physical devices found")
                false
            }
        } catch (e: Throwable) {
            logger.info("Vulkan probe failed: ${e.message}")
            false
        }
    }

    fun initialize(surface: Surface): Boolean {
        if (!probeSupport()) return false

        try {
            val instanceExtensions = getVulkanExtensions()
            val instance = nativeCreateInstance("MotionForge", VULKAN_API_VERSION, instanceExtensions.joinToString(","))
            if (instance == 0L) {
                logger.severe("Vulkan instance creation failed")
                return false
            }
            logger.info("Vulkan instance created")

            physicalDevice = nativeGetPhysicalDevice(instance, 0)
            if (physicalDevice == 0L) {
                logger.severe("Vulkan: no physical device")
                nativeDestroyInstance(instance)
                return false
            }
            logger.info("Vulkan using device: ${nativeGetDeviceName(physicalDevice)}")

            val queueResult = nativeGetQueueFamilyIndices(physicalDevice, surface)
            graphicsQueueIndex = queueResult and 0xFFFF
            presentQueueIndex = (queueResult shr 16) and 0xFFFF
            if (graphicsQueueIndex < 0 || presentQueueIndex < 0) {
                logger.severe("Vulkan: failed to find graphics/present queues")
                nativeDestroyInstance(instance)
                return false
            }

            logicalDevice = nativeCreateLogicalDevice(physicalDevice, graphicsQueueIndex, presentQueueIndex)
            if (logicalDevice == 0L) {
                logger.severe("Vulkan logical device creation failed")
                nativeDestroyInstance(instance)
                return false
            }
            logger.info("Vulkan logical device created")

            commandPool = nativeCreateCommandPool(logicalDevice, graphicsQueueIndex)
            if (commandPool == 0L) {
                logger.severe("Vulkan command pool creation failed")
                cleanup()
                nativeDestroyInstance(instance)
                return false
            }

            val formats = nativeGetSurfaceFormats(physicalDevice, surface)
            if (formats.isEmpty()) {
                logger.severe("Vulkan: no surface formats available")
                cleanup()
                nativeDestroyInstance(instance)
                return false
            }
            surfaceFormat = formats.find { (it and 0xFFFFFF) == 0x57524742 } ?: formats[0]
            logger.info("Vulkan surface format: $surfaceFormat")

            val caps = nativeGetSurfaceCapabilities(physicalDevice, surface)
            val width = minOf(1920, caps and 0xFFFF)
            val height = minOf(1080, (caps shr 16) and 0xFFFF)
            swapchain = nativeCreateSwapchain(logicalDevice, surface, surfaceFormat, width, height)
            if (swapchain == 0L) {
                logger.severe("Vulkan swapchain creation failed")
                cleanup()
                nativeDestroyInstance(instance)
                return false
            }
            logger.info("Vulkan swapchain created: ${width}x${height}")

            renderPass = nativeCreateRenderPass(logicalDevice, surfaceFormat)
            if (renderPass == 0L) {
                logger.severe("Vulkan render pass creation failed")
                cleanup()
                nativeDestroyInstance(instance)
                return false
            }

            logger.info("Vulkan initialized successfully")
            return true
        } catch (e: Throwable) {
            logger.severe("Vulkan initialization threw: ${e.message}")
            return false
        }
    }

    fun getLogicalDevice(): Long = logicalDevice
    fun getSwapchain(): Long = swapchain
    fun getRenderPass(): Long = renderPass
    fun getCommandPool(): Long = commandPool
    fun getGraphicsQueueIndex(): Int = graphicsQueueIndex

    fun cleanup() {
        try {
            if (logicalDevice != 0L) {
                nativeDeviceWaitIdle(logicalDevice)
                if (renderPass != 0L) nativeDestroyRenderPass(logicalDevice, renderPass)
                if (swapchain != 0L) nativeDestroySwapchain(logicalDevice, swapchain)
                if (commandPool != 0L) nativeDestroyCommandPool(logicalDevice, commandPool)
                nativeDestroyDevice(logicalDevice)
                logicalDevice = 0L
                swapchain = 0L
                renderPass = 0L
                commandPool = 0L
                logger.info("Vulkan logical device and resources cleaned up")
            }
        } catch (e: Throwable) {
            logger.severe("Vulkan cleanup error: ${e.message}")
        }
    }
}
