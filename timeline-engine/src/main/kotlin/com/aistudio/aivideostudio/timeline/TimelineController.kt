package com.aistudio.aivideostudio.timeline

import com.aistudio.aivideostudio.domain.model.ColorAdjustment
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TimelineTrack
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.TransitionSpec
import com.aistudio.aivideostudio.domain.model.VideoTransform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Single Source of Truth controller for Timeline mutations with 50-step Undo/Redo history.
 */
class TimelineController(initialProject: TimelineProject) {

    private val _project = MutableStateFlow(initialProject)
    val project: StateFlow<TimelineProject> = _project.asStateFlow()

    private val undoStack = ArrayDeque<TimelineProject>()
    private val redoStack = ArrayDeque<TimelineProject>()
    private val maxHistory = 50

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var clipboardClip: TimelineClip? = null

    fun replaceProject(newProject: TimelineProject, clearHistory: Boolean = true) {
        _project.value = newProject
        if (clearHistory) {
            undoStack.clear()
            redoStack.clear()
            syncHistoryFlags()
        }
    }

    fun undo(): Boolean {
        val prev = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(_project.value)
        _project.value = prev
        syncHistoryFlags()
        return true
    }

    fun redo(): Boolean {
        val next = redoStack.removeLastOrNull() ?: return false
        undoStack.addLast(_project.value)
        _project.value = next
        syncHistoryFlags()
        return true
    }

    fun addClip(trackType: TrackType, clip: TimelineClip) {
        commitMutation { current ->
            val updatedTracks = current.tracks.map { track ->
                if (track.type == trackType) {
                    val sorted = (track.clips + clip).sortedBy { it.startTimeUs }
                    track.copy(clips = sorted)
                } else track
            }
            current.copy(tracks = updatedTracks)
        }
    }

    fun appendClipSequentially(trackType: TrackType, clipFactory: (startTimeUs: Long) -> TimelineClip) {
        commitMutation { current ->
            val targetTrack = current.tracks.firstOrNull { it.type == trackType }
            val nextStartUs = targetTrack?.clips?.maxOfOrNull { it.startTimeUs + it.durationUs } ?: 0L
            val newClip = clipFactory(nextStartUs)
            val updatedTracks = current.tracks.map { track ->
                if (track.type == trackType) {
                    track.copy(clips = (track.clips + newClip).sortedBy { it.startTimeUs })
                } else track
            }
            current.copy(tracks = updatedTracks)
        }
    }

    fun deleteClip(clipId: String) {
        commitMutation { current ->
            current.copy(
                tracks = current.tracks.map { track ->
                    track.copy(clips = track.clips.filterNot { it.id == clipId })
                }
            )
        }
    }

    fun copyClip(clipId: String): Boolean {
        val found = _project.value.tracks.flatMap { it.clips }.firstOrNull { it.id == clipId }
        clipboardClip = found
        return found != null
    }

    fun pasteClipAt(playheadUs: Long): Boolean {
        val copied = clipboardClip ?: return false
        val newId = "clip_${UUID.randomUUID().toString().take(8)}"
        val targetType = _project.value.tracks.firstOrNull { track ->
            track.clips.any { it.id == copied.id }
        }?.type ?: inferTrackType(copied)

        val duplicated = cloneWithPosition(copied, newId, playheadUs.coerceAtLeast(0L))
        addClip(targetType, duplicated)
        return true
    }

