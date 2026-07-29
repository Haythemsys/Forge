package com.motionforge.infrastructure.mediacodec

import android.media.*
import android.os.Build
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.nio.ByteBuffer

/**
 * Hardware-accelerated video encoder using MediaCodec + MediaMuxer.
 * Encodes frames rendered to a Surface and muxes them into an MP4 file.
 * M6: Hardware Export
 */
class HardwareEncoder {

    companion object {
        private const val TIMEOUT_US = 10_000L // 10ms
        private const val I_FRAME_INTERVAL = 1 // 1 second between I-frames
    }

    private var encoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var inputSurface: Surface? = null
    private var videoTrackIndex = -1
    private var muxerStarted = false
    private var totalBytesWritten = 0L

    private val _isEncoding = MutableStateFlow(false)
    val isEncoding: StateFlow<Boolean> = _isEncoding

    /**
     * Initialize encoder with the given configuration.
     * @param outputFile File to write the encoded MP4 to
     * @param width Output video width
     * @param height Output video height
     * @param fps Output frames per second
     * @param bitRate Video bitrate in bits per second
     * @param codec MIME type (video/avc for H.264, video/hevc for H.265)
     */
    fun initialize(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        bitRate: Int,
        codecMime: String = "video/avc"
    ): Result<Surface> {
        Timber.d("HardwareEncoder: initializing — ${width}x${height}@${fps}, bitrate=${bitRate}, codec=$codecMime")

        try {
            // Create MediaFormat
            val format = MediaFormat.createVideoFormat(codecMime, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
                // Prefer hardware acceleration
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setInteger(MediaFormat.KEY_PRIORITY, 0) // Real-time priority
                }
            }

            // Create encoder
            encoder = MediaCodec.createEncoderByType(codecMime).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = createInputSurface()
            }

            // Create muxer
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoTrackIndex = -1
            muxerStarted = false
            totalBytesWritten = 0L

            _isEncoding.value = true
            Timber.i("HardwareEncoder: initialized successfully")
            return Result.success(inputSurface!!)
        } catch (e: Exception) {
            Timber.e(e, "HardwareEncoder: initialization failed")
            shutdown()
            return Result.failure(e)
        }
    }

    /**
     * Start the encoder. Must be called after initialize and before feedFrame.
     */
    fun start() {
        encoder?.start()
        Timber.d("HardwareEncoder: started")
    }

    /**
     * Feed raw bytes to encoder (for audio or when not using Surface).
     * Not used when encoding from rendered frames.
     */
    fun feedInputBuffer(data: ByteBuffer, isKeyFrame: Boolean, presentationTimeUs: Long) {
        // For Surface-based encoding, frames are submitted to the Surface
        // This method exists for completeness
    }

    /**
     * Advance encoder — drain output buffers and write to muxer.
     * Call this after submitting frames via the input Surface.
     */
    fun advance(): Result<Int> {
        val enc = encoder ?: return Result.failure(Exception("Encoder not initialized"))
        var frameCount = 0

        try {
            // Drain output buffers
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                val outputBufferId = enc.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outputBufferId == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                    outputBufferId == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (muxerStarted) {
                            Timber.w("HardwareEncoder: format changed twice")
                        }
                        val newFormat = enc.outputFormat
                        Timber.d("HardwareEncoder: output format changed — $newFormat")
                        videoTrackIndex = muxer?.addTrack(newFormat) ?: -1
                        muxer?.start()
                        muxerStarted = true
                    }
                    outputBufferId >= 0 -> {
                        val outputBuffer = enc.getOutputBuffer(outputBufferId)
                        if (outputBuffer != null && muxerStarted) {
                            if (bufferInfo.size > 0) {
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                muxer?.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                                totalBytesWritten += bufferInfo.size
                                frameCount++
                            }
                        }
                        enc.releaseOutputBuffer(outputBufferId, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            Timber.d("HardwareEncoder: end of stream reached")
                            break
                        }
                    }
                }
            }
            return Result.success(frameCount)
        } catch (e: Exception) {
            Timber.e(e, "HardwareEncoder: advance() failed")
            return Result.failure(e)
        }
    }

    /**
     * Signal end of input and drain remaining output.
     */
    fun signalEndOfInputStream(): Result<Int> {
        Timber.d("HardwareEncoder: signaling end of stream")
        encoder?.signalEndOfInputStream()
        // Drain remaining
        var totalFrames = 0
        val bufferInfo = MediaCodec.BufferInfo()
        while (true) {
            val outputBufferId = encoder!!.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            if (outputBufferId >= 0) {
                val outputBuffer = encoder!!.getOutputBuffer(outputBufferId)
                if (outputBuffer != null && muxerStarted && bufferInfo.size > 0) {
                    muxer?.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                    totalFrames++
                }
                encoder!!.releaseOutputBuffer(outputBufferId, false)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    break
                }
            } else if (outputBufferId == MediaCodec.INFO_TRY_AGAIN_LATER) {
                break
            }
        }
        return Result.success(totalFrames)
    }

    /**
     * Shutdown encoder and muxer. Must be called when done.
     */
    fun shutdown() {
        Timber.d("HardwareEncoder: shutting down")

        try {
            encoder?.stop()
        } catch (e: Exception) {
            Timber.w("HardwareEncoder: error stopping encoder: ${e.message}")
        }

        try {
            if (muxerStarted) {
                muxer?.stop()
                muxerStarted = false
            }
        } catch (e: Exception) {
            Timber.w("HardwareEncoder: error stopping muxer: ${e.message}")
        }

        encoder?.release()
        encoder = null

        try {
            muxer?.release()
        } catch (e: Exception) {
            Timber.w("HardwareEncoder: error releasing muxer: ${e.message}")
        }
        muxer = null

        inputSurface?.release()
        inputSurface = null

        _isEncoding.value = false
        Timber.i("HardwareEncoder: shutdown complete — wrote ${totalBytesWritten} bytes")
    }

    fun getOutputSurface(): Surface? = inputSurface
}
