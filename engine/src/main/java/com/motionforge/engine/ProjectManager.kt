package com.motionforge.engine

import android.util.Log

/**
 * Kotlin JNI wrapper for the C++ ProjectManager.
 * Handles serialization/deserialization of .mfp project files.
 */
class ProjectManager private constructor() {

    private var nativePtr: Long = 0L

    companion object {
        init {
            System.loadLibrary("motionforge_engine")
            Log.i("MotionForge", "ProjectManager: native library loaded")
        }
    }

    /**
     * Initialize the project manager.
     */
    fun initialize(): Boolean {
        nativePtr = nativeInit()
        if (nativePtr == 0L) {
            Log.e("MotionForge", "ProjectManager: failed to initialize")
            return false
        }
        return true
    }

    /**
     * Serialize a project to a file path.
     * @param projectPath Absolute path to the .mfp file
     * @return "ok" on success, or error message
     */
    fun serialize(projectPath: String): String {
        if (nativePtr == 0L) return "not initialized"
        return nativeSerialize(nativePtr, projectPath)
    }

    /**
     * Deserialize a project from a file path.
     * @param projectPath Absolute path to the .mfp file
     * @return A handle (pointer) to the deserialized project, or 0 on failure
     */
    fun deserialize(projectPath: String): Long {
        if (nativePtr == 0L) return 0L
        return nativeDeserialize(nativePtr, projectPath)
    }

    /**
     * Free a project handle.
     */
    fun freeProject(handle: Long) {
        if (nativePtr != 0L && handle != 0L) {
            nativeFree(nativePtr, handle)
        }
    }

    /**
     * Shutdown the project manager.
     */
    fun shutdown() {
        if (nativePtr != 0L) {
            nativeShutdown(nativePtr)
            nativePtr = 0L
        }
    }

    // ─── Native methods ────────────────────────────────────────────

    private external fun nativeInit(): Long
    private external fun nativeSerialize(nativePtr: Long, projectPath: String): String
    private external fun nativeDeserialize(nativePtr: Long, projectPath: String): Long
    private external fun nativeFree(nativePtr: Long, handle: Long)
    private external fun nativeShutdown(nativePtr: Long)
}
