package com.motionforge.ui.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.IProjectRepository
import com.motionforge.domain.usecase.LoadProjectUseCase
import com.motionforge.infrastructure.file.ProjectSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

data class ProjectListUiState(
    val projects: List<ProjectSummary> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class ProjectListViewModel(
    private val loadProjectUseCase: LoadProjectUseCase,
    private val projectRepository: IProjectRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectListUiState())
    val uiState: StateFlow<ProjectListUiState> = _uiState.asStateFlow()

    init {
        loadProjects()
    }

    fun loadProjects() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val projects = projectRepository.let { repo ->
                    // Use the file system directly for listing
                    val projectFileSystem = (repo as? com.motionforge.infrastructure.ProjectRepository)
                    projectFileSystem?.let {
                        // List from file system
                        com.motionforge.infrastructure.file.ProjectFileSystem(
                            com.motionforge.MotionForgeApp.getInstance()
                        ).listProjects()
                    } ?: emptyList()
                }
                _uiState.value = _uiState.value.copy(projects = projects, isLoading = false)
            } catch (e: Exception) {
                Timber.e(e, "ProjectListViewModel: failed to load projects")
                _uiState.value = _uiState.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun createNewProject(name: String, width: Int, height: Int, fps: Int) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                val result = loadProjectUseCase.createNew(name, width, height, fps)
                if (result.isSuccess) {
                    loadProjects() // Refresh list
                } else {
                    _uiState.value = _uiState.value.copy(
                        error = result.exceptionOrNull()?.message,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun deleteProject(filePath: String) {
        viewModelScope.launch {
            try {
                com.motionforge.infrastructure.file.ProjectFileSystem(
                    com.motionforge.MotionForgeApp.getInstance()
                ).delete(filePath)
                loadProjects()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}

@Suppress("UNCHECKED_CAST")
class ProjectListViewModelFactory : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val app = com.motionforge.MotionForgeApp.getInstance()
        return ProjectListViewModel(
            com.motionforge.infrastructure.di.AppModule.provideLoadProjectUseCase(),
            com.motionforge.infrastructure.di.AppModule.provideProjectRepository()
        ) as T
    }
}
