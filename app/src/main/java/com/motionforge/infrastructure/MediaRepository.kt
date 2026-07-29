package com.motionforge.infrastructure

import android.content.Context
import com.motionforge.domain.repository.IMediaRepository
import com.motionforge.domain.repository.MediaInfo
import com.motionforge.domain.repository.MediaMetadata
import com.motionforge.infrastructure.ffmpeg.FFmpegWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Implementation of IMediaRepository.
 * M1: Proxy Pipeline
 */
class MediaRepository(
    private val context: Context,
    private val ffmpegWrapper: FFmpegWrapper
) : IMediaRepository {

    private val logger = Logger.getLogger(javaClass.name)

    private val proxyDir: File by lazy {
        File(context.cacheDir, "proxy").also { it.mkdirs() }
    }

    private val _activeProxyJobs = MutableStateFlow(0)
    val activeProxyJobs: StateFlow<Int> = _activeProxyJobs

    override suspend fun importMedia(uri: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        logger.log(Level.INFO, "MediaRepository: importing $uri")

        // Check if already imported (has proxy)
        val existingProxy = getProxyPath(uri)
        if (existingProxy != null) {
            logger.log(Level.INFO, "MediaRepository: already imported, proxy=$existingProxy")
        }

        // Generate proxy if needed
        val needsProxy = needsProxy(uri)
        if (needsProxy) {
            _activeProxyJobs.value++
            try {
                val proxyResult = ffmpegWrapper.generateProxy(uri, proxyDir)
                if (proxyResult.isFailure) {
                    logger.log(Level.WARNING, "MediaRepository: proxy generation failed, using original")
                }
            } finally {
                _activeProxyJobs.value--
            }
        }

        // Get metadata
        val infoResult = ffmpegWrapper.getMediaInfo(uri)
        if (infoResult.isFailure) {
            return@withContext Result.failure(
                infoResult.exceptionOrNull() ?: Exception("Unknown")
            )
        }

        val info = infoResult.getOrThrow()
        Result.success(
            MediaInfo(
                sourceUri = uri,
                proxyPath = getProxyPath(uri),
                metadata = MediaMetadata(
                    uri = uri,
                    width = info.width,
                    height = info.height,
                    durationMs = info.durationMs,
                    fps = info.fps,
                    codec = info.codec,
                    hasAudio = info.hasAudio
                )
            )
        )
    }

    override suspend fun getProxyPath(sourceUri: String): String? = withContext(Dispatchers.IO) {
        val hash = sourceUri.hashCode().toString(16)
        val proxyFile = File(proxyDir, "proxy_${hash}.mp4")
        if (proxyFile.exists()) proxyFile.absolutePath else null
    }

    override suspend fun invalidateProxy(sourceUri: String): Result<String> = withContext(Dispatchers.IO) {
        val hash = sourceUri.hashCode().toString(16)
        val proxyFile = File(proxyDir, "proxy_${hash}.mp4")
        if (proxyFile.exists()) {
            val deleted = proxyFile.delete()
            logger.log(Level.INFO, "MediaRepository: proxy invalidated — deleted=$deleted")
        }
        // Regenerate
        importMedia(sourceUri).map { it.proxyPath ?: "" }
    }

    override suspend fun getMediaMetadata(uri: String): Result<MediaMetadata> = withContext(Dispatchers.IO) {
        ffmpegWrapper.getMediaInfo(uri).map { info ->
            MediaMetadata(
                uri = uri,
                width = info.width,
                height = info.height,
                durationMs = info.durationMs,
                fps = info.fps,
                codec = info.codec,
                hasAudio = info.hasAudio
            )
        }
    }

    override suspend fun clearProxies(projectId: String) = withContext(Dispatchers.IO) {
        // Delete all proxies (they're shared, so this is a best-effort cleanup)
        proxyDir.listFiles()?.forEach { it.delete() }
        logger.log(Level.INFO, "MediaRepository: proxies cleared for project $projectId")
    }

    /**
     * Determine if a media file needs proxy generation.
     * Files > 720p or > 30fps need proxies.
     */
    private suspend fun needsProxy(uri: String): Boolean {
        val info = ffmpegWrapper.getMediaInfo(uri).getOrNull() ?: return false
        val isHighRes = info.width > 1280 || info.height > 720
        val isHighFps = info.fps > 60
        return isHighRes || isHighFps
    }
}
