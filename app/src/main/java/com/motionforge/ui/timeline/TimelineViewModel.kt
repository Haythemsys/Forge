package com.motionforge.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.motionforge.domain.model.*
import com.motionforge.domain.usecase.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.logging.Level
import java.util.logging.Logger

data class TimelineUiState(
    val project: Project? = null,
    val selectedLayerId: String? = null,
    val selectedTrackIndex: Int = 0,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val zoomLevel: Float = 1f,
    val isLoading: Boolean = false,
    val error: String? = null,
    val hasUnsavedChanges: Boolean = false,
    val autoSaveTrigger: Long = 0L,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val currentTimeDisplay: String = "00:00:00"
)

class TimelineViewModel(
    private val saveProjectUseCase: SaveProjectUseCase,
    private val loadProjectUseCase: LoadProjectUseCase,
    private val addLayerUseCase: AddLayerUseCase,
    private val deleteLayerUseCase: DeleteLayerUseCase,
    private val reorderLayerUseCase: ReorderLayerUseCase,
    private val markerUseCase: MarkerUseCase,
    private val undoRedoUseCase: UndoRedoUseCase,
    // M3: new use cases
    private val clipDragUseCase: ClipDragUseCase,
    private val clipTrimUseCase: ClipTrimUseCase,
    private val clipSplitUseCase: ClipSplitUseCase,
    private val addTrackUseCase: AddTrackUseCase,
    private val toggleTrackMuteUseCase: ToggleTrackMuteUseCase,
    private val toggleTrackLockUseCase: ToggleTrackLockUseCase
) : ViewModel() {

    private val logger = Logger.getLogger(TimelineViewModel::class.java.name)
    private val _uiState = MutableStateFlow(TimelineUiState())
    val uiState: StateFlow<TimelineUiState> = _uiState.asStateFlow()

    private var projectFilePath: String? = null

    init {
        viewModelScope.launch {
            saveProjectUseCase.autoSaveTrigger.collect { timestamp ->
                _uiState.value = _uiState.value.copy(autoSaveTrigger = timestamp)
            }
        }
    }

    // === Project lifecycle ===

    fun createProject(name: String, width: Int = 1920, height: Int = 1080, fps: Int = 30) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val result = loadProjectUseCase.createNew(name, width, height, fps)
            result.onSuccess { project ->
                _uiState.value = _uiState.value.copy(
                    project = project,
                    isLoading = false,
                    hasUnsavedChanges = true
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun loadProject(filePath: String) {
        projectFilePath = filePath
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val result = loadProjectUseCase(filePath)
            result.onSuccess { project ->
                _uiState.value = _uiState.value.copy(
                    project = project,
                    isLoading = false,
                    hasUnsavedChanges = false
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(error = e.message, isLoading = false)
            }
        }
    }

    fun saveProject() {
        val project = _uiState.value.project ?: return
        val filePath = projectFilePath ?: return
        viewModelScope.launch {
            undoRedoUseCase.saveState(project)
            val result = saveProjectUseCase(project, filePath)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(hasUnsavedChanges = false)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    // === Timeline navigation ===

    fun setPlayhead(positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0)
        _uiState.value = _uiState.value.copy(
            playheadMs = safe,
            currentTimeDisplay = formatTimeDisplay(safe)
        )
    }

    fun togglePlayback() {
        _uiState.value = _uiState.value.copy(isPlaying = !_uiState.value.isPlaying)
    }

    fun setZoom(level: Float) {
        _uiState.value = _uiState.value.copy(zoomLevel = level.coerceIn(0.1f, 16f))
    }

    fun zoomIn() = setZoom(_uiState.value.zoomLevel * 1.5f)
    fun zoomOut() = setZoom(_uiState.value.zoomLevel / 1.5f)

    // === Layer operations ===

    fun addLayer(type: AddLayerUseCase.LayerTypeInput, sourceUri: String = "") {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val layer = addLayerUseCase(
            AddLayerUseCase.AddLayerParams(
                type = type,
                trackIndex = _uiState.value.selectedTrackIndex,
                sourceUri = sourceUri
            )
        )

        val updatedTracks = project.tracks.toMutableList()
        val trackIndex = _uiState.value.selectedTrackIndex
        if (trackIndex < updatedTracks.size) {
            val track = updatedTracks[trackIndex]
            updatedTracks[trackIndex] = track.copy(layers = track.layers + layer)
        } else {
            // Create track if it doesn't exist
            val newTrack = Track(
                id = java.util.UUID.randomUUID().toString(),
                name = "Track 1",
                layers = listOf(layer),
                heightDp = 60
            )
            updatedTracks.add(newTrack)
        }

        val updatedProject = project.copy(tracks = updatedTracks)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            selectedLayerId = layer.id,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
        logger.log(Level.INFO, "TimelineViewModel: layer added — ${layer.id}")
    }

    fun deleteLayer(layerId: String) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val updatedProject = deleteLayerUseCase(project, layerId)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            selectedLayerId = if (_uiState.value.selectedLayerId == layerId) null else _uiState.value.selectedLayerId,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
    }

    fun selectLayer(layerId: String?) {
        _uiState.value = _uiState.value.copy(selectedLayerId = layerId)
    }

    fun selectTrack(trackIndex: Int) {
        _uiState.value = _uiState.value.copy(selectedTrackIndex = trackIndex)
    }

    // === Clip drag operations (M3) ===

    fun moveClip(clipId: String, toTrackIndex: Int, toStartMs: Long) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val updatedProject = clipDragUseCase(project, clipId, toTrackIndex, toStartMs)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
        logger.log(Level.INFO, "TimelineViewModel: clip $clipId moved to track $toTrackIndex at ${toStartMs}ms")
    }

    fun trimClip(clipId: String, edge: ClipTrimUseCase.TrimEdge, newPointMs: Long) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val updatedProject = clipTrimUseCase(
            project,
            ClipTrimUseCase.TrimParams(clipId, edge, newPointMs)
        )
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
    }

    fun splitClip(clipId: String, splitAtMs: Long) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val updatedProject = clipSplitUseCase(project, clipId, splitAtMs)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
    }

    // === Track operations (M3) ===

    fun addTrack(name: String? = null) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)

        val updatedProject = addTrackUseCase(project, name)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
        logger.log(Level.INFO, "TimelineViewModel: track added")
    }

    fun toggleTrackMute(trackId: String) {
        val project = _uiState.value.project ?: return
        val updatedProject = toggleTrackMuteUseCase(project, trackId)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true
        )
    }

    fun toggleTrackLock(trackId: String) {
        val project = _uiState.value.project ?: return
        val updatedProject = toggleTrackLockUseCase(project, trackId)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true
        )
    }

    // === Marker operations (M3) ===

    fun addMarker(timestampMs: Long, label: String = "", color: Int = 0xFFFF0000.toInt()) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)
        val updatedProject = markerUseCase.addMarker(project, timestampMs, label, color)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
        logger.log(Level.INFO, "TimelineViewModel: marker added at ${timestampMs}ms")
    }

    fun removeMarker(markerId: String) {
        val project = _uiState.value.project ?: return
        undoRedoUseCase.saveState(project)
        val updatedProject = markerUseCase.removeMarker(project, markerId)
        _uiState.value = _uiState.value.copy(
            project = updatedProject,
            hasUnsavedChanges = true,
            canUndo = undoRedoUseCase.canUndo()
        )
    }

    // === Undo/Redo ===

    fun undo() {
        val current = _uiState.value.project ?: return
        val previous = undoRedoUseCase.undo(current)
        if (previous != null) {
            _uiState.value = _uiState.value.copy(
                project = previous,
                hasUnsavedChanges = true,
                canUndo = undoRedoUseCase.canUndo(),
                canRedo = undoRedoUseCase.canRedo()
            )
        }
    }

    fun redo() {
        val current = _uiState.value.project ?: return
        val next = undoRedoUseCase.redo(current)
        if (next != null) {
            _uiState.value = _uiState.value.copy(
                project = next,
                hasUnsavedChanges = true,
                canUndo = undoRedoUseCase.canUndo(),
                canRedo = undoRedoUseCase.canRedo()
            )
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        saveProjectUseCase.stopAutoSave()
        super.onCleared()
    }

    companion object {
        private const val TAG = "TimelineViewModel"

        fun formatTimeDisplay(ms: Long): String {
            val totalSeconds = ms / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            val frames = ((ms % 1000) * 30 / 1000) // approximate frame at 30fps
            return "%02d:%02d:%02d".format(minutes, seconds, frames)
        }
    }
}
