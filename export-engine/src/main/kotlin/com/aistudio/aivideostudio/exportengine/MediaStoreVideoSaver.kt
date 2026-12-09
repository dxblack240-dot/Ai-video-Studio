package com.aistudio.aivideostudio.exportengine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Publishes rendered MP4 files into Android Scoped Storage MediaStore (Movies/AI Video Studio)
 * with zero storage permissions required.
 */
object MediaStoreVideoSaver {

    suspend fun saveMp4ToGallery(
        context: Context,
        sourceMp4: File,
        displayName: String
    ): Uri = withContext(Dispatchers.IO) {
        val safeName = displayName
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifBlank { "AI_Video_Studio_Export" }
            .let { if (it.endsWith(".mp4", ignoreCase = true)) it else "$it.mp4" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AI Video Studio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Uri.fromFile(sourceMp4)

            runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceMp4.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }.onFailure {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext Uri.fromFile(sourceMp4)
            }
            uri
        } else {
            Uri.fromFile(sourceMp4)
        }
    }
}
