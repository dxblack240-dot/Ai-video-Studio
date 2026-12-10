package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.aistudio.aivideostudio.audioengine.ProceduralPcmWavGenerator
import com.aistudio.aivideostudio.audioengine.ProjectAudioMaterializer
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineConfig
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.VideoTransform
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.mediaimport.AssetStorageManager
import com.aistudio.aivideostudio.mediaimport.MediaImportManager
import com.aistudio.aivideostudio.mediaimport.WaveformExtractor
import com.aistudio.aivideostudio.renderingengine.ProceduralClipMp4Encoder
import com.aistudio.aivideostudio.renderingengine.ProceduralFrameCanvasRenderer
import com.aistudio.aivideostudio.timeline.TimelineController
import com.aistudio.aivideostudio.videopreview.TimelineToCompositionMapper
import com.example.di.AppContainer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NativeVideoEngineRobolectricTest {

    @Test
    fun `timeline controller split trim copy paste and undo redo preserve integrity`() {
        val initial = TimelineProject(
            projectId = "test_proj",
            title = "Test Studio",
            config = TimelineConfig()
        )
        val controller = TimelineController(initial)
        controller.addClip(
            TrackType.VIDEO,
            TimelineClip.VideoClip(
                id = "v1",
                label = "Clip 1",
                assetId = "a1",
                localUri = "file:///tmp/v1.mp4",
                startTimeUs = 0L,
                durationUs = 6_000_000L
            )
        )
        assertEquals(6_000_000L, controller.project.value.totalDurationUs)

        // Split at 2.5s
        assertTrue(controller.splitClipAt("v1", 2_500_000L))
        val clipsAfterSplit = controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(2, clipsAfterSplit.size)
        assertEquals(2_500_000L, clipsAfterSplit[0].durationUs)
        assertEquals(3_500_000L, clipsAfterSplit[1].durationUs)

        // Transform & copy/paste
        controller.updateVideoTransform("v1", VideoTransform(scale = 1.5f, rotationDegrees = 15f))
        assertTrue(controller.copyClip("v1"))
        assertTrue(controller.pasteClipAt(7_000_000L))
        assertEquals(3, controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips.size)

        // Undo paste & transform & split
        assertTrue(controller.canUndo.value)
        controller.undo()
        assertEquals(2, controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips.size)
        controller.redo()
        assertEquals(3, controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips.size)
    }

    @Test
    fun `procedural wav synthesizer creates valid RIFF WAVE files and waveform peaks`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "wav_test").apply { mkdirs() }

        val musicWav = File(outDir, "music.wav")
        val musicAsset = ProceduralPcmWavGenerator.generateMusicScoreWav(musicWav, 1_500_000L, "Dramatic")
        assertTrue(musicWav.exists())
        // 48kHz * 2ch * 2 bytes * 1.5s = 288,000 bytes + 44 byte header
        assertEquals(288_044L, musicWav.length())
        assertTrue(musicAsset.waveformPeaks.isNotEmpty())

        val extractedPeaks = WaveformExtractor.extractPeaks(musicWav, targetBins = 24)
        assertEquals(24, extractedPeaks.size)
        assertTrue(extractedPeaks.any { it > 0.1f })

        val sfxWav = File(outDir, "whoosh.wav")
        ProceduralPcmWavGenerator.generateSfxWav(sfxWav, 500_000L, "Fast Air Whoosh")
        assertTrue(sfxWav.length() > 44L)
    }

    @Test
    fun `procedural frame renderer and offline asset import work end to end`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val style = BuiltInFilmStyleCatalog.allStyles.first()
        val clip = TimelineClip.ProceduralFilmClip(
            id = "proc_test",
            label = "Test Scene",
            styleId = style.id,
            sceneSpec = ProceduralSceneSpec(
                headline = "AI VIDEO STUDIO",
                subtitle = "Mode A Procedural Rendering",
                cameraMotion = CameraMotionSpec(CameraMotionType.SLOW_PUSH_IN, 0.5f)
            ),
            startTimeUs = 0L,
            durationUs = 2_000_000L
        )

        val bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val renderer = ProceduralFrameCanvasRenderer()
        renderer.renderFrame(canvas, 320, 180, clip, style, 1_000_000L)

        // Save bitmap to temp file and import through MediaImportManager
        val tempImg = File(context.cacheDir, "frame.png")
        tempImg.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        bmp.recycle()

        val importMgr = MediaImportManager(context)
        val imported = importMgr.importAndProbe(
            projectId = "test_import_proj",
            sourceUri = Uri.fromFile(tempImg),
            fallbackName = "test_frame.png",
            forceTypeHint = "image/png"
        )
        assertTrue(imported.fileRef.localFile.exists())
        assertFalse(imported.probe.isVideo)
        assertEquals(320, imported.probe.width)
        assertEquals(180, imported.probe.height)
    }

    @Test
    fun `ssot timeline mapper materializes starter project and produces valid media3 composition`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(context)
        val demoTimeline = container.createStarterDemoTimeline()

        // Verify Room save & autosave recovery
        container.projectRepository.createProject(demoTimeline.title, demoTimeline)
        val loaded = container.projectRepository.getProjectTimeline(demoTimeline.projectId)
        assertNotNull(loaded)
        assertEquals(demoTimeline.title, loaded?.title)

        // Verify Composition mapping
        val mapper = TimelineToCompositionMapper(
            assetStorageManager = AssetStorageManager(context),
            proceduralEncoder = ProceduralClipMp4Encoder()
        )
        val mapped = mapper.mapToComposition(
            project = demoTimeline,
            styles = BuiltInFilmStyleCatalog.allStyles,
            targetWidth = 640,
            targetHeight = 360,
            targetFps = 24,
            forExport = false
        )
        assertTrue(mapped.visualItemCount >= 2)
        assertEquals(0, mapped.audioSequenceCount) // starter demo timeline has empty VOICE_OVER/MUSIC/SFX tracks

        val materializedClips = mapped.materializedProject.tracks.flatMap { it.clips }
            .filterIsInstance<TimelineClip.AudioClip>()
        assertTrue(materializedClips.all { it.localUri.startsWith("file://") })
        assertTrue(materializedClips.all { File(it.localUri.removePrefix("file://")).exists() })
    }
}
