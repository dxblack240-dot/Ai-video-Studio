package com.aistudio.aivideostudio.exportengine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.aistudio.aivideostudio.data.DataContainer
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import kotlinx.coroutines.flow.first

class ExportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure(
            Data.Builder().putString(KEY_ERROR, "Missing projectId").build()
        )
        val resolutionName = inputData.getString(KEY_RESOLUTION) ?: ResolutionPreset.HD_720P.name
        val fpsName = inputData.getString(KEY_FPS) ?: FpsPreset.FPS_30.name
        val useHevc = inputData.getBoolean(KEY_USE_HEVC, false)

        val resolution = ResolutionPreset.entries.firstOrNull { it.name == resolutionName } ?: ResolutionPreset.HD_720P
        val fps = FpsPreset.entries.firstOrNull { it.name == fpsName } ?: FpsPreset.FPS_30

        runCatching { setForeground(createForegroundInfo(0, "Preparing export...")) }

        val dataContainer = DataContainer(applicationContext)
        val project = dataContainer.projectRepository.getProjectTimeline(projectId)
            ?: return Result.failure(Data.Builder().putString(KEY_ERROR, "Project snapshot not found").build())
        val styles = dataContainer.styleRepository.observeStyles().first()

        val exporter = Media3TransformerExporter(applicationContext)
        val state = exporter.exportProjectToMp4(
            project = project,
            styles = styles,
            request = ExportConfigRequest(projectId, resolution, fps, useHevc),
            onProgress = { pct, stage ->
                setProgressAsync(
                    Data.Builder()
                        .putInt(KEY_PROGRESS, pct)
                        .putString(KEY_STAGE, stage)
                        .build()
                )
                runCatching { setForeground(createForegroundInfo(pct, stage)) }
            }
        )

        return when (state) {
            is ExportProgressState.Completed -> Result.success(
                Data.Builder()
                    .putString(KEY_OUTPUT_URI, state.contentUri)
                    .putString(KEY_OUTPUT_PATH, state.filePath)
                    .putLong(KEY_FILE_SIZE, state.fileSizeBytes)
                    .putLong(KEY_DURATION_MS, state.durationMs)
                    .build()
            )
            is ExportProgressState.Failed -> Result.failure(
                Data.Builder().putString(KEY_ERROR, state.errorMessage).build()
            )
            else -> Result.failure(
                Data.Builder().putString(KEY_ERROR, "Unexpected export state").build()
            )
        }
    }

    private fun createForegroundInfo(progress: Int, stage: String): ForegroundInfo {
        ensureNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("AI Video Studio Export")
            .setContentText(stage)
            .setProgress(100, progress, progress <= 0)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Video Export",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "ai_video_studio_export"
        private const val NOTIFICATION_ID = 4042
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_FPS = "fps"
        const val KEY_USE_HEVC = "use_hevc"
        const val KEY_PROGRESS = "progress"
        const val KEY_STAGE = "stage"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_FILE_SIZE = "file_size"
        const val KEY_DURATION_MS = "duration_ms"
        const val KEY_ERROR = "error"
    }
}
