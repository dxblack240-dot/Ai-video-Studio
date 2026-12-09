package com.aistudio.aivideostudio.mediaimport

data class MediaProbeResult(
    val localUri: String,
    val localFilePath: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val isAudio: Boolean,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val hasAudio: Boolean,
    val fileSizeBytes: Long,
    val waveformPeaks: List<Float> = emptyList()
)
