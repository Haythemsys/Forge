package com.motionforge.domain.model

import kotlinx.serialization.Serializable

/**
 * Represents a MotionForge project file (.mfp).
 * Serialized as JSON with version field for forward compatibility.
 */
@Serializable
data class Project(
    val version: Int = CURRENT_VERSION,
    val id: String = "",
    val name: String = "Untitled",
    val createdAt: String = "",
    val modifiedAt: String = "",
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Int = 30,
    val tracks: List<Track> = emptyList(),
    val markers: List<Marker> = emptyList(),
    val assetUris: List<String> = emptyList()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }

    fun isValid(): Boolean = version == CURRENT_VERSION && id.isNotBlank()

    fun durationMs(): Long {
        if (tracks.isEmpty()) return 0L
        return tracks.maxOf { track ->
            track.layers.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
        }
    }
}

@Serializable
data class Track(
    val id: String = "",
    val name: String = "Track",
    val layers: List<Layer> = emptyList(),
    val visible: Boolean = true,
    val locked: Boolean = false,
    val heightDp: Int = 60
)

@Serializable
sealed class Layer {
    abstract val id: String
    abstract val name: String
    abstract val trackIndex: Int
    abstract val startMs: Long
    abstract val durationMs: Long
    abstract val visible: Boolean
    abstract val locked: Boolean
    abstract val sourceUri: String
}

@Serializable
data class VideoLayer(
    override val id: String = "",
    override val name: String = "Video",
    override val trackIndex: Int = 0,
    override val startMs: Long = 0L,
    override val durationMs: Long = 0L,
    override val visible: Boolean = true,
    override val locked: Boolean = false,
    override val sourceUri: String = "",
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val originalFps: Int = 30,
    val proxyPath: String? = null
) : Layer()

@Serializable
data class ImageLayer(
    override val id: String = "",
    override val name: String = "Image",
    override val trackIndex: Int = 0,
    override val startMs: Long = 0L,
    override val durationMs: Long = 0L,
    override val visible: Boolean = true,
    override val locked: Boolean = false,
    override val sourceUri: String = "",
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f
) : Layer()

@Serializable
data class TextLayer(
    override val id: String = "",
    override val name: String = "Text",
    override val trackIndex: Int = 0,
    override val startMs: Long = 0L,
    override val durationMs: Long = 5000L,
    override val visible: Boolean = true,
    override val locked: Boolean = false,
    override val sourceUri: String = "",
    val content: String = "Text",
    val fontFamily: String = "sans-serif",
    val fontSize: Float = 48f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val opacity: Float = 1f,
    val rotation: Float = 0f
) : Layer()

@Serializable
data class ShapeLayer(
    override val id: String = "",
    override val name: String = "Shape",
    override val trackIndex: Int = 0,
    override val startMs: Long = 0L,
    override val durationMs: Long = 5000L,
    override val visible: Boolean = true,
    override val locked: Boolean = false,
    override val sourceUri: String = "",
    val shapeType: ShapeType = ShapeType.RECTANGLE,
    val fillColor: Int = 0xFF000000.toInt(),
    val strokeColor: Int = 0xFFFFFFFF.toInt(),
    val strokeWidth: Float = 0f,
    val cornerRadius: Float = 0f,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val rotation: Float = 0f,
    val opacity: Float = 1f
) : Layer()

@Serializable
enum class ShapeType {
    RECTANGLE,
    CIRCLE,
    LINE
}

/**
 * Audio layer for sound playback synchronized with timeline.
 * M4: Layer System
 */
@Serializable
data class AudioLayer(
    override val id: String = "",
    override val name: String = "Audio",
    override val trackIndex: Int = 0,
    override val startMs: Long = 0L,
    override val durationMs: Long = 5000L,
    override val visible: Boolean = true,
    override val locked: Boolean = false,
    override val sourceUri: String = "",
    val volume: Float = 1f,
    val loop: Boolean = false
) : Layer()

@Serializable
data class Marker(
    val id: String = "",
    val timestampMs: Long = 0L,
    val label: String = "",
    val color: Int = 0xFFFF0000.toInt()
)

@Serializable
data class Clip(
    val id: String = "",
    val layerId: String = "",
    val sourceUri: String = "",
    val startMs: Long = 0L,
    val durationMs: Long = 0L,
    val inPointMs: Long = 0L,
    val outPointMs: Long = 0L
)
