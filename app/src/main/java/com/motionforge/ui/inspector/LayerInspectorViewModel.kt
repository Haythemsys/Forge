package com.motionforge.ui.inspector

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.motionforge.domain.model.*
import com.motionforge.domain.usecase.UpdateLayerPropertyUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.logging.Level
import java.util.logging.Logger

/**
 * ViewModel for the Layer Inspector panel.
 * M4: Layer System
 */
class LayerInspectorViewModel : ViewModel() {
    companion object {
        private val logger = Logger.getLogger(LayerInspectorViewModel::class.java.name)
    }

    data class InspectorUiState(
        val selectedLayer: Layer? = null,
        val layerType: LayerType = LayerType.NONE
    )

    enum class LayerType { NONE, VIDEO, IMAGE, TEXT, SHAPE, AUDIO }

    private val _uiState = MutableStateFlow(InspectorUiState())
    val uiState: StateFlow<InspectorUiState> = _uiState.asStateFlow()

    private val updateLayerPropertyUseCase = UpdateLayerPropertyUseCase()

    fun setSelectedLayer(layer: Layer?) {
        val type = when (layer) {
            is VideoLayer -> LayerType.VIDEO
            is ImageLayer -> LayerType.IMAGE
            is TextLayer -> LayerType.TEXT
            is ShapeLayer -> LayerType.SHAPE
            is AudioLayer -> LayerType.AUDIO
            null -> LayerType.NONE
        }
        _uiState.value = InspectorUiState(selectedLayer = layer, layerType = type)
        logger.log(Level.FINE, "LayerInspectorViewModel: selected ${layer?.javaClass?.simpleName ?: "none"}")
    }

    fun updateProperty(project: Project, layerId: String, property: UpdateLayerPropertyUseCase.Property, value: Any): Project {
        val updatedProject = updateLayerPropertyUseCase(
            project,
            UpdateLayerPropertyUseCase.UpdateParams(layerId, property, value)
        )
        // Update local state with new layer
        val newLayer = findLayerById(updatedProject, layerId)
        setSelectedLayer(newLayer)
        return updatedProject
    }

    private fun findLayerById(project: Project, layerId: String): Layer? {
        for (track in project.tracks) {
            for (layer in track.layers) {
                if (layer.id == layerId) return layer
            }
        }
        return null
    }
}
