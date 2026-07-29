package com.motionforge.domain.usecase

import com.motionforge.domain.model.Project
import com.motionforge.infrastructure.file.VersionHistoryManager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Use case: Restore a project from a versioned snapshot.
 * M2: Version History
 */
class RestoreVersionUseCase(
    private val versionHistoryManager: VersionHistoryManager
) {
    companion object {
        private val logger = Logger.getLogger(RestoreVersionUseCase::class.java.name)
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }

    /**
     * Get all available versions for a project.
     */
    suspend fun listVersions(projectId: String): List<com.motionforge.infrastructure.file.VersionSnapshot> {
        return versionHistoryManager.listVersions(projectId)
    }

    /**
     * Restore a project from a specific version file.
     * @return Result containing the restored Project, or error
     */
    suspend operator fun invoke(versionFilePath: String): Result<Project> {
        logger.log(Level.INFO, "RestoreVersionUseCase: restoring from $versionFilePath")

        val jsonString = versionHistoryManager.loadVersion(versionFilePath)
            ?: return Result.failure(Exception("Version file not found: $versionFilePath"))

        return try {
            val project = json.decodeFromString<Project>(jsonString)
            logger.log(Level.INFO, "RestoreVersionUseCase: restored project ${project.id} (${project.name})")
            Result.success(project)
        } catch (e: Exception) {
            logger.log(Level.SEVERE, "RestoreVersionUseCase: failed to parse version file — ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Delete a specific version.
     */
    suspend fun deleteVersion(versionFilePath: String): Boolean {
        return versionHistoryManager.deleteVersion(versionFilePath)
    }

    /**
     * Delete all versions for a project.
     */
    suspend fun deleteAllVersions(projectId: String) {
        versionHistoryManager.deleteAllVersions(projectId)
    }
}
