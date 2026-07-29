package com.motionforge.engine

import android.util.Log

/**
 * Kotlin JNI wrapper for the native C++ Renderer.
 * All native methods are implemented in jni_main.cpp.
 */
class Renderer private constructor() {

    private var nativePtr: Long = 0L

    companion object {
        init {
            System.loadLibrary("motionforge_engine")
            Log.i("MotionForge", "Renderer: native library loaded")
        }
    }

    /**
     * Initialize the renderer.
     * @return true if initialization succeeded
     */
    fun initialize(): Boolean {
        nativePtr = nativeInit()
        if (nativePtr == 0L) {
            Log.e("MotionForge", "Renderer: failed to initialize native renderer")
            return false
        }
        return true
    }

    /**
     * Initialize graphics subsystem (Vulkan or GLES fallback).
     * @param sdkVersion Android SDK version
     * @return true if graphics initialized
     */
    fun initializeGraphics(sdkVersion: Int): Boolean {
        if (nativePtr == 0L) return false
        return nativeInitializeGraphics(nativePtr, sdkVersion)
    }

    /**
     * Render a single frame.
     */
    fun renderFrame() {
        if (nativePtr != 0L) {
            nativeRenderFrame(nativePtr)
        }
    }

    /**
     * Shutdown and release resources.
     */
    fun shutdown() {
        if (nativePtr != 0L) {
            nativeShutdown(nativePtr)
            nativePtr = 0L
        }
    }

    // ─── Native methods ────────────────────────────────────────────

    private external fun nativeInit(): Long
    private external fun nativeInitializeGraphics(nativePtr: Long, sdkVersion: Int): Boolean
    private external fun nativeRenderFrame(nativePtr: Long)
    private external fun nativeShutdown(nativePtr: Long)
}
