package com.motionforge.domain.usecase

import com.motionforge.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.logging.Level
import java.util.logging.Logger
import java.util.UUID

/**
 * Use case: Add, remove, reorder, and update layers.
 * M4: Layer System
 */
class AddLayerUseCase {
    companion object {
        private val logger = Logger.getLogger(AddLayerUseCase::class.java.name)
    }

    data class AddLayerParams(
        val type: LayerTypeInput,
        val trackIndex: Int = 0,
        val name: String? = null,
        val sourceUri: String = "",
        val durationMs: Long = 5000L
    )

    enum class LayerTypeInput { VIDEO, IMAGE, TEXT, SHAPE, AUDIO }

    operator fun invoke(params: AddLayerParams): Layer {
        val id = UUID.randomUUID().toString()
        val name = params.name ?: when (params.type) {
            LayerTypeInput.VIDEO -> "Video ${id.take(4)}"
            LayerTypeInput.IMAGE -> "Image ${id.take(4)}"
            LayerTypeInput.TEXT -> "Text ${id.take(4)}"
            LayerTypeInput.SHAPE -> "Shape ${id.take(4)}"
            LayerTypeInput.AUDIO -> "Audio ${id.take(4)}"
        }

        val layer = when (params.type) {
            LayerTypeInput.VIDEO -> VideoLayer(
                id = id,
                name = name,
                trackIndex = params.trackIndex,
                startMs = 0L,
                durationMs = params.durationMs,
                visible = true,
                locked = false,
                sourceUri = params.sourceUri
            )
            LayerTypeInput.IMAGE -> ImageLayer(
                id = id,
                name = name,
                trackIndex = params.trackIndex,
                startMs = 0L,
                durationMs = params.durationMs,
                visible = true,
                locked = false,
                sourceUri = params.sourceUri
            )
            LayerTypeInput.TEXT -> TextLayer(
                id = id,
                name = name,
                trackIndex = params.trackIndex,
                startMs = 0L,
                durationMs = params.durationMs,
                visible = true,
                locked = false,
                content = "Text",
                fontSize = 48f,
                textColor = 0xFFFFFFFF.toInt(),
                opacity = 1f,
                rotation = 0f
            )
            LayerTypeInput.SHAPE -> ShapeLayer(
                id = id,
                name = name,
                trackIndex = params.trackIndex,
                startMs = 0L,
                durationMs = params.durationMs,
                visible = true,
                locked = false,
                shapeType = ShapeType.RECTANGLE,
                fillColor = 0xFF2196F3.toInt()
            )
            LayerTypeInput.AUDIO -> AudioLayer(
                id = id,
                name = name,
                trackIndex = params.trackIndex,
                startMs = 0L,
                durationMs = params.durationMs,
                visible = true,
                locked = false,
                sourceUri = params.sourceUri,
                volume = 1f,
                loop = false
            )
        }

        logger.log(Level.INFO, "AddLayerUseCase: added ${params.type} layer — id=$id")
        return layer
    }
}

/**
 * Use case: Delete a layer from a project.
 */
class DeleteLayerUseCase {
    companion object {
        private val logger = Logger.getLogger(DeleteLayerUseCase::class.java.name)
    }

