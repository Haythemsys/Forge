package com.motionforge.infrastructure.storage

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.util.logging.Logger

/**
 * Adds exported videos to MediaStore so they appear in Gallery.
 * M6: Hardware Export
 */
class MediaStoreHelper(private val context: Context) {

    private val logger = Logger.getLogger(MediaStoreHelper::class.java.name)

    /**
     * Add the file at filePath to the MediaStore so it appears in Gallery.
     * Returns the content:// URI on success, null on failure.
     */
    fun addToGallery(filePath: String): String? {
        return try {
            val file = File(filePath)
            if (!file.exists()) {
                logger.severe("Cannot add to gallery: file does not exist: $filePath")
                return null
            }

            val displayName = file.name
            val mimeType = "video/mp4"
            val fileSize = file.length()

            val contentValues = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.SIZE, fileSize)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/MotionForge")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            val uri = resolver.insert(collection, contentValues)
            if (uri == null) {
                logger.severe("Failed to insert MediaStore entry for: $filePath")
                return null
            }

            // Copy file content
            resolver.openOutputStream(uri)?.use { output ->
                FileInputStream(file).use { input ->
                    input.copyTo(output)
                }
            }

            // Mark as not pending (API 29+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }

            logger.info("Added to MediaStore: $uri")
            uri.toString()
        } catch (e: Exception) {
            logger.severe("Failed to add to MediaStore: ${e.message}")
            null
        }
    }
}
