package com.motionforge.engine

import android.util.Log
import java.io.File

/**
 * Kotlin JNI wrapper for the C++ FramePipeline.
 * Handles video decoding and proxy generation via FFmpeg.
 */
class FramePipeline private constructor() {

    private var nativePtr: Long = 0L

    companion object {
        init {
            System.loadLibrary("motionforge_engine")
            Log.i("MotionForge", "FramePipeline: native library loaded")
        }
    }

    /**
     * Initialize the frame pipeline.
     */
    fun initialize(): Boolean {
        nativePtr = nativeInit()
        if (nativePtr == 0L) {
            Log.e("MotionForge", "FramePipeline: failed to initialize native pipeline")
            return false
        }
        return true
    }

    /**
     * Generate a 720p proxy from a source video.
     * @param inputUri Content URI or file path of the source video
     * @param outputDir Directory to store the proxy file
     * @return Absolute path to the generated proxy, or empty string on failure
     */
    fun generateProxy(inputUri: String, outputDir: File): String {
        if (nativePtr == 0L) return ""
        val result = nativeGenerateProxy(nativePtr, inputUri, outputDir.absolutePath)
        Log.d("MotionForge", "FramePipeline: generateProxy result=$result")
        return result
    }

    /**
     * Get current proxy generation progress (0.0 to 1.0).
     */
    fun getProgress(): Float {
        if (nativePtr == 0L) return 0f
        return nativeGetProgress(nativePtr)
    }

    /**
     * Shutdown the pipeline.
     */
    fun shutdown() {
        if (nativePtr != 0L) {
            nativeShutdown(nativePtr)
            nativePtr = 0L
        }
    }

    // ─── Native methods ────────────────────────────────────────────

    private external fun nativeInit(): Long
    private external fun nativeGenerateProxy(nativePtr: Long, inputUri: String, outputDir: String): String
    private external fun nativeGetProgress(nativePtr: Long): Float
    private external fun nativeShutdown(nativePtr: Long)
}
