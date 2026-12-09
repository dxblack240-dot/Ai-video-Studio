package com.aistudio.aivideostudio.exportengine

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Coordinates background WorkManager MP4 exports and exposes live ExportProgressState streams.
 */
class StudioExportManager(context: Context) {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun startExport(request: ExportConfigRequest): UUID {
        val input = Data.Builder()
            .putString(ExportWorker.KEY_PROJECT_ID, request.projectId)
            .putString(ExportWorker.KEY_RESOLUTION, request.resolution.name)
            .putString(ExportWorker.KEY_FPS, request.fps.name)
            .putBoolean(ExportWorker.KEY_USE_HEVC, request.useHevc)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<ExportWorker>()
            .setInputData(input)
            .addTag(UNIQUE_EXPORT_WORK)
            .build()

        workManager.enqueueUniqueWork(UNIQUE_EXPORT_WORK, ExistingWorkPolicy.REPLACE, workRequest)
        return workRequest.id
    }

    fun observeExportWork(workId: UUID): Flow<ExportProgressState> =
        workManager.getWorkInfoByIdFlow(workId).map { info ->
            when (info?.state) {
                null, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                    ExportProgressState.Preparing("Queued for native rendering...")
                WorkInfo.State.RUNNING -> {
                    val pct = info.progress.getInt(ExportWorker.KEY_PROGRESS, 5)
                    val stage = info.progress.getString(ExportWorker.KEY_STAGE) ?: "Rendering video frames..."
                    ExportProgressState.Rendering(pct, stage)
                }
                WorkInfo.State.SUCCEEDED -> {
                    ExportProgressState.Completed(
                        contentUri = info.outputData.getString(ExportWorker.KEY_OUTPUT_URI).orEmpty(),
                        filePath = info.outputData.getString(ExportWorker.KEY_OUTPUT_PATH).orEmpty(),
                        fileSizeBytes = info.outputData.getLong(ExportWorker.KEY_FILE_SIZE, 0L),
                        durationMs = info.outputData.getLong(ExportWorker.KEY_DURATION_MS, 0L)
                    )
                }
                WorkInfo.State.FAILED -> {
                    val err = info.outputData.getString(ExportWorker.KEY_ERROR) ?: "Export failed"
                    ExportProgressState.Failed(err)
                }
                WorkInfo.State.CANCELLED -> ExportProgressState.Failed("Export cancelled by user.")
            }
        }

    fun cancelExport() {
        workManager.cancelUniqueWork(UNIQUE_EXPORT_WORK)
    }

    companion object {
        private const val UNIQUE_EXPORT_WORK = "studio_mp4_export"
    }
}