    operator fun invoke(project: Project, layerId: String): Project {
        logger.log(Level.INFO, "DeleteLayerUseCase: deleting layer $layerId")
        val updatedTracks = project.tracks.map { track ->
            track.copy(layers = track.layers.filter { it.id != layerId })
        }
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Reorder layers within a track or move between tracks.
 */
class ReorderLayerUseCase {
    companion object {
        private val logger = Logger.getLogger(ReorderLayerUseCase::class.java.name)
    }

    data class ReorderParams(
        val layerId: String,
        val fromTrackIndex: Int,
        val toTrackIndex: Int,
        val toPosition: Int // 0 = top, higher = lower
    )

    operator fun invoke(project: Project, params: ReorderParams): Project {
        logger.log(Level.INFO, "ReorderLayerUseCase: layer=${params.layerId} from=${params.fromTrackIndex} to=${params.toTrackIndex} pos=${params.toPosition}")

        // Find the layer
        val fromTrack = project.tracks.getOrNull(params.fromTrackIndex) ?: return project
        val layer = fromTrack.layers.find { it.id == params.layerId } ?: return project

        // Remove from source track
        val updatedTracks = project.tracks.toMutableList()
        val trackIndex = params.fromTrackIndex
        val sourceTrack = updatedTracks[trackIndex].copy(
            layers = updatedTracks[trackIndex].layers.filter { it.id != params.layerId }
        )
        updatedTracks[trackIndex] = sourceTrack

        // Insert into target track
        if (params.toTrackIndex < updatedTracks.size) {
            val targetLayers = updatedTracks[params.toTrackIndex].layers.toMutableList()
            val insertPos = params.toPosition.coerceIn(0, targetLayers.size)
            val updatedLayer = when (layer) {
                is VideoLayer -> layer.copy(trackIndex = params.toTrackIndex)
                is ImageLayer -> layer.copy(trackIndex = params.toTrackIndex)
                is TextLayer -> layer.copy(trackIndex = params.toTrackIndex)
                is ShapeLayer -> layer.copy(trackIndex = params.toTrackIndex)
                is AudioLayer -> layer.copy(trackIndex = params.toTrackIndex)
            }
            targetLayers.add(insertPos, updatedLayer)
            updatedTracks[params.toTrackIndex] = updatedTracks[params.toTrackIndex].copy(layers = targetLayers)
        }

        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Add or remove timeline markers.
 */
class MarkerUseCase {
    companion object {
        private val logger = Logger.getLogger(MarkerUseCase::class.java.name)
    }

    fun addMarker(project: Project, timestampMs: Long, label: String, color: Int): Project {
        val marker = Marker(
            id = UUID.randomUUID().toString(),
            timestampMs = timestampMs,
            label = label,
            color = color
        )
        val updatedMarkers = (project.markers + marker).sortedBy { it.timestampMs }
        logger.log(Level.INFO, "MarkerUseCase: added marker at ${timestampMs}ms")
        return project.copy(markers = updatedMarkers)
    }

    fun removeMarker(project: Project, markerId: String): Project {
        return project.copy(markers = project.markers.filter { it.id != markerId })
    }
}

/**
 * Use case: Update a specific property of a layer.
 * M4: Layer System
 */
class UpdateLayerPropertyUseCase {
    companion object {
        private val logger = Logger.getLogger(UpdateLayerPropertyUseCase::class.java.name)
    }

    enum class Property {
        // VideoLayer
        VIDEO_OPACITY, VIDEO_VOLUME,
        // ImageLayer
        IMAGE_OPACITY, IMAGE_POSITION_X, IMAGE_POSITION_Y, IMAGE_SCALE, IMAGE_ROTATION,
        // TextLayer
        TEXT_CONTENT, TEXT_FONT_SIZE, TEXT_COLOR, TEXT_OPACITY, TEXT_ROTATION,
        // ShapeLayer
        SHAPE_FILL_COLOR, SHAPE_STROKE_COLOR, SHAPE_STROKE_WIDTH,
        SHAPE_CORNER_RADIUS, SHAPE_OPACITY, SHAPE_ROTATION,
        // AudioLayer
        AUDIO_VOLUME, AUDIO_LOOP,
        // Common
        VISIBLE, LOCKED, START_MS, DURATION_MS
    }

    data class UpdateParams(
        val layerId: String,
        val property: Property,
        val value: Any
    )

    @Suppress("UNCHECKED_CAST")
    operator fun invoke(project: Project, params: UpdateParams): Project {
        logger.log(Level.INFO, "UpdateLayerPropertyUseCase: layer=${params.layerId} prop=${params.property} value=${params.value}")

        val updatedTracks = project.tracks.map { track ->
            val updatedLayers = track.layers.map { layer ->
                if (layer.id != params.layerId) return@map layer

                when (layer) {
                    is VideoLayer -> updateVideoLayer(layer, params)
                    is ImageLayer -> updateImageLayer(layer, params)
                    is TextLayer -> updateTextLayer(layer, params)
                    is ShapeLayer -> updateShapeLayer(layer, params)
                    is AudioLayer -> updateAudioLayer(layer, params)
                }
            }
            track.copy(layers = updatedLayers)
        }
        return project.copy(tracks = updatedTracks)
    }

    private fun updateVideoLayer(layer: VideoLayer, params: UpdateParams): VideoLayer {
        return when (params.property) {
            Property.VISIBLE -> layer.copy(visible = params.value as Boolean)
            Property.LOCKED -> layer.copy(locked = params.value as Boolean)
            Property.START_MS -> layer.copy(startMs = (params.value as Number).toLong())
            Property.DURATION_MS -> layer.copy(durationMs = (params.value as Number).toLong())
            else -> layer
        }
    }

    private fun updateImageLayer(layer: ImageLayer, params: UpdateParams): ImageLayer {
        val v = params.value
        return when (params.property) {
            Property.VISIBLE -> layer.copy(visible = v as Boolean)
            Property.LOCKED -> layer.copy(locked = v as Boolean)
            Property.START_MS -> layer.copy(startMs = (v as Number).toLong())
            Property.DURATION_MS -> layer.copy(durationMs = (v as Number).toLong())
            Property.IMAGE_OPACITY -> layer.copy(opacity = (v as Number).toFloat().coerceIn(0f, 1f))
            Property.IMAGE_POSITION_X -> layer.copy(positionX = (v as Number).toFloat())
            Property.IMAGE_POSITION_Y -> layer.copy(positionY = (v as Number).toFloat())
            Property.IMAGE_SCALE -> layer.copy(scale = (v as Number).toFloat().coerceAtLeast(0.01f))
            Property.IMAGE_ROTATION -> layer.copy(rotation = (v as Number).toFloat())
            else -> layer
        }
    }

    private fun updateTextLayer(layer: TextLayer, params: UpdateParams): TextLayer {
        val v = params.value
        return when (params.property) {
            Property.VISIBLE -> layer.copy(visible = v as Boolean)
            Property.LOCKED -> layer.copy(locked = v as Boolean)
            Property.START_MS -> layer.copy(startMs = (v as Number).toLong())
            Property.DURATION_MS -> layer.copy(durationMs = (v as Number).toLong())
            Property.TEXT_CONTENT -> layer.copy(content = v as String)
            Property.TEXT_FONT_SIZE -> {
                val clamped = (v as Number).toFloat().coerceIn(8f, 200f)
                layer.copy(fontSize = clamped)
            }
            Property.TEXT_COLOR -> layer.copy(textColor = v as Int)
            Property.TEXT_OPACITY -> layer.copy(opacity = (v as Number).toFloat().coerceIn(0f, 1f))
            Property.TEXT_ROTATION -> layer.copy(rotation = (v as Number).toFloat())
            else -> layer
        }
    }

    private fun updateShapeLayer(layer: ShapeLayer, params: UpdateParams): ShapeLayer {
        val v = params.value
        return when (params.property) {
            Property.VISIBLE -> layer.copy(visible = v as Boolean)
            Property.LOCKED -> layer.copy(locked = v as Boolean)
            Property.START_MS -> layer.copy(startMs = (v as Number).toLong())
            Property.DURATION_MS -> layer.copy(durationMs = (v as Number).toLong())
            Property.SHAPE_FILL_COLOR -> layer.copy(fillColor = v as Int)
            Property.SHAPE_STROKE_COLOR -> layer.copy(strokeColor = v as Int)
            Property.SHAPE_STROKE_WIDTH -> layer.copy(strokeWidth = (v as Number).toFloat())
            Property.SHAPE_CORNER_RADIUS -> layer.copy(cornerRadius = (v as Number).toFloat())
            Property.SHAPE_OPACITY -> layer.copy(opacity = (v as Number).toFloat().coerceIn(0f, 1f))
            Property.SHAPE_ROTATION -> layer.copy(rotation = (v as Number).toFloat())
            else -> layer
        }
    }

    private fun updateAudioLayer(layer: AudioLayer, params: UpdateParams): AudioLayer {
        val v = params.value
        return when (params.property) {
            Property.VISIBLE -> layer.copy(visible = v as Boolean)
            Property.LOCKED -> layer.copy(locked = v as Boolean)
            Property.START_MS -> layer.copy(startMs = (v as Number).toLong())
            Property.DURATION_MS -> layer.copy(durationMs = (v as Number).toLong())
            Property.AUDIO_VOLUME -> layer.copy(volume = (v as Number).toFloat().coerceIn(0f, 1f))
            Property.AUDIO_LOOP -> layer.copy(loop = v as Boolean)
            else -> layer
        }
    }
}
