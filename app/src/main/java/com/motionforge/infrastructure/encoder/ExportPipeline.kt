package com.motionforge.infrastructure.encoder

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Environment
import android.view.Surface
import com.motionforge.domain.model.ExportSettings
import com.motionforge.domain.model.ExportState
import com.motionforge.domain.model.Layer
import com.motionforge.domain.model.Project
import com.motionforge.domain.model.Track
import com.motionforge.domain.model.VideoLayer
import com.motionforge.domain.model.ImageLayer
import com.motionforge.domain.model.TextLayer
import com.motionforge.domain.model.ShapeLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger

/**
 * Export Pipeline: GPU Renderer → MediaCodec Encoder → MediaMuxer → MP4 File.
 * M6: Hardware Export
 *
 * Reads the Project, renders each frame via GpuRenderer to the MediaCodec
 * input surface, encodes to H.264/HEVC, and writes via MediaMuxer.
 */
class ExportPipeline(
    private val context: Context,
    private val settings: ExportSettings,
    private val project: Project,
    private val gpuRenderer: com.motionforge.core_engine.gpu.GpuRenderer
) {
    private val logger = Logger.getLogger(ExportPipeline::class.java.name)

    private var encoder: MediaCodecEncoder? = null
    private var muxer: MediaMuxerWrapper? = null

    private val cancelled = AtomicBoolean(false)

    private var outputFile: File? = null
    private var startTimeNanos = 0L
    private var totalFrames = 0

    /**
     * Execute the full export pipeline.
     * Runs on Dispatchers.IO. Emits ExportState updates via the callback.
     */
    suspend fun execute(
        onState: (ExportState) -> Unit
    ) = withContext(Dispatchers.IO) {
        logger.info("Starting export: ${settings.displayName}")
        startTimeNanos = System.nanoTime()

        try {
            // 1. Prepare output file
            outputFile = createOutputFile()
            logger.info("Output file: ${outputFile!!.absolutePath}")

            // 2. Calculate total frames
            val durationMs = project.durationMs()
            val fps = settings.frameRate.fps
            totalFrames = ((durationMs / 1000.0) * fps).toInt().coerceAtLeast(1)
            logger.info("Export: $totalFrames frames, duration=${durationMs}ms, fps=$fps")

            // 3. Start encoder
            encoder = MediaCodecEncoder(settings)
            val encoderResult = encoder!!.start()
            if (encoderResult.isFailure) {
                val ex = encoderResult.exceptionOrNull()
                onState(ExportState.Error(
                    message = ex?.message ?: "Encoder init failed",
                    code = ExportState.ErrorCode.CODEC_INIT_FAILED
                ))
                return@withContext
            }

            // 4. Start muxer
            muxer = MediaMuxerWrapper(outputFile!!, settings)
            muxer!!.setVideoTrackFormat(getVideoTrackFormat())
            val muxerResult = muxer!!.start()
            if (muxerResult.isFailure) {
                encoder!!.release()
                val ex = muxerResult.exceptionOrNull()
                onState(ExportState.Error(
                    message = ex?.message ?: "Muxer start failed",
                    code = ExportState.ErrorCode.MUXER_START_FAILED
                ))
                return@withContext
            }

            // 5. Get encoder input surface
            val inputSurface: Surface
            try {
                inputSurface = encoder!!.getInputSurface()
            } catch (e: Exception) {
                encoder!!.release()
                muxer!!.release()
                muxer!!.deletePartialFile()
                onState(ExportState.Error(
                    message = "Failed to get encoder input surface: ${e.message}",
                    code = ExportState.ErrorCode.SURFACE_CREATION_FAILED
                ))
                return@withContext
            }

            // 6. Render each frame
            val frameIntervalUs = 1_000_000L / fps
            var frameIndex = 0
            var lastStateUpdateTime = System.currentTimeMillis()

            while (frameIndex < totalFrames && isActive && !cancelled.get()) {
                val presentationTimeUs = frameIndex * frameIntervalUs
                val timestampMs = (presentationTimeUs / 1_000).toLong()

                // Get layers active at this timestamp (Z-order from bottom track to top)
                val layers = getLayersAtTimestamp(timestampMs)

                // Render frame to encoder surface
                try {
                    gpuRenderer.renderFrameToSurface(layers, timestampMs, inputSurface)
                } catch (e: Exception) {
                    logger.warning("Frame render error at frame $frameIndex: ${e.message}")
                }

                // Drain encoder and write to muxer
                encoder!!.drainEncoder(dequeueTimeoutUs = 10_000)
                for (encoded in encoder!!.drainAllBuffered()) {
                    muxer!!.writeVideoSample(
                        data = encoded.data,
                        size = encoded.size,
                        presentationTimeUs = encoded.presentationTimeUs,
                        isKeyFrame = encoded.isKeyFrame
                    )
                }

                // Emit progress update every 500ms
                val now = System.currentTimeMillis()
                if (now - lastStateUpdateTime >= 500) {
                    val elapsedMs = (System.nanoTime() - startTimeNanos) / 1_000_000
                    val progress = frameIndex.toFloat() / totalFrames.toFloat()
                    val etaMs = if (frameIndex > 0) {
                        (elapsedMs / frameIndex) * (totalFrames - frameIndex)
                    } else 0L
                    val currentFps = if (elapsedMs > 0) {
                        frameIndex.toFloat() / (elapsedMs / 1_000f)
                    } else 0f
                    val estTotalBytes = (settings.estimatedBytesPerSecond * (durationMs / 1_000)).toLong()

                    onState(ExportState.InProgress(
                        progress = progress,
                        currentFrame = frameIndex,
                        totalFrames = totalFrames,
                        elapsedMs = elapsedMs,
                        etaMs = etaMs,
                        currentFps = currentFps,
                        currentFileSizeBytes = muxer!!.getFileSizeBytes(),
                        estimatedTotalBytes = estTotalBytes
                    ))
                    lastStateUpdateTime = now
                }

                frameIndex++
            }

            // 7. Signal end of input and drain remaining encoded frames
            if (!cancelled.get()) {
                encoder!!.signalEndOfInput()
                var moreOutput = true
                while (moreOutput) {
                    moreOutput = encoder!!.drainEncoder(dequeueTimeoutUs = 5_000_000)
                    for (encoded in encoder!!.drainAllBuffered()) {
                        muxer!!.writeVideoSample(
                            data = encoded.data,
                            size = encoded.size,
                            presentationTimeUs = encoded.presentationTimeUs,
                            isKeyFrame = encoded.isKeyFrame
                        )
                    }
                }

                muxer!!.stop()
                encoder!!.stop()

                val totalDurationMs = (System.nanoTime() - startTimeNanos) / 1_000_000
                val avgFps = if (totalDurationMs > 0) {
                    totalFrames.toFloat() / (totalDurationMs / 1_000f)
                } else 0f

                logger.info("Export complete: $totalFrames frames in ${totalDurationMs}ms (avg ${avgFps}fps)")

                onState(ExportState.Success(
                    filePath = outputFile!!.absolutePath,
                    fileSizeBytes = outputFile!!.length(),
                    durationMs = totalDurationMs,
                    totalFrames = totalFrames,
                    averageFps = avgFps
                ))
            } else {
                // Cancelled — clean up
                logger.info("Export cancelled at frame $frameIndex/$totalFrames")
                encoder!!.release()
                muxer!!.release()
                muxer!!.deletePartialFile()
                onState(ExportState.Cancelled(outputFile?.absolutePath))
            }

        } catch (e: OutOfMemoryError) {
            logger.severe("Out of memory during export: ${e.message}")
            muxer?.deletePartialFile()
            onState(ExportState.Error(
                message = "Out of memory: try reducing resolution",
                code = ExportState.ErrorCode.OUT_OF_MEMORY
            ))
        } catch (e: Exception) {
            logger.severe("Export pipeline error: ${e.message}")
            muxer?.deletePartialFile()
            onState(ExportState.Error(
                message = e.message ?: "Unknown export error",
                code = ExportState.ErrorCode.UNKNOWN
            ))
        } finally {
            encoder?.release()
            muxer?.release()
        }
    }

    /**
     * Cancel the export in progress. Safe to call from any thread.
     */
    fun cancel() {
        logger.info("Export cancel requested")
        cancelled.set(true)
    }

    val isCancelled: Boolean get() = cancelled.get()

    private fun createOutputFile(): File {
        val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val appDir = File(moviesDir, "MotionForge")
        if (!appDir.exists()) appDir.mkdirs()

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9]"), "_")
        return File(appDir, "${safeName}_$timestamp.mp4")
    }

    private fun getVideoTrackFormat(): MediaFormat {
        return MediaFormat.createVideoFormat(
            settings.codec.mimeType,
            settings.resolution.width,
            settings.resolution.height
        ).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            val bitrate = if (settings.bitrate == ExportSettings.Bitrate.AUTO) {
                ExportSettings.Bitrate.forResolution(settings.resolution, settings.frameRate).bps
            } else settings.bitrate.bps
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, settings.frameRate.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
    }

    /**
     * Returns layers active at the given timestamp, in Z-order (bottom to top).
     * Iterates tracks bottom-up so top tracks render last (on top).
     */
    private fun getLayersAtTimestamp(timestampMs: Long): List<Layer> {
        val active = mutableListOf<Layer>()
        for (track in project.tracks) {
            if (!track.visible) continue
            for (layer in track.layers) {
                if (!layer.visible) continue
                if (layer.startMs <= timestampMs && layer.startMs + layer.durationMs > timestampMs) {
                    active.add(layer)
                }
            }
        }
        return active
    }
}
