package com.aistudio.aivideostudio.mediaimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Copies picked user media (Photo Picker / SAF content:// URIs) into app-private project storage
 * so that timeline previews and exports remain 100% offline-available after transient URI grants expire.
 */
class AssetStorageManager(private val context: Context) {

    fun projectRootDir(projectId: String): File {
        val safeId = projectId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(context.filesDir, "projects/$safeId").apply { mkdirs() }
    }

    fun projectAssetsDir(projectId: String): File =
        File(projectRootDir(projectId), "assets").apply { mkdirs() }

    fun projectAudioDir(projectId: String): File =
        File(projectRootDir(projectId), "audio").apply { mkdirs() }

    fun projectRenderCacheDir(projectId: String): File =
        File(projectRootDir(projectId), "render_cache").apply { mkdirs() }

    fun projectExportsDir(projectId: String): File =
        File(projectRootDir(projectId), "exports").apply { mkdirs() }

    suspend fun importUriToProject(
        projectId: String,
        sourceUri: Uri,
        fallbackName: String = "media_${UUID.randomUUID().toString().take(6)}"
    ): ImportedFileRef = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(sourceUri) ?: guessMimeFromUri(sourceUri) ?: "application/octet-stream"
        val displayName = queryDisplayName(sourceUri) ?: fallbackName
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: displayName.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 5 }
            ?: defaultExtensionForMime(mimeType)

        val assetId = "asset_${UUID.randomUUID().toString().take(10)}"
        val destFile = File(projectAssetsDir(projectId), "$assetId.$ext")

        if (sourceUri.scheme == "file" && sourceUri.path != null) {
            File(sourceUri.path!!).inputStream().use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }
        } else {
            resolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to open input stream for $sourceUri")
        }

        ImportedFileRef(
            assetId = assetId,
            displayName = displayName,
            mimeType = mimeType,
            localFile = destFile,
            localUriString = Uri.fromFile(destFile).toString()
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun guessMimeFromUri(uri: Uri): String? {
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString()) ?: return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
    }

    private fun defaultExtensionForMime(mimeType: String): String = when {
        mimeType.startsWith("video/") -> "mp4"
        mimeType.startsWith("image/png") -> "png"
        mimeType.startsWith("image/") -> "jpg"
        mimeType.startsWith("audio/wav") || mimeType.startsWith("audio/x-wav") -> "wav"
        mimeType.startsWith("audio/") -> "m4a"
        else -> "bin"
    }
}

data class ImportedFileRef(
    val assetId: String,
    val displayName: String,
    val mimeType: String,
    val localFile: File,
    val localUriString: String
)
