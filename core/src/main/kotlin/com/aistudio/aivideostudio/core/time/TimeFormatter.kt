package com.aistudio.aivideostudio.core.time

import java.util.Locale

object TimeFormatter {
    fun formatTimecode(timeUs: Long, fps: Int = 30): String {
        val safeUs = timeUs.coerceAtLeast(0L)
        val totalSeconds = safeUs / 1_000_000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val remainderUs = safeUs % 1_000_000L
        val frames = ((remainderUs * fps) / 1_000_000L).toInt().coerceIn(0, fps - 1)
        return String.format(Locale.US, "%02d:%02d:%02d", minutes, seconds, frames)
    }

    fun formatDurationReadable(durationUs: Long): String {
        val totalSec = (durationUs.coerceAtLeast(0L) / 1_000_000L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min > 0) "${min}m ${sec}s" else "${sec}s"
    }
}