    fun trimClip(clipId: String, newStartUs: Long, newDurationUs: Long) {
        val safeDuration = newDurationUs.coerceAtLeast(250_000L)
        val safeStart = newStartUs.coerceAtLeast(0L)
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                val deltaIn = (safeStart - clip.startTimeUs).coerceAtLeast(0L)
                when (clip) {
                    is TimelineClip.VideoClip -> clip.copy(
                        startTimeUs = safeStart,
                        durationUs = safeDuration,
                        sourceInUs = clip.sourceInUs + deltaIn,
                        sourceOutUs = clip.sourceInUs + deltaIn + safeDuration
                    )
                    is TimelineClip.ImageClip -> clip.copy(startTimeUs = safeStart, durationUs = safeDuration)
                    is TimelineClip.ProceduralFilmClip -> clip.copy(startTimeUs = safeStart, durationUs = safeDuration)
                    is TimelineClip.TextOverlayClip -> clip.copy(startTimeUs = safeStart, durationUs = safeDuration)
                    is TimelineClip.AudioClip -> clip.copy(
                        startTimeUs = safeStart,
                        durationUs = safeDuration,
                        sourceInUs = clip.sourceInUs + deltaIn,
                        sourceOutUs = clip.sourceInUs + deltaIn + safeDuration
                    )
                }
            }
        }
    }

    fun splitClipAt(clipId: String, splitTimeUs: Long): Boolean {
        val target = _project.value.tracks.flatMap { it.clips }.firstOrNull { it.id == clipId } ?: return false
        val minPart = 250_000L
        if (splitTimeUs <= target.startTimeUs + minPart || splitTimeUs >= target.startTimeUs + target.durationUs - minPart) {
            return false
        }
        val firstDur = splitTimeUs - target.startTimeUs
        val secondDur = target.durationUs - firstDur
        val secondId = "clip_${UUID.randomUUID().toString().take(8)}"

        commitMutation { current ->
            current.copy(
                tracks = current.tracks.map { track ->
                    if (track.clips.none { it.id == clipId }) return@map track
                    val updated = track.clips.flatMap { clip ->
                        if (clip.id != clipId) {
                            listOf(clip)
                        } else {
                            splitPair(clip, firstDur, secondDur, splitTimeUs, secondId)
                        }
                    }
                    track.copy(clips = updated.sortedBy { it.startTimeUs })
                }
            )
        }
        return true
    }

    fun setClipSpeed(clipId: String, speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                if (clip is TimelineClip.VideoClip) {
                    val baseSourceDuration = (clip.sourceOutUs - clip.sourceInUs).coerceAtLeast(250_000L)
                    val newDuration = (baseSourceDuration / clamped).toLong().coerceAtLeast(250_000L)
                    clip.copy(speed = clamped, durationUs = newDuration)
                } else clip
            }
        }
    }

    fun updateVideoTransform(clipId: String, transform: VideoTransform) {
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                when (clip) {
                    is TimelineClip.VideoClip -> clip.copy(transform = transform)
                    is TimelineClip.ImageClip -> clip.copy(transform = transform)
                    else -> clip
                }
            }
        }
    }

    fun updateColorAdjustment(clipId: String, adjustment: ColorAdjustment) {
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                when (clip) {
                    is TimelineClip.VideoClip -> clip.copy(colorAdjustment = adjustment)
                    is TimelineClip.ImageClip -> clip.copy(colorAdjustment = adjustment)
                    else -> clip
                }
            }
        }
    }

    fun setClipTransition(clipId: String, transitionIn: TransitionSpec?) {
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                when (clip) {
                    is TimelineClip.VideoClip -> clip.copy(transitionIn = transitionIn)
                    is TimelineClip.ImageClip -> clip.copy(transitionIn = transitionIn)
                    is TimelineClip.ProceduralFilmClip -> clip.copy(transitionIn = transitionIn)
                    else -> clip
                }
            }
        }
    }

    fun updateTextClip(clipId: String, newText: String) {
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                if (clip is TimelineClip.TextOverlayClip) {
                    clip.copy(text = newText, label = newText.take(24).ifBlank { "Text" })
                } else clip
            }
        }
    }

    fun updateProceduralSceneSpec(clipId: String, sceneSpec: com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec) {
        commitMutation { current ->
            mutateClip(current, clipId) { clip ->
                if (clip is TimelineClip.ProceduralFilmClip) {
                    clip.copy(
                        label = sceneSpec.headline.take(22).ifBlank { clip.label },
                        sceneSpec = sceneSpec
                    )
                } else clip
            }
        }
    }

    fun toggleTrackMute(trackId: String) {
        commitMutation { current ->
            current.copy(
                tracks = current.tracks.map {
                    if (it.id == trackId) it.copy(isMuted = !it.isMuted) else it
                }
            )
        }
    }

    fun setTrackVolume(trackId: String, volume: Float) {
        commitMutation { current ->
            current.copy(
                tracks = current.tracks.map {
                    if (it.id == trackId) it.copy(volume = volume.coerceIn(0f, 1.5f)) else it
                }
            )
        }
    }

    private fun commitMutation(transform: (TimelineProject) -> TimelineProject) {
        val current = _project.value
        val next = transform(current)
        if (next == current) return
        if (undoStack.size >= maxHistory) undoStack.removeFirst()
        undoStack.addLast(current)
        redoStack.clear()
        _project.value = next
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun mutateClip(
        project: TimelineProject,
        clipId: String,
        transform: (TimelineClip) -> TimelineClip
    ): TimelineProject = project.copy(
        tracks = project.tracks.map { track: TimelineTrack ->
            if (track.clips.none { it.id == clipId }) track
            else track.copy(clips = track.clips.map { if (it.id == clipId) transform(it) else it })
        }
    )

    private fun splitPair(
        clip: TimelineClip,
        firstDur: Long,
        secondDur: Long,
        secondStartUs: Long,
        secondId: String
    ): List<TimelineClip> = when (clip) {
        is TimelineClip.VideoClip -> listOf(
            clip.copy(durationUs = firstDur, sourceOutUs = clip.sourceInUs + firstDur),
            clip.copy(
                id = secondId,
                label = "${clip.label} (2)",
                startTimeUs = secondStartUs,
                durationUs = secondDur,
                sourceInUs = clip.sourceInUs + firstDur,
                sourceOutUs = clip.sourceOutUs
            )
        )
        is TimelineClip.ImageClip -> listOf(
            clip.copy(durationUs = firstDur),
            clip.copy(id = secondId, label = "${clip.label} (2)", startTimeUs = secondStartUs, durationUs = secondDur)
        )
        is TimelineClip.ProceduralFilmClip -> listOf(
            clip.copy(durationUs = firstDur),
            clip.copy(id = secondId, label = "${clip.label} (2)", startTimeUs = secondStartUs, durationUs = secondDur)
        )
        is TimelineClip.TextOverlayClip -> listOf(
            clip.copy(durationUs = firstDur),
            clip.copy(id = secondId, label = "${clip.label} (2)", startTimeUs = secondStartUs, durationUs = secondDur)
        )
        is TimelineClip.AudioClip -> listOf(
            clip.copy(durationUs = firstDur, sourceOutUs = clip.sourceInUs + firstDur),
            clip.copy(
                id = secondId,
                label = "${clip.label} (2)",
                startTimeUs = secondStartUs,
                durationUs = secondDur,
                sourceInUs = clip.sourceInUs + firstDur,
                sourceOutUs = clip.sourceOutUs
            )
        )
    }

    private fun cloneWithPosition(clip: TimelineClip, newId: String, newStartUs: Long): TimelineClip = when (clip) {
        is TimelineClip.VideoClip -> clip.copy(id = newId, label = "${clip.label} Copy", startTimeUs = newStartUs)
        is TimelineClip.ImageClip -> clip.copy(id = newId, label = "${clip.label} Copy", startTimeUs = newStartUs)
        is TimelineClip.ProceduralFilmClip -> clip.copy(id = newId, label = "${clip.label} Copy", startTimeUs = newStartUs)
        is TimelineClip.TextOverlayClip -> clip.copy(id = newId, label = "${clip.label} Copy", startTimeUs = newStartUs)
        is TimelineClip.AudioClip -> clip.copy(id = newId, label = "${clip.label} Copy", startTimeUs = newStartUs)
    }

    private fun inferTrackType(clip: TimelineClip): TrackType = when (clip) {
        is TimelineClip.VideoClip, is TimelineClip.ProceduralFilmClip -> TrackType.VIDEO
        is TimelineClip.ImageClip -> TrackType.IMAGE
        is TimelineClip.TextOverlayClip -> TrackType.TEXT_OVERLAY
        is TimelineClip.AudioClip -> TrackType.SFX
    }
}
