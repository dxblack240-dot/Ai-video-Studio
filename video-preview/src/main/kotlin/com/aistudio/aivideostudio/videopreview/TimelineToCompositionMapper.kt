package com.aistudio.aivideostudio.videopreview

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.aistudio.aivideostudio.audioengine.GainFadeDuckingAudioProcessor
import com.aistudio.aivideostudio.audioengine.ProceduralPcmWavGenerator
import com.aistudio.aivideostudio.audioengine.ProjectAudioMaterializer
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.mediaimport.AssetStorageManager
import com.aistudio.aivideostudio.renderingengine.BakedProceduralResult
import com.aistudio.aivideostudio.renderingengine.ProceduralClipMp4Encoder
import com.aistudio.aivideostudio.renderingengine.TimelineMedia3EffectsFactory
import java.io.File

data class MappedCompositionResult(
    val composition: Composition,
    val materializedProject: TimelineProject,
    val visualItemCount: Int,
    val audioSequenceCount: Int,
    val totalDurationUs: Long
)

/**
 * Single Source of Truth (SSOT) mapper from domain TimelineProject -> Media3 Composition.
 * Both CompositionPlayer (real-time preview) and Transformer (MP4 export) consume the exact
 * Composition produced by this class so preview and exported MP4 remain frame-accurate.
 */
