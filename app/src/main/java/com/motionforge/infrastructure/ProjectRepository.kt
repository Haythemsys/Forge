package com.motionforge.infrastructure

import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.IProjectRepository
import com.motionforge.infrastructure.file.ProjectFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID

/**
 * Implementation of IProjectRepository.
 * M2: Project System
 */
class ProjectRepository(
    private val projectFileSystem: ProjectFileSystem
) : IProjectRepository {

    private val _currentProject = MutableStateFlow<Project?>(null)
    private val _autoSaveProject = MutableStateFlow<Project?>(null)

    override suspend fun createProject(name: String, width: Int, height: Int, fps: Int): Result<Project> = withContext(Dispatchers.IO) {
        Timber.d("ProjectRepository: creating project — name=$name, ${width}x${height}@${fps}fps")

        val project = Project(
            id = UUID.randomUUID().toString(),
            name = name,
            createdAt = currentIsoTime(),
            modifiedAt = currentIsoTime(),
            width = width,
            height = height,
            fps = fps,
            tracks = listOf(
                com.motionforge.domain.model.Track(
                    id = UUID.randomUUID().toString(),
                    name = "Track 1",
                    layers = emptyList(),
                    visible = true,
                    locked = false
                )
            ),
            markers = emptyList(),
            assetUris = emptyList()
        )

        _currentProject.value = project
        Result.success(project)
    }

    override suspend fun saveProject(project: Project, filePath: String): Result<String> = withContext(Dispatchers.IO) {
        _currentProject.value = project
        projectFileSystem.save(project, filePath)
    }

    override suspend fun loadProject(filePath: String): Result<Project> = withContext(Dispatchers.IO) {
        projectFileSystem.load(filePath).also { result ->
            if (result.isSuccess) {
                _currentProject.value = result.getOrNull()
            }
        }
    }

    override suspend fun getAutoSavePath(): String {
        val project = _currentProject.value ?: throw IllegalStateException("No current project")
        return projectFileSystem.getAutoSavePath(project.id)
    }

    override fun observeAutoSave(): Flow<Project?> = _autoSaveProject.asStateFlow()

    private fun currentIsoTime(): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return sdf.format(java.util.Date())
    }
}
