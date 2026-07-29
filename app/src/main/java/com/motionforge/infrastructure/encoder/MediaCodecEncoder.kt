package com.motionforge.infrastructure.encoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import android.view.Surface
import com.motionforge.domain.model.ExportSettings
import com.motionforge.domain.model.ExportState
import java.nio.ByteBuffer
import java.util.LinkedList
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.BlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger

/**
 * Hardware H.264/HEVC encoder using Android MediaCodec.
 * M6: Hardware Export
 *
 * Uses an InputSurface to receive frames from the GPU renderer,
 * and drains encoded output buffers asynchronously.
 */
class MediaCodecEncoder(
    private val settings: ExportSettings
) {
    private val logger = Logger.getLogger(MediaCodecEncoder::class.java.name)

    private var encoder: MediaCodec? = null
    private var inputSurface: Surface? = null

    private var outputBuffers: Array<ByteBuffer>? = null
    private val bufferInfo = MediaCodec.BufferInfo()

    private var outputThread: Thread? = null
    private val running = AtomicBoolean(false)

    // Queue of encoded output buffers waiting to be consumed
    private val outputQueue: BlockingQueue<EncodedBuffer> = ArrayBlockingQueue(30)

    // Track encoded frame count
    private var frameCount = 0

    val isRunning: Boolean get() = running.get()

    /**
     * Returns the input Surface for the GPU renderer to draw into.
     * @throws IllegalStateException if encoder is not started
     */
    fun getInputSurface(): Surface {
        return inputSurface ?: throw IllegalStateException(
            "Encoder not started. Call start() first."
        )
    }

    /**
     * Must be called on a single thread (typically the export coroutine).
     * Drains all available output buffers into the outputQueue.
     * Returns false when the encoder signals EOS (end of stream).
     */
    fun drainEncoder(dequeueTimeoutUs: Long = 10_000): Boolean {
        val codec = encoder ?: return false
        while (true) {
            val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, dequeueTimeoutUs)
            when {
                outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    break // No output available yet
                }
                outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    logger.info("Encoder output format changed: ${codec.outputFormat}")
                }
                outputBufferIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outputBufferIndex)
                    if (encodedData != null && bufferInfo.size > 0) {
                        val flags = bufferInfo.flags
                        val isKey = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                        val encoded = EncodedBuffer(
                            data = ByteBuffer.allocate(encodedData.remaining()).apply {
                                put(encodedData)
                                rewind()
                            },
                            presentationTimeUs = bufferInfo.presentationTimeUs,
                            isKeyFrame = isKey,
                            size = bufferInfo.size
                        )
                        outputQueue.offer(encoded)
                        frameCount++
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        logger.info("Encoder EOS received after $frameCount frames")
                        return false // EOS
                    }
                }
            }
        }
        return true // More output may be available
    }

    /**
     * Returns the next encoded buffer, blocking up to timeoutMs.
     * Returns null if timeout expires.
     */
    fun getEncodedBuffer(timeoutMs: Long = 100): EncodedBuffer? {
        return try {
            outputQueue.poll(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            logger.warning("Interrupted while waiting for encoded buffer")
            null
        }
    }

    /**
     * Returns all currently queued encoded buffers without blocking.
     */
    fun drainAllBuffered(): List<EncodedBuffer> {
        val results = mutableListOf<EncodedBuffer>()
        outputQueue.drainTo(results)
        return results
    }

    /** Start the encoder and create the input surface. */
    fun start(): Result<Unit> {
        return try {
            val format = createMediaFormat()
            logger.info("Creating encoder: ${settings.codec.mimeType} " +
                "${settings.resolution.width}x${settings.resolution.height} " +
                "@${settings.frameRate.fps}fps, bitrate=${settings.bitrate.bps}")

            encoder = MediaCodec.createEncoderByType(settings.codec.mimeType).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = createInputSurface()
                start()
            }

            running.set(true)
            logger.info("Encoder started successfully")
            Result.success(Unit)
        } catch (e: Exception) {
            logger.severe("Failed to start encoder: ${e.message}")
            cleanup()
            val code = when {
                e.message?.contains("not supported", ignoreCase = true) == true ->
                    ExportState.ErrorCode.CODEC_INIT_FAILED
                e.message?.contains("surface", ignoreCase = true) == true ->
                    ExportState.ErrorCode.SURFACE_CREATION_FAILED
                else -> ExportState.ErrorCode.CODEC_INIT_FAILED
            }
            Result.failure(EncoderException("Encoder init failed: ${e.message}", code))
        }
    }

    private fun createMediaFormat(): MediaFormat {
        val mime = settings.codec.mimeType
        val width = settings.resolution.width
        val height = settings.resolution.height
        val fps = settings.frameRate.fps

        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)

            // Bitrate: use specified or AUTO
            val bitrate = if (settings.bitrate == ExportSettings.Bitrate.AUTO) {
                ExportSettings.Bitrate.forResolution(settings.resolution, settings.frameRate).bps
            } else {
                settings.bitrate.bps
            }
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)

            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) // 1 second between keyframes

            // H.264 specific
            if (settings.codec == ExportSettings.VideoCodec.H264) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel41)
            }

            // HEVC specific
            if (settings.codec == ExportSettings.VideoCodec.HEVC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain)
                setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.HEVCMainTierLevel31)
            }
        }
        return format
    }

    /**
     * Signal end of input and drain remaining output.
     * After signalEndOfInput(), drainEncoder() must be called until it returns false.
     */
    fun signalEndOfInput() {
        try {
            encoder?.signalEndOfInputStream()
            logger.info("End of input signalled to encoder")
        } catch (e: Exception) {
            logger.warning("signalEndOfInputStream failed: ${e.message}")
        }
    }

    /** Stop and release all resources. */
    fun stop() {
        running.set(false)
        try {
            encoder?.stop()
            logger.info("Encoder stopped")
        } catch (e: Exception) {
            logger.warning("Error stopping encoder: ${e.message}")
        }
    }

    fun release() {
        stop()
        cleanup()
    }

    private fun cleanup() {
        try {
            encoder?.release()
        } catch (e: Exception) {
            logger.warning("Error releasing encoder: ${e.message}")
        }
        encoder = null
        inputSurface = null
        outputBuffers = null
        outputQueue.clear()
    }

    val frameCountEncoded: Int get() = frameCount

    /** Wrapper for encoded output buffer data. */
    data class EncodedBuffer(
        val data: ByteBuffer,
        val presentationTimeUs: Long,
        val isKeyFrame: Boolean,
        val size: Int
    )

    /** Encoder-specific exceptions with error codes. */
    class EncoderException(
        message: String,
        val errorCode: ExportState.ErrorCode
    ) : Exception(message)
}
