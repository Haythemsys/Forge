package com.motionforge.domain.usecase

import com.motionforge.domain.model.*
import java.util.logging.Level
import java.util.logging.Logger
import java.util.UUID

/**
 * Use case: Move (drag) a clip to a new position on the same track or to a different track.
 * M3: Timeline Engine
 */
class ClipDragUseCase {
    companion object {
        private val logger = Logger.getLogger(ClipDragUseCase::class.java.name)
    }

    /**
     * Move a clip to a new start position and/or a new track.
     * @param project Current project
     * @param clipId ID of the clip to move
     * @param toTrackIndex Target track index
     * @param toStartMs New start time in milliseconds
     * @return Updated project
     */
    operator fun invoke(
        project: Project,
        clipId: String,
        toTrackIndex: Int,
        toStartMs: Long
    ): Project {
        logger.log(Level.INFO, "ClipDragUseCase: clip=$clipId to track=$toTrackIndex at ${toStartMs}ms")

        // Find the clip
        var foundLayer: Layer? = null
        var sourceTrackIndex = -1
        for ((idx, track) in project.tracks.withIndex()) {
            val layer = track.layers.find { it.id == clipId }
            if (layer != null) {
                foundLayer = layer
                sourceTrackIndex = idx
                break
            }
        }

        if (foundLayer == null || sourceTrackIndex < 0) {
            logger.log(Level.WARNING, "ClipDragUseCase: clip $clipId not found")
            return project
        }

        val toStartMsSafe = toStartMs.coerceAtLeast(0)
        val updatedLayer = when (foundLayer) {
            is VideoLayer -> foundLayer.copy(startMs = toStartMsSafe, trackIndex = toTrackIndex)
            is ImageLayer -> foundLayer.copy(startMs = toStartMsSafe, trackIndex = toTrackIndex)
            is TextLayer -> foundLayer.copy(startMs = toStartMsSafe, trackIndex = toTrackIndex)
            is ShapeLayer -> foundLayer.copy(startMs = toStartMsSafe, trackIndex = toTrackIndex)
            is AudioLayer -> foundLayer.copy(startMs = toStartMsSafe, trackIndex = toTrackIndex)
        }

        val updatedTracks = project.tracks.mapIndexed { idx, track ->
            when {
                idx == sourceTrackIndex && idx == toTrackIndex -> {
                    // Same track: update layer position
                    track.copy(layers = track.layers.map {
                        if (it.id == clipId) updatedLayer else it
                    })
                }
                idx == sourceTrackIndex -> {
                    // Source track: remove layer
                    track.copy(layers = track.layers.filter { it.id != clipId })
                }
                idx == toTrackIndex -> {
                    // Target track: add layer
                    track.copy(layers = track.layers + updatedLayer)
                }
                else -> track
            }
        }

        logger.log(Level.INFO, "ClipDragUseCase: moved clip $clipId to track $toTrackIndex at ${toStartMsSafe}ms")
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Trim a clip from its start or end (change in/out points).
 * M3: Timeline Engine
 */
class ClipTrimUseCase {
    companion object {
        private val logger = Logger.getLogger(ClipTrimUseCase::class.java.name)
    }

    enum class TrimEdge { START, END }

    data class TrimParams(
        val clipId: String,
        val edge: TrimEdge,
        val newPointMs: Long // new in-point (for START) or new out-point (for END)
    )

    operator fun invoke(project: Project, params: TrimParams): Project {
        logger.log(Level.INFO, "ClipTrimUseCase: clip=${params.clipId} edge=${params.edge} newPoint=${params.newPointMs}ms")

        val updatedTracks = project.tracks.map { track ->
            val layer = track.layers.find { it.id == params.clipId } ?: return@map track

            val (newStartMs, newDurationMs) = when (params.edge) {
                TrimEdge.START -> {
                    val delta = params.newPointMs - layer.startMs
                    val newStart = params.newPointMs.coerceAtLeast(0)
                    val newDur = (layer.durationMs - delta).coerceAtLeast(100L)
                    newStart to newDur
                }
                TrimEdge.END -> {
                    val newEnd = params.newPointMs.coerceAtLeast(layer.startMs + 100L)
                    layer.startMs to (newEnd - layer.startMs)
                }
            }

            val updatedLayer = when (layer) {
                is VideoLayer -> layer.copy(startMs = newStartMs, durationMs = newDurationMs)
                is ImageLayer -> layer.copy(startMs = newStartMs, durationMs = newDurationMs)
                is TextLayer -> layer.copy(startMs = newStartMs, durationMs = newDurationMs)
                is ShapeLayer -> layer.copy(startMs = newStartMs, durationMs = newDurationMs)
                is AudioLayer -> layer.copy(startMs = newStartMs, durationMs = newDurationMs)
            }
            track.copy(layers = track.layers.map { if (it.id == params.clipId) updatedLayer else it })
        }

        logger.log(Level.INFO, "ClipTrimUseCase: trimmed clip ${params.clipId} to start=${updatedTracks.flatMap { it.layers }.find { it.id == params.clipId }?.startMs} dur=${updatedTracks.flatMap { it.layers }.find { it.id == params.clipId }?.durationMs}")
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Split a clip at a given timestamp into two clips.
 * M3: Timeline Engine
 */
class ClipSplitUseCase {
    companion object {
        private val logger = Logger.getLogger(ClipSplitUseCase::class.java.name)
    }

    operator fun invoke(project: Project, clipId: String, splitAtMs: Long): Project {
        logger.log(Level.INFO, "ClipSplitUseCase: clip=$clipId at ${splitAtMs}ms")

        var updatedTracks: List<Track> = project.tracks
        for ((trackIdx, track) in project.tracks.withIndex()) {
            val layerIdx = track.layers.indexOfFirst { it.id == clipId }
            if (layerIdx < 0) continue

            val original = track.layers[layerIdx]

            // Split point must be within the clip
            if (splitAtMs <= original.startMs || splitAtMs >= original.startMs + original.durationMs) {
                logger.log(Level.WARNING, "ClipSplitUseCase: split point $splitAtMs outside clip bounds [${original.startMs}, ${original.startMs + original.durationMs}]")
                return project
            }

            val splitOffset = splitAtMs - original.startMs

            val leftLayer: Layer = when (original) {
                is VideoLayer -> original.copy(durationMs = splitOffset)
                is ImageLayer -> original.copy(durationMs = splitOffset)
                is TextLayer -> original.copy(durationMs = splitOffset)
                is ShapeLayer -> original.copy(durationMs = splitOffset)
                is AudioLayer -> original.copy(durationMs = splitOffset)
            }

            // Right clip: start = splitAtMs, duration = original.durationMs - splitOffset
            val rightLayer: Layer = when (original) {
                is VideoLayer -> original.copy(id = UUID.randomUUID().toString(), startMs = splitAtMs, durationMs = original.durationMs - splitOffset)
                is ImageLayer -> original.copy(id = UUID.randomUUID().toString(), startMs = splitAtMs, durationMs = original.durationMs - splitOffset)
                is TextLayer -> original.copy(id = UUID.randomUUID().toString(), startMs = splitAtMs, durationMs = original.durationMs - splitOffset)
                is ShapeLayer -> original.copy(id = UUID.randomUUID().toString(), startMs = splitAtMs, durationMs = original.durationMs - splitOffset)
                is AudioLayer -> original.copy(id = UUID.randomUUID().toString(), startMs = splitAtMs, durationMs = original.durationMs - splitOffset)
            }

            val newLayers = track.layers.toMutableList()
            newLayers[layerIdx] = leftLayer
            newLayers.add(layerIdx + 1, rightLayer)

            updatedTracks = project.tracks.toMutableList()
            updatedTracks[trackIdx] = track.copy(layers = newLayers)
            break
        }

        logger.log(Level.INFO, "ClipSplitUseCase: split clip $clipId into two at ${splitAtMs}ms")
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Resize a track (change its height).
 * M3: Timeline Engine
 */
class TrackResizeUseCase {
    companion object {
        private val logger = Logger.getLogger(TrackResizeUseCase::class.java.name)
    }

    operator fun invoke(project: Project, trackId: String, newHeightDp: Int): Project {
        logger.log(Level.INFO, "TrackResizeUseCase: track=$trackId newHeight=${newHeightDp}dp")
        val updatedTracks = project.tracks.map { track ->
            if (track.id == trackId) track.copy(heightDp = newHeightDp.coerceIn(40, 300)) else track
        }
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Add a new track to the project.
 * M3: Timeline Engine
 */
class AddTrackUseCase {
    companion object {
        private val logger = Logger.getLogger(AddTrackUseCase::class.java.name)
    }

    operator fun invoke(project: Project, name: String? = null): Project {
        val newTrackIndex = project.tracks.size
        val trackName = name ?: "Track ${newTrackIndex + 1}"
        val newTrack = Track(
            id = UUID.randomUUID().toString(),
            name = trackName,
            layers = emptyList(),
            visible = true,
            locked = false,
            heightDp = 60
        )
        logger.log(Level.INFO, "AddTrackUseCase: added track '$trackName' at index $newTrackIndex")
        return project.copy(tracks = project.tracks + newTrack)
    }
}

/**
 * Use case: Toggle track mute state.
 */
class ToggleTrackMuteUseCase {
    companion object {
        private val logger = Logger.getLogger(ToggleTrackMuteUseCase::class.java.name)
    }

    operator fun invoke(project: Project, trackId: String): Project {
        val updatedTracks = project.tracks.map { track ->
            if (track.id == trackId) track.copy(visible = !track.visible) else track
        }
        return project.copy(tracks = updatedTracks)
    }
}

/**
 * Use case: Toggle track lock state.
 */
class ToggleTrackLockUseCase {
    companion object {
        private val logger = Logger.getLogger(ToggleTrackLockUseCase::class.java.name)
    }

    operator fun invoke(project: Project, trackId: String): Project {
        val updatedTracks = project.tracks.map { track ->
            if (track.id == trackId) track.copy(locked = !track.locked) else track
        }
        return project.copy(tracks = updatedTracks)
    }
}
