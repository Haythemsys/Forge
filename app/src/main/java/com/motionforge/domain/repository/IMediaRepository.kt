package com.motionforge.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for media asset operations.
 * Handles media import, proxy generation, and caching.
 */
interface IMediaRepository {
    /**
     * Import a media file and generate its proxy if needed.
     * Returns the proxy path for editing.
     */
    suspend fun importMedia(uri: String): Result<MediaInfo>

    /**
     * Get the proxy path for a given source URI.
     * Returns null if no proxy exists.
     */
    suspend fun getProxyPath(sourceUri: String): String?

    /**
     * Invalidate and regenerate proxy for a source file.
     */
    suspend fun invalidateProxy(sourceUri: String): Result<String>

    /**
     * Extract video metadata from a source file.
     */
    suspend fun getMediaMetadata(uri: String): Result<MediaMetadata>

    /**
     * Delete all proxies for a project.
     */
    suspend fun clearProxies(projectId: String)
}

data class MediaInfo(
    val sourceUri: String,
    val proxyPath: String?,
    val metadata: MediaMetadata
)

data class MediaMetadata(
    val uri: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val fps: Float,
    val codec: String,
    val hasAudio: Boolean
)
