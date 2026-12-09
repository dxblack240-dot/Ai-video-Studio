package com.aistudio.aivideostudio.mediaimport

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Probes local video, image, and audio files using MediaMetadataRetriever & BitmapFactory,
 * and integrates with AssetStorageManager + WaveformExtractor for complete offline import.
 */
class MediaImportManager(private val context: Context) {
    val storage = AssetStorageManager(context)

    suspend fun importAndProbe(
        projectId: String,
        sourceUri: Uri,
        fallbackName: String = "Imported Media",
        forceTypeHint: String? = null
    ): ImportedMediaBundle = withContext(Dispatchers.IO) {
        val imported = storage.importUriToProject(projectId, sourceUri, fallbackName)
        val probe = probeLocalFile(
            filePath = imported.localFile.absolutePath,
            uriString = imported.localUriString,
            displayName = imported.displayName,
            mimeType = forceTypeHint ?: imported.mimeType
        )
        ImportedMediaBundle(imported, probe)
    }

    suspend fun probeLocalFile(
        filePath: String,
        uriString: String,
        displayName: String,
        mimeType: String
    ): MediaProbeResult = withContext(Dispatchers.IO) {
        val file = java.io.File(filePath)
        val sizeBytes = if (file.exists()) file.length() else 0L
        val isVideo = mimeType.startsWith("video/")
        val isAudio = mimeType.startsWith("audio/")

        if (!isVideo && !isAudio) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, opts)
            return@withContext MediaProbeResult(
                localUri = uriString,
                localFilePath = filePath,
                displayName = displayName,
                mimeType = mimeType,
                isVideo = false,
                isAudio = false,
                durationUs = 4_000_000L,
                width = opts.outWidth.takeIf { it > 0 } ?: 1280,
                height = opts.outHeight.takeIf { it > 0 } ?: 720,
                rotationDegrees = 0,
                hasAudio = false,
                fileSizeBytes = sizeBytes
            )
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = 5_000L
        var width = 1280
        var height = 720
        var rotation = 0
        var hasAudio = isAudio

        runCatching {
            retriever.setDataSource(filePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.coerceAtLeast(500L) ?: 5_000L
            if (isVideo) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
            }
        }
        runCatching { retriever.release() }

        val peaks = if (hasAudio || isAudio) WaveformExtractor.extractPeaks(file) else emptyList()

        MediaProbeResult(
            localUri = uriString,
            localFilePath = filePath,
            displayName = displayName,
            mimeType = mimeType,
            isVideo = isVideo,
            isAudio = isAudio,
            durationUs = durationMs * 1_000L,
            width = width,
            height = height,
            rotationDegrees = rotation,
            hasAudio = hasAudio,
            fileSizeBytes = sizeBytes,
            waveformPeaks = peaks
        )
    }
}

data class ImportedMediaBundle(
    val fileRef: ImportedFileRef,
    val probe: MediaProbeResult
)
