package com.aistudio.aivideostudio.exportengine

import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import kotlinx.serialization.Serializable

@Serializable
data class ExportConfigRequest(
    val projectId: String,
    val resolution: ResolutionPreset,
    val fps: FpsPreset,
    val useHevc: Boolean = false
)

sealed interface ExportProgressState {
    data object Idle : ExportProgressState
    data class Preparing(val stage: String) : ExportProgressState
    data class Rendering(val percent: Int, val stage: String) : ExportProgressState
    data class Completed(
        val contentUri: String,
        val filePath: String,
        val fileSizeBytes: Long,
        val durationMs: Long
    ) : ExportProgressState
    data class Failed(val errorMessage: String) : ExportProgressState
}
