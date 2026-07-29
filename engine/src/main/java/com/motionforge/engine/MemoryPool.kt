package com.motionforge.engine

import android.util.Log

/**
 * Kotlin JNI wrapper for the C++ MemoryPool.
 * Manages pre-allocated GPU memory buffers for zero-allocation frame processing.
 */
class MemoryPool private constructor() {

    private var nativePtr: Long = 0L

    companion object {
        init {
            System.loadLibrary("motionforge_engine")
            Log.i("MotionForge", "MemoryPool: native library loaded")
        }
    }

    /**
     * Initialize the memory pool.
     * @param maxBytes Maximum memory to pre-allocate
     */
    fun initialize(maxBytes: Long): Boolean {
        nativePtr = nativeInit(maxBytes)
        if (nativePtr == 0L) {
            Log.e("MotionForge", "MemoryPool: failed to initialize")
            return false
        }
        return true
    }

    /**
     * Allocate a buffer from the pool.
     * @param sizeBytes Size in bytes
     * @return Native handle to the allocated buffer, or 0 on failure
     */
    fun allocate(sizeBytes: Long): Long {
        if (nativePtr == 0L) return 0L
        return nativeAllocate(nativePtr, sizeBytes)
    }

    /**
     * Free a buffer back to the pool.
     * @param handle Native handle returned from allocate()
     */
    fun free(handle: Long) {
        if (nativePtr != 0L && handle != 0L) {
            nativeFree(nativePtr, handle)
        }
    }

    /**
     * Shutdown the memory pool.
     */
    fun shutdown() {
        if (nativePtr != 0L) {
            nativeShutdown(nativePtr)
            nativePtr = 0L
        }
    }

    // ─── Native methods ────────────────────────────────────────────

    private external fun nativeInit(maxBytes: Long): Long
    private external fun nativeAllocate(nativePtr: Long, sizeBytes: Long): Long
    private external fun nativeFree(nativePtr: Long, handle: Long)
    private external fun nativeShutdown(nativePtr: Long)
}
