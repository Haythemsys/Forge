package com.motionforge.engine

import android.util.Log

/**
 * Kotlin JNI wrapper for the C++ ShaderManager.
 * Manages GPU shader compilation and caching.
 */
class ShaderManager private constructor() {

    private var nativePtr: Long = 0L

    companion object {
        init {
            System.loadLibrary("motionforge_engine")
            Log.i("MotionForge", "ShaderManager: native library loaded")
        }
    }

    /**
     * Initialize the shader manager.
     */
    fun initialize(): Boolean {
        nativePtr = nativeInit()
        if (nativePtr == 0L) {
            Log.e("MotionForge", "ShaderManager: failed to initialize")
            return false
        }
        return true
    }

    /**
     * Compile a shader pair (vertex + fragment).
     * @param name Unique name for this shader program
     * @param vertexSrc GLSL vertex shader source
     * @param fragmentSrc GLSL fragment shader source
     * @return true if compilation succeeded
     */
    fun compileShader(name: String, vertexSrc: String, fragmentSrc: String): Boolean {
        if (nativePtr == 0L) return false
        val result = nativeCompileShader(nativePtr, name, vertexSrc, fragmentSrc)
        if (!result) {
            Log.e("MotionForge", "ShaderManager: failed to compile shader: $name")
        }
        return result
    }

    /**
     * Shutdown the shader manager.
     */
    fun shutdown() {
        if (nativePtr != 0L) {
            nativeShutdown(nativePtr)
            nativePtr = 0L
        }
    }

    // ─── Native methods ────────────────────────────────────────────

    private external fun nativeInit(): Long
    private external fun nativeCompileShader(nativePtr: Long, name: String, vertexSrc: String, fragmentSrc: String): Boolean
    private external fun nativeShutdown(nativePtr: Long)
}
