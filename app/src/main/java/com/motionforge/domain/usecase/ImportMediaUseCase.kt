package com.motionforge.domain.usecase

import com.motionforge.domain.repository.IMediaRepository
import com.motionforge.domain.repository.MediaInfo
import com.motionforge.domain.repository.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Use case: Import a media file and generate proxy.
 * M1: Proxy Pipeline - Subtask 1 & 2
 */
class ImportMediaUseCase(
    private val mediaRepository: IMediaRepository
) {
    private val logger = Logger.getLogger(javaClass.name)

    /**
     * Import media from URI and return proxy path.
     * If source is > 720p, a 720p proxy is generated for smooth editing.
     *
     * @param uri Content URI of the media file
     * @return Result with MediaInfo including proxy path, or error
     */
    suspend operator fun invoke(uri: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        logger.log(Level.INFO, "ImportMediaUseCase: importing $uri")

        // Step 1: Get metadata
        val metadataResult = mediaRepository.getMediaMetadata(uri)
        if (metadataResult.isFailure) {
            logger.log(Level.WARNING, "Failed to read metadata for: $uri")
            return@withContext Result.failure(
                metadataResult.exceptionOrNull() ?: Exception("Unknown metadata error")
            )
        }

        // Step 2: Import and generate proxy
        val importResult = mediaRepository.importMedia(uri)
        if (importResult.isFailure) {
            logger.log(Level.WARNING, "Failed to import media: $uri")
            return@withContext Result.failure(
                importResult.exceptionOrNull() ?: Exception("Unknown import error")
            )
        }

        logger.log(Level.INFO, "ImportMediaUseCase: success — proxy=${importResult.getOrNull()?.proxyPath}")
        Result.success(importResult.getOrThrow())
    }
}
