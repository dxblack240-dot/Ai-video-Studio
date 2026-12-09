package com.aistudio.aivideostudio.audioengine

import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import java.io.File

/**
 * Ensures every audio clip on VOICE_OVER, MUSIC, and SFX tracks points to an actual local WAV/audio file,
 * synthesizing demo/studio assets deterministically when a file is not yet materialized on disk.
 */
object ProjectAudioMaterializer {

    suspend fun ensureAudioAssetsMaterialized(
        project: TimelineProject,
        audioDir: File
    ): TimelineProject {
        audioDir.mkdirs()
        var changed = false

        val updatedTracks = project.tracks.map { track ->
            val updatedClips = track.clips.map { clip ->
                if (clip is TimelineClip.AudioClip) {
                    val existingPath = clip.localUri.removePrefix("file://")
                    val needsSynthesis = clip.localUri.startsWith("demo://") ||
                        clip.localUri.startsWith("studio://") ||
                        (!clip.localUri.startsWith("content://") && !File(existingPath).exists())

                    if (needsSynthesis) {
                        changed = true
                        val targetFile = File(audioDir, "${clip.id}_${track.type.name.lowercase()}.wav")
                        val generated = if (targetFile.exists() && targetFile.length() > 44L) {
                            GeneratedAudioAsset(
                                file = targetFile,
                                uriString = android.net.Uri.fromFile(targetFile).toString(),
                                durationUs = clip.durationUs,
                                waveformPeaks = clip.waveformPeaks
                            )
                        } else {
                            when (track.type) {
                                TrackType.VOICE_OVER -> ProceduralPcmWavGenerator.generateVoiceCadenceWav(
                                    outputFile = targetFile,
                                    durationUs = clip.durationUs,
                                    seed = clip.id.hashCode()
                                )
                                TrackType.MUSIC -> ProceduralPcmWavGenerator.generateMusicScoreWav(
                                    outputFile = targetFile,
                                    durationUs = clip.durationUs,
                                    mood = clip.label
                                )
                                else -> ProceduralPcmWavGenerator.generateSfxWav(
                                    outputFile = targetFile,
                                    durationUs = clip.durationUs,
                                    sfxLabel = clip.label
                                )
                            }
                        }
                        clip.copy(
                            localUri = generated.uriString,
                            waveformPeaks = generated.waveformPeaks.ifEmpty { clip.waveformPeaks }
                        )
                    } else clip
                } else clip
            }
            track.copy(clips = updatedClips)
        }

        return if (changed) project.copy(tracks = updatedTracks) else project
    }
}
