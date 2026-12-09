package com.aistudio.aivideostudio.exportengine

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.mediaimport.AssetStorageManager
import com.aistudio.aivideostudio.videopreview.TimelineToCompositionMapper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs real Media3 Transformer MP4 rendering on the exact SSOT Composition produced by TimelineToCompositionMapper.
 */
@OptIn(UnstableApi::class)
class Media3TransformerExporter(
    private val context: Context,
    private val assetStorageManager: AssetStorageManager = AssetStorageManager(context),
    private val mapper: TimelineToCompositionMapper = TimelineToCompositionMapper(assetStorageManager)
) {

    suspend fun exportProjectToMp4(
        project: TimelineProject,
        styles: List<FilmStyleDefinition>,
        request: ExportConfigRequest,
        onProgress: suspend (percent: Int, stage: String) -> Unit
    ): ExportProgressState = withContext(Dispatchers.Default) {
        onProgress(5, "Baking procedural scenes & synthesizing PCM audio...")

        val aspectW = project.config.width.coerceAtLeast(1)
        val aspectH = project.config.height.coerceAtLeast(1)
        val shortEdge = request.resolution.shortEdgePx
        val (targetW, targetH) = if (aspectW >= aspectH) {
            val w = ((shortEdge.toFloat() * aspectW) / aspectH).toInt().and(1.inv())
            w to shortEdge.and(1.inv())
        } else {
            val h = ((shortEdge.toFloat() * aspectH) / aspectW).toInt().and(1.inv())
            shortEdge.and(1.inv()) to h
        }

        val mapped = mapper.mapToComposition(
            project = project,
            styles = styles,
            targetWidth = targetW,
            targetHeight = targetH,
            targetFps = request.fps.fps,
            forExport = true
        )

        onProgress(18, "Starting Media3 hardware Transformer pipeline...")
        val exportsDir = assetStorageManager.projectExportsDir(project.projectId)
        val outFile = File(exportsDir, "${project.projectId}_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        val resultDeferred = CompletableDeferred<Result<ExportResult>>()
        val mimeType = if (request.useHevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264

        val transformerHolder = arrayOfNulls<Transformer>(1)
        withContext(Dispatchers.Main) {
            val transformer = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
                .setVideoMimeType(mimeType)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        resultDeferred.complete(Result.success(exportResult))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        resultDeferred.complete(Result.failure(exportException))
                    }
                })
                .build()
            transformerHolder[0] = transformer
            transformer.start(mapped.composition, outFile.absolutePath)
        }

        val pollJob = launch(Dispatchers.Main) {
            val progressHolder = ProgressHolder()
            while (isActive && !resultDeferred.isCompleted) {
                val t = transformerHolder[0]
                if (t != null) {
                    val state = t.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val mappedPct = 20 + ((progressHolder.progress * 75) / 100)
                        onProgress(mappedPct.coerceIn(20, 95), "Encoding MP4 (${progressHolder.progress}%)...")
                    }
                }
                delay(250L)
            }
        }

        val outcome = resultDeferred.await()
        pollJob.cancel()

        outcome.fold(
            onSuccess = { exportResult ->
                onProgress(98, "Publishing MP4 to MediaStore Movies/AI Video Studio...")
                val savedUri = MediaStoreVideoSaver.saveMp4ToGallery(context, outFile, project.title)
                val sizeBytes = outFile.length().coerceAtLeast(exportResult.fileSizeBytes)
                ExportProgressState.Completed(
                    contentUri = savedUri.toString(),
                    filePath = outFile.absolutePath,
                    fileSizeBytes = sizeBytes,
                    durationMs = exportResult.durationMs.takeIf { it > 0L } ?: (mapped.totalDurationUs / 1_000L)
                )
            },
            onFailure = { error ->
                ExportProgressState.Failed(error.localizedMessage ?: "Media3 Transformer export failed")
            }
        )
    }
}
