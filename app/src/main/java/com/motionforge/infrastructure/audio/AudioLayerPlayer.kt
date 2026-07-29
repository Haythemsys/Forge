package com.motionforge.infrastructure.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.motionforge.domain.model.AudioLayer
import kotlinx.coroutines.*
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.min

/**
 * Audio layer player using Android AudioTrack.
 * M4: Layer System
 */
class AudioLayerPlayer(
    private val scope: CoroutineScope
) {
    companion object {
        private val logger = Logger.getLogger(AudioLayerPlayer::class.java.name)
        private const val SAMPLE_RATE = 44100
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private val activeTracks = mutableMapOf<String, AudioTrackState>()
    private val scopeJob = SupervisorJob()

    data class AudioTrackState(
        val layer: AudioLayer,
        var audioTrack: AudioTrack?,
        var playbackJob: Job?,
        var isPlaying: Boolean = false,
        var currentPositionMs: Long = 0L
    )

    /**
     * Start playing an audio layer from the given start time.
     */
    fun play(layer: AudioLayer, startTimeMs: Long, durationMs: Long) {
        stop(layer.id)

        if (layer.sourceUri.isBlank()) {
            logger.log(Level.WARNING, "AudioLayerPlayer: no source URI for layer ${layer.id}")
            return
        }

        val file = File(layer.sourceUri)
        if (!file.exists()) {
            logger.log(Level.WARNING, "AudioLayerPlayer: audio file not found: ${layer.sourceUri}")
            return
        }

        val bufferSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AUDIO_FORMAT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(CHANNEL_CONFIG)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val state = AudioTrackState(
            layer = layer,
            audioTrack = audioTrack,
            playbackJob = null,
            isPlaying = true,
            currentPositionMs = startTimeMs
        )
        activeTracks[layer.id] = state

        audioTrack.setVolume(layer.volume.coerceIn(0f, 1f))
        audioTrack.play()

        val job = scope.launch(Dispatchers.IO + scopeJob) {
            try {
                FileInputStream(file).use { fis ->
                    // Skip to start position (approximate)
                    val skipBytes = (startTimeMs * SAMPLE_RATE * 2 / 1000).toLong()
                    fis.skip(min(skipBytes, fis.available().toLong()))

                    val buffer = ByteArray(bufferSize)
                    var bytesRead: Int
                    val startNs = System.nanoTime()
                    val startPositionNs = startTimeMs * 1_000_000L

                    while (isActive && state.isPlaying) {
                        bytesRead = fis.read(buffer)
                        if (bytesRead == -1) {
                            if (layer.loop) {
                                fis.channel.position(0)
                                bytesRead = fis.read(buffer)
                                if (bytesRead == -1) break
                            } else {
                                break
                            }
                        }

                        state.currentPositionMs = startTimeMs +
                            ((System.nanoTime() - startNs) / 1_000_000L)

                        audioTrack.write(buffer, 0, bytesRead)

                        // Check if we've exceeded duration
                        if (!layer.loop && state.currentPositionMs >= startTimeMs + durationMs) {
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                logger.log(Level.SEVERE, "AudioLayerPlayer: playback error for layer ${layer.id}", e)
            } finally {
                withContext(Dispatchers.Main) {
                    audioTrack.stop()
                    audioTrack.release()
                    state.isPlaying = false
                    activeTracks.remove(layer.id)
                }
            }
        }

        state.playbackJob = job
        logger.log(Level.INFO, "AudioLayerPlayer: started playback for layer ${layer.id} at ${startTimeMs}ms")
    }

    /**
     * Pause a specific audio layer.
     */
    fun pause(layerId: String) {
        activeTracks[layerId]?.let { state ->
            state.isPlaying = false
            state.playbackJob?.cancel()
            state.audioTrack?.pause()
            logger.log(Level.INFO, "AudioLayerPlayer: paused layer $layerId")
        }
    }

    /**
     * Stop a specific audio layer.
     */
    fun stop(layerId: String) {
        activeTracks[layerId]?.let { state ->
            state.isPlaying = false
            state.playbackJob?.cancel()
            try {
                state.audioTrack?.stop()
                state.audioTrack?.release()
            } catch (e: Exception) {
                logger.log(Level.WARNING, "AudioLayerPlayer: error stopping track $layerId", e)
            }
            activeTracks.remove(layerId)
            logger.log(Level.INFO, "AudioLayerPlayer: stopped layer $layerId")
        }
    }

    /**
     * Stop all audio layers.
     */
    fun stopAll() {
        activeTracks.keys.toList().forEach { stop(it) }
    }

    /**
     * Update volume for a playing audio layer.
     */
    fun setVolume(layerId: String, volume: Float) {
        activeTracks[layerId]?.audioTrack?.setVolume(volume.coerceIn(0f, 1f))
    }

    /**
     * Check if a specific layer is currently playing.
     */
    fun isPlaying(layerId: String): Boolean {
        return activeTracks[layerId]?.isPlaying == true
    }

    /**
     * Get current playback position in ms for a layer.
     */
    fun getCurrentPosition(layerId: String): Long {
        return activeTracks[layerId]?.currentPositionMs ?: 0L
    }

    /**
     * Release all resources.
     */
    fun release() {
        stopAll()
        scopeJob.cancel()
        logger.log(Level.INFO, "AudioLayerPlayer: released all resources")
    }
}
