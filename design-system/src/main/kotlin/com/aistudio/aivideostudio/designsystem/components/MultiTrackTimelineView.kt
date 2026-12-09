package com.aistudio.aivideostudio.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.designsystem.theme.StudioMonoTextStyle
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TimelineTrack
import com.aistudio.aivideostudio.domain.model.TrackType

@Composable
fun MultiTrackTimelineView(
    project: TimelineProject,
    playheadUs: Long,
    selectedClipId: String?,
    pxPerSecond: Dp = 56.dp,
    onSeekUs: (Long) -> Unit,
    onSelectClip: (String?) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalDurationSec = ((project.totalDurationUs.coerceAtLeast(15_000_000L)) / 1_000_000f) + 5f
    val timelineWidthDp = pxPerSecond * totalDurationSec
    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current
    val pxPerUs = with(density) { pxPerSecond.toPx() } / 1_000_000f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.StudioSurface)
            .border(1.dp, StudioColors.StudioBorder, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // Left fixed Track Header Column
            Column(
                modifier = Modifier
                    .width(96.dp)
                    .background(StudioColors.StudioSurfaceElevated)
            ) {
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "TRACKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextMuted
                    )
                }
                project.tracks.forEach { track ->
                    TrackHeaderRow(
                        track = track,
                        onToggleMute = { onToggleTrackMute(track.id) }
                    )
                }
            }

            // Right scrollable Timeline Lanes + Ruler + Playhead
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
            ) {
                Box(modifier = Modifier.width(timelineWidthDp)) {
                    Column {
                        // Time Ruler (scrubbable)
                        TimelineRuler(
                            totalSeconds = totalDurationSec.toInt(),
                            pxPerSecond = pxPerSecond,
                            pxPerUs = pxPerUs,
                            maxTimelineUs = project.totalDurationUs.coerceAtLeast(15_000_000L),
                            onSeekUs = onSeekUs
                        )
                        // Track Lanes
                        project.tracks.forEach { track ->
                            TrackLaneRow(
                                track = track,
                                pxPerUs = pxPerUs,
                                selectedClipId = selectedClipId,
                                onSelectClip = onSelectClip
                            )
                        }
                    }

                    // Playhead vertical line
                    val playheadOffsetDp = with(density) { (playheadUs * pxPerUs).toDp() }
                    Box(
                        modifier = Modifier
                            .offset(x = playheadOffsetDp)
                            .width(2.dp)
                            .height(28.dp + (52.dp * project.tracks.size))
                            .background(StudioColors.CrimsonPlayhead)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = (playheadOffsetDp - 5.dp).coerceAtLeast(0.dp))
                            .size(12.dp)
                            .background(StudioColors.CrimsonPlayhead, RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackHeaderRow(
    track: TimelineTrack,
    onToggleMute: () -> Unit
) {
    val accent = trackAccentColor(track.type)
    Row(
        modifier = Modifier
            .height(52.dp)
            .fillMaxWidth()
            .border(0.5.dp, StudioColors.StudioBorder)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = trackIcon(track.type),
                contentDescription = track.name,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = track.name.substringBefore(" "),
                style = MaterialTheme.typography.labelSmall,
                color = StudioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = if (track.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (track.isMuted) "Unmute ${track.name}" else "Mute ${track.name}",
                tint = if (track.isMuted) StudioColors.CrimsonPlayhead else StudioColors.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun TimelineRuler(
    totalSeconds: Int,
    pxPerSecond: Dp,
    pxPerUs: Float,
    maxTimelineUs: Long,
    onSeekUs: (Long) -> Unit
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .fillMaxWidth()
            .background(StudioColors.StudioSurfaceHighest)
            .pointerInput(pxPerUs, maxTimelineUs) {
                detectTapGestures { offset ->
                    val targetUs = (offset.x / pxPerUs).toLong().coerceIn(0L, maxTimelineUs)
                    onSeekUs(targetUs)
                }
            }
            .pointerInput(pxPerUs, maxTimelineUs) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val targetUs = (change.position.x / pxPerUs).toLong().coerceIn(0L, maxTimelineUs)
                    onSeekUs(targetUs)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val secPx = pxPerSecond.toPx()
            for (s in 0..totalSeconds) {
                val x = s * secPx
                drawLine(
                    color = StudioColors.TextMuted,
                    start = Offset(x, size.height * 0.45f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.5f
                )
                if (s < totalSeconds) {
                    val halfX = x + secPx / 2f
                    drawLine(
                        color = StudioColors.StudioBorder,
                        start = Offset(halfX, size.height * 0.72f),
                        end = Offset(halfX, size.height),
                        strokeWidth = 1f
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxSize()) {
            for (s in 0..totalSeconds step 2) {
                Box(
                    modifier = Modifier.width(pxPerSecond * 2),
                    contentAlignment = Alignment.TopStart
                ) {
                    Text(
                        text = "${s}s",
                        style = StudioMonoTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = StudioColors.TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackLaneRow(
    track: TimelineTrack,
    pxPerUs: Float,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit
) {
    val density = LocalDensity.current
    val accent = trackAccentColor(track.type)

    Box(
        modifier = Modifier
            .height(52.dp)
            .fillMaxWidth()
            .border(0.5.dp, StudioColors.StudioBorder)
            .background(if (track.isMuted) StudioColors.ObsidianBg.copy(alpha = 0.7f) else StudioColors.StudioSurface)
            .clickable { onSelectClip(null) }
    ) {
        track.clips.forEach { clip ->
            val leftDp = with(density) { (clip.startTimeUs * pxPerUs).toDp() }
            val widthDp = with(density) { (clip.durationUs * pxPerUs).toDp() }.coerceAtLeast(36.dp)
            val isSelected = clip.id == selectedClipId

            Surface(
                modifier = Modifier
                    .offset(x = leftDp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp, horizontal = 1.dp)
                    .testTag("timeline_clip_${clip.id}")
                    .clickable { onSelectClip(clip.id) },
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = if (isSelected) 0.34f else 0.2f),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) StudioColors.CinemaAmber else accent.copy(alpha = 0.7f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    if (clip is TimelineClip.AudioClip) {
                        WaveformBarsView(
                            peaks = clip.waveformPeaks,
                            barColor = accent.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = clip.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
            }
        }
    }
}

private fun trackAccentColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO, TrackType.PROCEDURAL -> StudioColors.CinemaAmber
    TrackType.IMAGE -> StudioColors.ElectricCyan
    TrackType.TEXT_OVERLAY, TrackType.SUBTITLE -> StudioColors.VioletTrack
    TrackType.VOICE_OVER -> StudioColors.EmeraldReady
    TrackType.MUSIC -> StudioColors.IndigoTrack
    TrackType.SFX -> StudioColors.CrimsonPlayhead
}

private fun trackIcon(type: TrackType) = when (type) {
    TrackType.VIDEO, TrackType.PROCEDURAL -> Icons.Filled.Movie
    TrackType.IMAGE -> Icons.Filled.Image
    TrackType.TEXT_OVERLAY, TrackType.SUBTITLE -> Icons.Filled.Subtitles
    TrackType.VOICE_OVER -> Icons.Filled.RecordVoiceOver
    TrackType.MUSIC -> Icons.Filled.Audiotrack
    TrackType.SFX -> Icons.Filled.GraphicEq
}
