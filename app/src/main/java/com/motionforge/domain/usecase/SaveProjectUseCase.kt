package com.motionforge.domain.usecase

import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.IProjectRepository
import com.motionforge.infrastructure.file.VersionHistoryManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Use case: Save project with auto-save support.
 * M2: Project System - Auto-save subtask
 */
class SaveProjectUseCase(
    private val projectRepository: IProjectRepository,
    private val versionHistoryManager: VersionHistoryManager
) {
    private var autoSaveJob: Job? = null
    private var lastSavedProject: Project? = null
    private val _autoSaveTrigger = MutableStateFlow<Long>(0L)

    val autoSaveTrigger: StateFlow<Long> = _autoSaveTrigger

    companion object {
        private const val AUTO_SAVE_INTERVAL_MS = 30_000L // 30 seconds
        private val logger = Logger.getLogger(SaveProjectUseCase::class.java.name)
        private val json = Json { encodeDefaults = true }
    }

    /**
     * Save project to the given file path and create a versioned snapshot.
     */
    suspend operator fun invoke(project: Project, filePath: String): Result<String> {
        logger.log(Level.INFO, "SaveProjectUseCase: saving project ${project.id} to $filePath")

        val saveResult = projectRepository.saveProject(project, filePath)

        if (saveResult.isSuccess) {
            lastSavedProject = project

            // Create versioned snapshot for history
            val jsonString = json.encodeToString(project)
            versionHistoryManager.saveVersion(project.id, jsonString)
            logger.log(Level.INFO, "SaveProjectUseCase: version snapshot saved")
        } else {
            logger.log(Level.SEVERE, "SaveProjectUseCase: save failed — ${saveResult.exceptionOrNull()?.message}")
        }

        return saveResult
    }

    /**
     * Start auto-save timer. Saves every 30 seconds if dirty.
     * Call from ViewModel's scope.
     */
    fun startAutoSave(
        scope: CoroutineScope,
        projectFlow: kotlinx.coroutines.flow.StateFlow<Project?>
    ) {
        stopAutoSave()
        autoSaveJob = scope.launch {
            while (isActive) {
                delay(AUTO_SAVE_INTERVAL_MS)
                val project = projectFlow.value ?: continue
                if (project != lastSavedProject) {
                    val autoSavePath = projectRepository.getAutoSavePath()
                    logger.log(Level.INFO, "SaveProjectUseCase: auto-saving to $autoSavePath")
                    val result = projectRepository.saveProject(project, autoSavePath)
                    if (result.isSuccess) {
                        lastSavedProject = project
                        _autoSaveTrigger.value = System.currentTimeMillis()
                    }
                }
            }
        }
        logger.log(Level.INFO, "SaveProjectUseCase: auto-save started (interval=${AUTO_SAVE_INTERVAL_MS}ms)")
    }

    fun stopAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = null
        logger.log(Level.INFO, "SaveProjectUseCase: auto-save stopped")
    }

    fun hasUnsavedChanges(current: Project?): Boolean = current != lastSavedProject
}
