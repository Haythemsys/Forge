package com.motionforge.infrastructure.file

import android.content.Context
import android.net.Uri
import com.motionforge.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/**
 * Handles .mfp (MotionForge Project) file read/write.
 * M2: Project System - Serialization
 */
class ProjectFileSystem(private val context: Context) {

    companion object {
        private const val FILE_EXTENSION = ".mfp"
        private const val AUTO_SAVE_DIR = "autosave"
        private const val PROJECTS_DIR = "projects"

        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }
    }

    private val projectsDir: File by lazy {
        File(context.filesDir, PROJECTS_DIR).also { it.mkdirs() }
    }

    private val autoSaveDir: File by lazy {
        File(context.filesDir, AUTO_SAVE_DIR).also { it.mkdirs() }
    }

    fun getAutoSavePath(projectId: String): String {
        return File(autoSaveDir, "${projectId}$FILE_EXTENSION").absolutePath
    }

    fun getProjectPath(projectId: String, name: String): String {
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(projectsDir, "${safeName}_${projectId.take(8)}$FILE_EXTENSION").absolutePath
    }

    /**
     * Serialize and save a project to a file.
     */
    suspend fun save(project: Project, filePath: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val updatedProject = project.copy(
                modifiedAt = currentIsoTime()
            )

            val jsonString = json.encodeToString(updatedProject)

            val file = File(filePath)
            file.parentFile?.mkdirs()

            FileOutputStream(file).use { fos ->
                fos.write(jsonString.toByteArray(Charsets.UTF_8))
            }

            Result.success(filePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Load and deserialize a project from a file.
     */
    suspend fun load(filePath: String): Result<Project> = withContext(Dispatchers.IO) {
        try {
            val file = File(filePath)
            if (!file.exists()) {
                return@withContext Result.failure(Exception("File not found: $filePath"))
            }

            val jsonString = FileInputStream(file).use { fis ->
                fis.bufferedReader().readText()
            }

            if (jsonString.isBlank()) {
                return@withContext Result.failure(Exception("File is empty: $filePath"))
            }

            val project = json.decodeFromString<Project>(jsonString)

            Result.success(project)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Export project as JSON string (for sharing/debugging).
     */
    suspend fun toJson(project: Project): String = withContext(Dispatchers.IO) {
        json.encodeToString(project)
    }

    /**
     * List all saved projects.
     */
    suspend fun listProjects(): List<ProjectSummary> = withContext(Dispatchers.IO) {
        projectsDir.listFiles { f -> f.extension == "mfp" }
            ?.mapNotNull { file ->
                try {
                    val project = json.decodeFromString<Project>(file.readText())
                    ProjectSummary(
                        id = project.id,
                        name = project.name,
                        filePath = file.absolutePath,
                        modifiedAt = project.modifiedAt,
                        durationMs = project.durationMs()
                    )
                } catch (e: Exception) {
                    // skip bad project file
                    null
                }
            }
            ?.sortedByDescending { it.modifiedAt }
            ?: emptyList()
    }

    /**
     * Delete a project file.
     */
    suspend fun delete(filePath: String): Boolean = withContext(Dispatchers.IO) {
        File(filePath).delete()
    }

    private fun currentIsoTime(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
    }
}

data class ProjectSummary(
    val id: String,
    val name: String,
    val filePath: String,
    val modifiedAt: String,
    val durationMs: Long
)
