package com.motionforge.domain.model

import kotlinx.serialization.Serializable

/**
 * Video export settings for MotionForge.
 * M6: Hardware Export
 */
@Serializable
data class ExportSettings(
    val resolution: Resolution = Resolution.FHD_1080P,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val codec: VideoCodec = VideoCodec.H264,
    val bitrate: Bitrate = Bitrate.MEDIUM,
    val includeAudio: Boolean = true
) {
    enum class Resolution(val width: Int, val height: Int, val label: String) {
        HD_720P(1280, 720, "720p"),
        FHD_1080P(1920, 1080, "1080p"),
        UHD_4K(3840, 2160, "4K");

        val pixelCount: Int get() = width * height
    }

    enum class FrameRate(val fps: Int, val label: String) {
        FPS_30(30, "30 fps"),
        FPS_60(60, "60 fps")
    }

    enum class VideoCodec(val mimeType: String, val label: String, val isHardwareAccelerated: Boolean = true) {
        H264("video/avc", "H.264 (AVC)"),
        HEVC("video/hevc", "HEVC (H.265)")
    }

    enum class Bitrate(val bps: Int, val label: String) {
        LOW(5_000_000, "Low (5 Mbps)"),
        MEDIUM(10_000_000, "Medium (10 Mbps)"),
        HIGH(20_000_000, "High (20 Mbps)"),
        AUTO(0, "Auto");

        companion object {
            fun forResolution(resolution: Resolution, frameRate: FrameRate): Bitrate {
                val pixels = resolution.pixelCount * frameRate.fps
                return when {
                    pixels >= 3840 * 2160 * 60 -> HIGH
                    pixels >= 1920 * 1080 * 60 -> MEDIUM
                    pixels >= 1920 * 1080 * 30 -> LOW
                    else -> MEDIUM
                }
            }
        }
    }

    /** Estimated output file size in bytes per second of video */
    val estimatedBytesPerSecond: Long
        get() {
            val bps = bitrate.bps
            val base = when (codec) {
                VideoCodec.H264 -> bps * 1.0
                VideoCodec.HEVC -> bps * 0.6 // HEVC is ~40% smaller at same quality
            }
            return (base / 8).toLong()
        }

    val displayName: String
        get() = "${resolution.label} ${frameRate.label} ${codec.label}"
}
