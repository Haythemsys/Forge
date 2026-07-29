package com.motionforge.domain.repository

import com.motionforge.domain.model.Project
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for project persistence.
 * Implementation handles .mfp file read/write.
 */
interface IProjectRepository {
    suspend fun createProject(name: String, width: Int, height: Int, fps: Int): Result<Project>
    suspend fun saveProject(project: Project, filePath: String): Result<String>
    suspend fun loadProject(filePath: String): Result<Project>
    suspend fun getAutoSavePath(): String
    fun observeAutoSave(): Flow<Project?>
}
