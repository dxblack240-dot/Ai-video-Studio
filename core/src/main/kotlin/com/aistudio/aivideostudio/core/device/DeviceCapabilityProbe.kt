package com.aistudio.aivideostudio.core.device

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.aistudio.aivideostudio.domain.model.DeviceHardwareProfile
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ResolutionPreset

class DeviceCapabilityProbe(private val context: Context) {

    fun probe(): DeviceHardwareProfile {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var maxW = 1280
        var maxH = 720
        var maxFps = 30
        var supportsHevc = false

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            for (type in info.supportedTypes) {
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) ||
                    type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)
                ) {
                    if (type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                        supportsHevc = true
                    }
                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                    val videoCaps: MediaCodecInfo.VideoCapabilities = caps.videoCapabilities ?: continue
                    maxW = maxOf(maxW, videoCaps.supportedWidths.upper)
                    maxH = maxOf(maxH, videoCaps.supportedHeights.upper)
                    maxFps = maxOf(maxFps, videoCaps.supportedFrameRates.upper.toInt())
                }
            }
        }

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)

        val supports4k = maxW >= 3840 && maxH >= 2160 && totalRamMb >= 5500
        val supports60Fps = maxFps >= 60

        val recommendedRes = when {
            totalRamMb < 3500 -> ResolutionPreset.SD_480P
            maxW >= 1920 && totalRamMb >= 6000 -> ResolutionPreset.FHD_1080P
            else -> ResolutionPreset.HD_720P
        }

        val recommendedFps = if (supports60Fps && totalRamMb >= 6000) FpsPreset.FPS_30 else FpsPreset.FPS_30

        return DeviceHardwareProfile(
            maxSupportedWidth = maxW,
            maxSupportedHeight = maxH,
            maxSupportedFps = maxFps,
            supports4kExport = supports4k,
            supports60FpsExport = supports60Fps,
            supportsHevc = supportsHevc,
            totalRamMb = totalRamMb,
            recommendedResolution = recommendedRes,
            recommendedFps = recommendedFps
        )
    }
}
