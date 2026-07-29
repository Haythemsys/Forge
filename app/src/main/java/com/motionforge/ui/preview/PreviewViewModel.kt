package com.motionforge.ui.preview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.motionforge.domain.model.Project
import com.motionforge.domain.repository.ExportCodec
import com.motionforge.domain.repository.ExportResolution
import com.motionforge.domain.usecase.ExportVideoUseCase
import com.motionforge.domain.usecase.LoadProjectUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

data class ExportUiState(
    val project: Project? = null,
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val outputPath: String? = null,
    val error: String? = null,
    val selectedResolution: ExportResolution = ExportResolution.FHD_1080,
    val selectedFps: Int = 30,
    val selectedCodec: ExportCodec = ExportCodec.H264
)

class PreviewViewModel(
    private val exportVideoUseCase: ExportVideoUseCase,
    private val loadProjectUseCase: LoadProjectUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun loadProject(projectId: String) {
        viewModelScope.launch {
            // Load project from auto-save or projects directory
            // For now, project should already be in memory
        }
    }

    fun setProject(project: Project) {
        _uiState.value = _uiState.value.copy(project = project)
    }

    fun setResolution(resolution: ExportResolution) {
        _uiState.value = _uiState.value.copy(selectedResolution = resolution)
    }

    fun setFps(fps: Int) {
        _uiState.value = _uiState.value.copy(selectedFps = fps.coerceIn(24, 60))
    }

    fun setCodec(codec: ExportCodec) {
        _uiState.value = _uiState.value.copy(selectedCodec = codec)
    }

    fun startExport(outputPath: String) {
        val project = _uiState.value.project ?: return
        val state = _uiState.value

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true, progress = 0f, error = null)

            // Collect progress
            launch {
                exportVideoUseCase.progress.collect { p ->
                    _uiState.value = _uiState.value.copy(progress = p)
                }
            }

            val result = exportVideoUseCase(
                project = project,
                outputPath = outputPath,
                resolution = state.selectedResolution,
                fps = state.selectedFps,
                codec = state.selectedCodec
            )

            result.onSuccess { path ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    progress = 1f,
                    outputPath = path
                )
                Timber.i("PreviewViewModel: export complete — $path")
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    error = e.message
                )
                Timber.e(e, "PreviewViewModel: export failed")
            }
        }
    }

    fun cancelExport() {
        val project = _uiState.value.project ?: return
        viewModelScope.launch {
            exportVideoUseCase.cancel(project.id)
            _uiState.value = _uiState.value.copy(isExporting = false, progress = 0f)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
