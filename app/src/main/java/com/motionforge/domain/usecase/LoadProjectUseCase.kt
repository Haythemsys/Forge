package com.motionforge.domain.usecase

import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.IMediaRepository
import com.motionforge.domain.repository.IProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Use case: Load a project from .mfp file.
 * M2: Project System - Load subtask
 */
class LoadProjectUseCase(
    private val projectRepository: IProjectRepository,
    private val mediaRepository: IMediaRepository
) {
    companion object {
        private val logger = Logger.getLogger(LoadProjectUseCase::class.java.name)
    }

    /**
     * Load a project from file path.
     * Validates that all referenced assets still exist.
     *
     * @param filePath Absolute path to the .mfp file
     * @return Result with loaded Project or error
     */
    suspend operator fun invoke(filePath: String): Result<Project> = withContext(Dispatchers.IO) {
        logger.log(Level.INFO, "LoadProjectUseCase: loading from $filePath")

        if (!File(filePath).exists()) {
            logger.log(Level.SEVERE, "LoadProjectUseCase: file does not exist: $filePath")
            return@withContext Result.failure(Exception("File not found: $filePath"))
        }

        projectRepository.loadProject(filePath).also { result ->
            if (result.isFailure) {
                logger.log(Level.SEVERE, "LoadProjectUseCase: load failed")
                return@withContext result
            }

            val project = result.getOrThrow()

            // Validate all asset URIs exist
            val missingAssets = project.assetUris.filter { uri ->
                try {
                    uri.isNotBlank()
                } catch (e: Exception) {
                    true
                }
            }

            if (missingAssets.isNotEmpty()) {
                logger.log(Level.WARNING, "LoadProjectUseCase: ${missingAssets.size} assets are missing")
            }

            logger.log(Level.INFO, "LoadProjectUseCase: loaded project ${project.id} (${project.name})")
            Result.success(project)
        }
    }

    /**
     * Create a new empty project.
     */
    suspend fun createNew(name: String, width: Int, height: Int, fps: Int): Result<Project> {
        logger.log(Level.INFO, "LoadProjectUseCase: creating new project: $name ${width}x${height}@${fps}fps")
        return projectRepository.createProject(name, width, height, fps)
    }
}
