package com.motionforge.infrastructure.file

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Manages versioned snapshots of project files.
 * Saves up to MAX_VERSIONS snapshots per project.
 * M2: Version History
 */
class VersionHistoryManager(private val context: Context) {

    companion object {
        private const val MAX_VERSIONS = 5
        private const val VERSION_DIR = "versions"
        private const val VERSION_SUFFIX = ".mfp"
    }

    private val versionDir: File by lazy {
        File(context.filesDir, VERSION_DIR).also { it.mkdirs() }
    }

    /**
     * Save a versioned snapshot of the project.
     * Auto-deletes oldest versions beyond MAX_VERSIONS.
     * @param projectId Unique project ID
     * @param projectJson JSON string of the project
     * @return Path of the saved version file
     */
    suspend fun saveVersion(projectId: String, projectJson: String): String = withContext(Dispatchers.IO) {
        val dir = projectDir(projectId)
        dir.mkdirs()

        val timestamp = currentIsoTime()
        val versionFile = File(dir, "${timestamp}$VERSION_SUFFIX")
        versionFile.writeText(projectJson, Charsets.UTF_8)

        pruneOldVersions(projectId)

        versionFile.absolutePath
    }

    /**
     * List all saved versions for a project, newest first.
     * @return List of VersionSnapshot (path + timestamp)
     */
    suspend fun listVersions(projectId: String): List<VersionSnapshot> = withContext(Dispatchers.IO) {
        val dir = projectDir(projectId)
        if (!dir.exists()) return@withContext emptyList()

        dir.listFiles { f -> f.extension == "mfp" }
            ?.mapNotNull { file ->
                try {
                    // Extract timestamp from filename (ISO format)
                    val timestamp = file.nameWithoutExtension
                    VersionSnapshot(
                        filePath = file.absolutePath,
                        timestamp = timestamp,
                        sizeBytes = file.length()
                    )
                } catch (e: Exception) {
                    null
                }
            }
            ?.sortedByDescending { it.timestamp }
            ?: emptyList()
    }

    /**
     * Load a specific version by file path.
     * @return JSON string of the project at that version
     */
    suspend fun loadVersion(filePath: String): String? = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (file.exists()) file.readText(Charsets.UTF_8) else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Delete a specific version.
     */
    suspend fun deleteVersion(filePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            File(filePath).delete()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Delete ALL versions for a project.
     */
    suspend fun deleteAllVersions(projectId: String) = withContext(Dispatchers.IO) {
        val dir = projectDir(projectId)
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    /**
     * Get the latest version file path, or null if none exist.
     */
    suspend fun getLatestVersionPath(projectId: String): String? = withContext(Dispatchers.IO) {
        listVersions(projectId).maxByOrNull { it.timestamp }?.filePath
    }

    /**
     * Delete versions beyond MAX_VERSIONS, keeping newest.
     */
    private suspend fun pruneOldVersions(projectId: String) {
        val versions = listVersions(projectId)
        if (versions.size > MAX_VERSIONS) {
            val toDelete = versions.drop(MAX_VERSIONS)
            toDelete.forEach { snapshot ->
                File(snapshot.filePath).delete()
            }
        }
    }

    private fun projectDir(projectId: String): File {
        return File(versionDir, projectId)
    }

    private fun currentIsoTime(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
    }
}

/**
 * Represents a single versioned snapshot.
 */
data class VersionSnapshot(
    val filePath: String,
    val timestamp: String,
    val sizeBytes: Long
)
