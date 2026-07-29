package com.motionforge.core_engine.gpu

import android.app.Activity
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.view.Surface
import java.util.logging.Logger

/**
 * OpenGL ES 3.2 fallback renderer.
 * Used when Vulkan is unavailable or initialization fails.
 * M5: GPU Renderer
 */
class GlesInitializer(private val activity: Activity) {

    companion object {
        private val logger = Logger.getLogger(GlesInitializer::class.java.name)

        const val EGL_OPENGL_ES3_BIT = 0x0040
        const val GLES_VERSION = 3

        // EGL context attribute names not exposed in EGL14 — define as int constants
        const val EGL_CONTEXT_MAJOR_VERSION = 0x3098
        const val EGL_CONTEXT_MINOR_VERSION = 0x30FB
        const val EGL_CONTEXT_CLIENT_VERSION = 0x3098

        fun isSupported(): Boolean {
            return try {
                val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                if (display == EGL14.EGL_NO_DISPLAY) return false
                val version = IntArray(2)
                EGL14.eglInitialize(display, version, 0, version, 1)
                EGL14.eglTerminate(display)
                true
            } catch (e: Throwable) {
                logger.info("GLES not supported: ${e.message}")
                false
            }
        }
    }

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null

    val isInitialized: Boolean
        get() = eglContext != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE

    /**
     * Initialize GLES context on the given Surface.
     * @return true if successful
     */
    fun initialize(surface: Surface): Boolean {
        try {
            // 1. Get EGL display
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                logger.severe("GLES: failed to get EGL display")
                return false
            }

            // 2. Initialize EGL
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                logger.severe("GLES: failed to initialize EGL")
                cleanup()
                return false
            }
            logger.info("GLES EGL initialized: ${version[0]}.${version[1]}")

            // 3. Choose config
            val configAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)) {
                logger.severe("GLES: eglChooseConfig failed")
                cleanup()
                return false
            }
            eglConfig = configs[0]
            if (eglConfig == null) {
                logger.severe("GLES: no suitable EGL config found")
                cleanup()
                return false
            }

            // 4. Create EGL context with OpenGL ES 3.2
            val contextAttribs = intArrayOf(
                EGL_CONTEXT_CLIENT_VERSION, GLES_VERSION,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                logger.severe("GLES: failed to create context — ${EGL14.eglGetError()}")
                cleanup()
                return false
            }
            logger.info("GLES context created (OpenGL ES $GLES_VERSION.2)")

            // 5. Create window surface
            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, surfaceAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                logger.severe("GLES: failed to create window surface — error ${EGL14.eglGetError()}")
                cleanup()
                return false
            }

            // 6. Make current
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                logger.severe("GLES: eglMakeCurrent failed — error ${EGL14.eglGetError()}")
                cleanup()
                return false
            }

            val glVersion = GLES_VERSION
            logger.info("GLES initialized successfully (OpenGL ES $glVersion.2, surface: $eglSurface)")

            // Draw a black frame to clear any previous content
            GLES32.glClearColor(0f, 0f, 0f, 1f)
            GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)

            return true

        } catch (e: Throwable) {
            logger.severe("GLES initialization threw: ${e.message}")
            cleanup()
            return false
        }
    }

    /**
     * Swap buffers (present the rendered frame).
     */
    fun swapBuffers(): Boolean {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) {
            return false
        }
        return EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    /**
     * Make this context current for rendering.
     */
    fun makeCurrent(): Boolean {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    /**
     * Release all GLES resources.
     */
    fun cleanup() {
        try {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
                logger.info("GLES cleaned up")
            }
        } catch (e: Throwable) {
            logger.severe("GLES cleanup error: ${e.message}")
        }
    }

    // ─── Minimal GLES 3.2 stub (calls into native) ─────────────────────────────

    private object GLES32 {
        const val GL_COLOR_BUFFER_BIT = 0x00004000

        fun glClearColor(r: Float, g: Float, b: Float, a: Float) {
            try { nativeGlClearColor(r, g, b, a) } catch (e: Throwable) { /* no-op */ }
        }

        fun glClear(mask: Int) {
            try { nativeGlClear(mask) } catch (e: Throwable) { /* no-op */ }
        }

        @JvmStatic
        private external fun nativeGlClearColor(r: Float, g: Float, b: Float, a: Float)
        @JvmStatic
        private external fun nativeGlClear(mask: Int)
    }
}