@OptIn(UnstableApi::class)
class TimelineToCompositionMapper(
    private val assetStorageManager: AssetStorageManager,
    private val proceduralEncoder: ProceduralClipMp4Encoder = ProceduralClipMp4Encoder()
) {

    suspend fun mapToComposition(
        project: TimelineProject,
        styles: List<FilmStyleDefinition>,
        targetWidth: Int = project.config.width,
        targetHeight: Int = project.config.height,
        targetFps: Int = project.config.fps,
        forExport: Boolean = false
    ): MappedCompositionResult {
        val audioDir = assetStorageManager.projectAudioDir(project.projectId)
        val renderCacheDir = assetStorageManager.projectRenderCacheDir(project.projectId)
        val materialized = ProjectAudioMaterializer.ensureAudioAssetsMaterialized(project, audioDir)

        val stylesById = styles.associateBy { it.id }
        val textClips = materialized.tracks
            .filter { !it.isMuted && (it.type == TrackType.TEXT_OVERLAY || it.type == TrackType.SUBTITLE) }
            .flatMap { it.clips }
            .filterIsInstance<TimelineClip.TextOverlayClip>()

        // Combine unmuted visual clips ordered by start time into primary visual EditedMediaItemSequence
        val rawVisualClips = materialized.tracks
            .filter { !it.isMuted && (it.type == TrackType.VIDEO || it.type == TrackType.IMAGE || it.type == TrackType.PROCEDURAL) }
            .flatMap { track ->
                track.clips.map { track to it }
            }
            .sortedBy { it.second.startTimeUs }

        val visualItems = mutableListOf<EditedMediaItem>()
        var visualCursorUs = 0L
        val bakeWidth = if (forExport) targetWidth else targetWidth.coerceAtMost(960)
        val bakeHeight = if (forExport) targetHeight else targetHeight.coerceAtMost(540)
        val bakeFps = if (forExport) targetFps else targetFps.coerceAtMost(24)

        if (rawVisualClips.isEmpty()) {
            val fallbackDuration = materialized.totalDurationUs.coerceAtLeast(3_000_000L)
            visualItems += buildGapSlateItem(
                projectTitle = materialized.title,
                gapDurationUs = fallbackDuration,
                gapIndex = 0,
                renderCacheDir = renderCacheDir,
                width = bakeWidth,
                height = bakeHeight,
                fps = bakeFps,
                overlappingTexts = textClips
            )
            visualCursorUs = fallbackDuration
        } else {
            var gapCounter = 0
            for ((track, clip) in rawVisualClips) {
                if (clip.startTimeUs > visualCursorUs + 50_000L) {
                    val gapDur = clip.startTimeUs - visualCursorUs
                    val gapTexts = textClips.filter {
                        it.startTimeUs < clip.startTimeUs && (it.startTimeUs + it.durationUs) > visualCursorUs
                    }
                    visualItems += buildGapSlateItem(
                        projectTitle = materialized.title,
                        gapDurationUs = gapDur,
                        gapIndex = gapCounter++,
                        renderCacheDir = renderCacheDir,
                        width = bakeWidth,
                        height = bakeHeight,
                        fps = bakeFps,
                        overlappingTexts = gapTexts
                    )
                    visualCursorUs += gapDur
                }

                val clipEndUs = clip.startTimeUs + clip.durationUs
                val clipTexts = textClips.filter {
                    it.startTimeUs < clipEndUs && (it.startTimeUs + it.durationUs) > clip.startTimeUs
                }
                val item = buildVisualEditedMediaItem(
                    clip = clip,
                    trackVolume = track.volume * materialized.masterAudio.masterVolume,
                    style = (clip as? TimelineClip.ProceduralFilmClip)?.let { stylesById[it.styleId] },
                    overlappingTexts = clipTexts,
                    renderCacheDir = renderCacheDir,
                    bakeWidth = bakeWidth,
                    bakeHeight = bakeHeight,
                    bakeFps = bakeFps
                )
                if (item != null) {
                    visualItems += item
                    visualCursorUs = maxOf(visualCursorUs, clipEndUs)
                }
            }
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        val mainVideoSequence = EditedMediaItemSequence.Builder(visualItems).build()
        sequences += mainVideoSequence

        // Collect Voice-Over active windows for automatic music ducking
        val voWindowsUs = materialized.tracks
            .filter { !it.isMuted && it.type == TrackType.VOICE_OVER }
            .flatMap { it.clips }
            .map { it.startTimeUs..(it.startTimeUs + it.durationUs) }

        val audioTracks = materialized.tracks.filter {
            !it.isMuted &&
                (it.type == TrackType.VOICE_OVER || it.type == TrackType.MUSIC || it.type == TrackType.SFX) &&
                it.clips.isNotEmpty()
        }

        var audioSequenceCount = 0
        for (track in audioTracks) {
            val audioItems = mutableListOf<EditedMediaItem>()
            var audioCursorUs = 0L
            val sortedAudioClips = track.clips
                .filterIsInstance<TimelineClip.AudioClip>()
                .sortedBy { it.startTimeUs }

            for (clip in sortedAudioClips) {
                if (clip.startTimeUs > audioCursorUs + 30_000L) {
                    val gapDur = clip.startTimeUs - audioCursorUs
                    val silenceFile = File(audioDir, "silence_${track.id}_${audioCursorUs}_${gapDur}.wav")
                    val silenceAsset = if (silenceFile.exists() && silenceFile.length() > 44L) {
                        silenceFile
                    } else {
                        ProceduralPcmWavGenerator.generateSilenceWav(silenceFile, gapDur).file
                    }
                    val silenceMedia = MediaItem.fromUri(Uri.fromFile(silenceAsset))
                    audioItems += EditedMediaItem.Builder(silenceMedia)
                        .setRemoveVideo(true)
                        .setDurationUs(gapDur)
                        .build()
                    audioCursorUs += gapDur
                }

                val effectiveGain = clip.gain * track.volume * materialized.masterAudio.masterVolume
                val shouldDuck = track.type == TrackType.MUSIC &&
                    materialized.masterAudio.autoDuckMusicOnVoice &&
                    clip.duckingEnabled &&
                    voWindowsUs.isNotEmpty()

                val processor = GainFadeDuckingAudioProcessor(
                    gain = effectiveGain,
                    clipDurationUs = clip.durationUs,
                    clipTimelineStartUs = clip.startTimeUs,
                    fadeInUs = clip.fadeInUs,
                    fadeOutUs = clip.fadeOutUs,
                    duckingWindowsUs = if (shouldDuck) voWindowsUs else emptyList(),
                    duckingGain = materialized.masterAudio.duckingGain
                )

                val mediaItem = MediaItem.Builder()
                    .setUri(clip.localUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs((clip.sourceInUs / 1_000L).coerceAtLeast(0L))
                            .setEndPositionMs(((clip.sourceInUs + clip.durationUs) / 1_000L).coerceAtLeast(100L))
                            .build()
                    )
                    .build()

                audioItems += EditedMediaItem.Builder(mediaItem)
                    .setRemoveVideo(true)
                    .setDurationUs(clip.durationUs)
                    .setEffects(Effects(listOf<AudioProcessor>(processor), emptyList()))
                    .build()

                audioCursorUs = maxOf(audioCursorUs, clip.startTimeUs + clip.durationUs)
            }

            if (audioItems.isNotEmpty()) {
                sequences += EditedMediaItemSequence.Builder(audioItems).build()
                audioSequenceCount++
            }
        }

        val presentationEffect = Presentation.createForWidthAndHeight(
            targetWidth.and(1.inv()).coerceAtLeast(320),
            targetHeight.and(1.inv()).coerceAtLeast(240),
            Presentation.LAYOUT_SCALE_TO_FIT
        )
        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), listOf<Effect>(presentationEffect)))
            .build()

        return MappedCompositionResult(
            composition = composition,
            materializedProject = materialized,
            visualItemCount = visualItems.size,
            audioSequenceCount = audioSequenceCount,
            totalDurationUs = visualCursorUs.coerceAtLeast(materialized.totalDurationUs)
        )
    }

    private suspend fun buildVisualEditedMediaItem(
        clip: TimelineClip,
        trackVolume: Float,
        style: FilmStyleDefinition?,
        overlappingTexts: List<TimelineClip.TextOverlayClip>,
        renderCacheDir: File,
        bakeWidth: Int,
        bakeHeight: Int,
        bakeFps: Int
    ): EditedMediaItem? {
        val effectsList = TimelineMedia3EffectsFactory.buildVisualEffectsForClip(clip, overlappingTexts)
        return when (clip) {
            is TimelineClip.ProceduralFilmClip -> {
                val baked = proceduralEncoder.bakeClip(
                    clip = clip,
                    style = style,
                    outputDir = renderCacheDir,
                    width = bakeWidth,
                    height = bakeHeight,
                    fps = bakeFps
                )
                when (baked) {
                    is BakedProceduralResult.Mp4File -> {
                        val media = MediaItem.Builder()
                            .setUri(Uri.fromFile(baked.file))
                            .build()
                        EditedMediaItem.Builder(media)
                            .setDurationUs(clip.durationUs)
                            .setEffects(Effects(emptyList(), effectsList))
                            .build()
                    }
                    is BakedProceduralResult.StillPngFallback -> {
                        val media = MediaItem.Builder()
                            .setUri(Uri.fromFile(baked.file))
                            .setImageDurationMs((clip.durationUs / 1_000L).coerceAtLeast(500L))
                            .build()
                        EditedMediaItem.Builder(media)
                            .setFrameRate(bakeFps)
                            .setDurationUs(clip.durationUs)
                            .setEffects(Effects(emptyList(), effectsList))
                            .build()
                    }
                }
            }
            is TimelineClip.ImageClip -> {
                val media = MediaItem.Builder()
                    .setUri(clip.localUri)
                    .setImageDurationMs((clip.durationUs / 1_000L).coerceAtLeast(500L))
                    .build()
                EditedMediaItem.Builder(media)
                    .setFrameRate(bakeFps)
                    .setDurationUs(clip.durationUs)
                    .setEffects(Effects(emptyList(), effectsList))
                    .build()
            }
            is TimelineClip.VideoClip -> {
                val startMs = (clip.sourceInUs / 1_000L).coerceAtLeast(0L)
                val endMs = ((clip.sourceInUs + clip.durationUs) / 1_000L).coerceAtLeast(startMs + 250L)
                val media = MediaItem.Builder()
                    .setUri(clip.localUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(startMs)
                            .setEndPositionMs(endMs)
                            .build()
                    )
                    .build()
                val audioProcessors = if (clip.audioVolume * trackVolume != 1.0f) {
                    listOf<AudioProcessor>(GainFadeDuckingAudioProcessor(gain = clip.audioVolume * trackVolume))
                } else emptyList()
                EditedMediaItem.Builder(media)
                    .setDurationUs(clip.durationUs)
                    .setEffects(Effects(audioProcessors, effectsList))
                    .build()
            }
            else -> null
        }
    }

    private suspend fun buildGapSlateItem(
        projectTitle: String,
        gapDurationUs: Long,
        gapIndex: Int,
        renderCacheDir: File,
        width: Int,
        height: Int,
        fps: Int,
        overlappingTexts: List<TimelineClip.TextOverlayClip>
    ): EditedMediaItem {
        val gapClip = TimelineClip.ProceduralFilmClip(
            id = "gap_${gapIndex}_${gapDurationUs}",
            label = "Slate",
            styleId = "slate",
            sceneSpec = ProceduralSceneSpec(
                headline = projectTitle,
                subtitle = "Timeline Canvas",
                particleDensity = 0.25f
            ),
            startTimeUs = 0L,
            durationUs = gapDurationUs
        )
        return buildVisualEditedMediaItem(
            clip = gapClip,
            trackVolume = 1f,
            style = null,
            overlappingTexts = overlappingTexts,
            renderCacheDir = renderCacheDir,
            bakeWidth = width,
            bakeHeight = height,
            bakeFps = fps
        )!!
    }
}
