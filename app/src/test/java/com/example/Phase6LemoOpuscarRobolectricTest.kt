package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.aistudio.aivideostudio.aiproviders.GeminiDirectorService
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.FilmStyleCategory
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.TransitionSpec
import com.aistudio.aivideostudio.domain.model.TransitionType
import com.aistudio.aivideostudio.domain.model.VisualMotif
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.filmstyles.FilmStylePresetMapper
import com.aistudio.aivideostudio.renderingengine.ProceduralFrameCanvasRenderer
import com.aistudio.aivideostudio.timeline.TimelineController
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase6LemoOpuscarRobolectricTest {

    @Test
    fun `built-in film style catalog covers 15 categories with at least 99 unique styles and deterministic presets`() {
        val styles = BuiltInFilmStyleCatalog.allStyles
        assertTrue("Expected >= 99 built-in styles, got ${styles.size}", styles.size >= 99)
        assertEquals(styles.size, styles.map { it.id }.toSet().size)
        assertEquals(styles.size, styles.map { it.slug }.toSet().size)
        assertEquals(FilmStyleCategory.entries.toSet(), styles.map { it.category }.toSet())

        val cyberpunk = styles.first { it.slug == "cyberpunk_hologram" }
        val cyberSpec = FilmStylePresetMapper.buildSceneSpecForStyle(cyberpunk, "CYBER CITY")
        assertEquals(ProceduralBackgroundMode.CYBER_GRID.id, cyberSpec.backgroundMode)
        assertEquals(VisualMotif.HUD_RETICLE.id, cyberSpec.visualMotif)
        assertEquals(TextAnimationType.TYPEWRITER, cyberSpec.textAnimation)
        assertTrue(cyberSpec.anamorphicFlare)

        val noir = styles.first { it.slug == "neo_noir_rain" }
        assertEquals(ProceduralBackgroundMode.NOIR_SPOTLIGHT, FilmStylePresetMapper.resolveBackgroundMode(noir))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `procedural canvas renderer renders all 8 backgrounds, 6 text animations, 5 motifs, and subtitle overlays cleanly`() {
        val renderer = ProceduralFrameCanvasRenderer()
        val style = BuiltInFilmStyleCatalog.allStyles.first()
        val bmp = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgModes = ProceduralBackgroundMode.entries
        val textAnims = TextAnimationType.entries
        val motifs = VisualMotif.entries

        bgModes.forEachIndexed { idx, bg ->
            val anim = textAnims[idx % textAnims.size]
            val motif = motifs[idx % motifs.size]
            val clip = TimelineClip.ProceduralFilmClip(
                id = "clip_$idx",
                label = "Scene $idx",
                styleId = style.id,
                sceneSpec = ProceduralSceneSpec(
                    headline = "NUSANTARA CHRONICLE $idx",
                    subtitle = "Lemo Code Film Engine Test",
                    backgroundMode = bg.id,
                    textAnimation = anim,
                    visualMotif = motif.id,
                    cameraMotion = CameraMotionSpec(CameraMotionType.entries[idx % CameraMotionType.entries.size], 0.5f),
                    anamorphicFlare = idx % 2 == 0
                ),
                startTimeUs = 0L,
                durationUs = 4_000_000L,
                transitionIn = TransitionSpec(TransitionType.CROSSFADE, 300_000L)
            )
            renderer.renderFrame(canvas, 480, 270, clip, style, 1_500_000L)

            val subtitleClip = TimelineClip.TextOverlayClip(
                id = "sub_$idx",
                label = "Subtitle $idx",
                text = "Sejarah maritim Nusantara di abad ke-14.",
                isSubtitle = true,
                startTimeUs = 0L,
                durationUs = 4_000_000L,
                animation = anim
            )
            renderer.renderTextOverlays(canvas, 480, 270, listOf(subtitleClip), 1_500_000L)
            assertNotEquals(0, bmp.getPixel(240, 135))
        }
        bmp.recycle()
    }

    @Test
    fun `legacy timeline project json without new ProceduralSceneSpec fields deserializes cleanly`() {
        val legacyJson = """
            {
              "projectId": "legacy_1",
              "title": "Legacy Firestore Snapshot",
              "tracks": [
                {
                  "id": "track_video",
                  "type": "VIDEO",
                  "name": "Video",
                  "orderIndex": 0,
                  "clips": [
                    {
                      "type": "com.aistudio.aivideostudio.domain.model.TimelineClip.ProceduralFilmClip",
                      "id": "c1",
                      "label": "Old Clip",
                      "styleId": "style_01_amber_anamorphic",
                      "sceneSpec": {
                        "headline": "Old Scene",
                        "subtitle": "Still works"
                      },
                      "startTimeUs": 0,
                      "durationUs": 4000000
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val codec = Json { ignoreUnknownKeys = true }
        val project = codec.decodeFromString<TimelineProject>(legacyJson)
        val clip = project.tracks.first().clips.first() as TimelineClip.ProceduralFilmClip
        assertEquals("Old Scene", clip.sceneSpec.headline)
        assertEquals(ProceduralBackgroundMode.GRADIENT_ORBS.id, clip.sceneSpec.backgroundMode)
        assertEquals(TextAnimationType.FADE_UP, clip.sceneSpec.textAnimation)
        assertEquals(VisualMotif.CINEMATIC_BARS.id, clip.sceneSpec.visualMotif)
    }

    @Test
    fun `director service parses Lemo backgroundMode, textAnimation, and visualMotif fields`() {
        val service = GeminiDirectorService()
        val sampleJson = """
            {
              "filmTitle": "Cyber Nusantara",
              "logline": "Futuristic archipelago chronicle.",
              "scenes": [
                {
                  "title": "Neon Harbor",
                  "narrationText": "Pelabuhan masa depan menyala di malam hari.",
                  "visualPrompt": "Glowing neon grid harbor",
                  "cameraMovement": "ZOOM_IN",
                  "durationSec": 8,
                  "backgroundMode": "CYBER_GRID",
                  "textAnimation": "TYPEWRITER",
                  "visualMotif": "HUD_RETICLE"
                }
              ]
            }
        """.trimIndent()

        val sb = service.parseStoryboardJson(
            rawJson = sampleJson,
            userPrompt = "Cyber Nusantara",
            languageCode = "id",
            narratorGender = "male",
            musicMood = "Synthwave",
            activeStyleId = "style_22_cyberpunk_hologram"
        )
        val scene = sb.scenes.single()
        assertEquals(ProceduralBackgroundMode.CYBER_GRID.id, scene.backgroundMode)
        assertEquals(TextAnimationType.TYPEWRITER, scene.textAnimation)
        assertEquals(VisualMotif.HUD_RETICLE.id, scene.visualMotif)
    }

    @Test
    fun `timeline controller updates procedural scene spec with undo redo support`() {
        val initialClip = TimelineClip.ProceduralFilmClip(
            id = "proc_1",
            label = "Intro",
            styleId = "style_01_amber_anamorphic",
            sceneSpec = ProceduralSceneSpec(headline = "Before Edit"),
            startTimeUs = 0L,
            durationUs = 4_000_000L
        )
        val controller = TimelineController(
            TimelineProject(
                projectId = "p1",
                title = "Edit Test",
                tracks = com.aistudio.aivideostudio.domain.model.defaultStudioTracks().map {
                    if (it.type == TrackType.VIDEO) it.copy(clips = listOf(initialClip)) else it
                }
            )
        )

        controller.updateProceduralSceneSpec(
            "proc_1",
            initialClip.sceneSpec.copy(
                headline = "After Edit",
                backgroundMode = ProceduralBackgroundMode.AURORA_WAVES.id,
                textAnimation = TextAnimationType.KINETIC_POP
            )
        )

        val updated = controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips.first() as TimelineClip.ProceduralFilmClip
        assertEquals("After Edit", updated.sceneSpec.headline)
        assertEquals(ProceduralBackgroundMode.AURORA_WAVES.id, updated.sceneSpec.backgroundMode)
        assertEquals(TextAnimationType.KINETIC_POP, updated.sceneSpec.textAnimation)

        assertTrue(controller.undo())
        val reverted = controller.project.value.tracks.first { it.type == TrackType.VIDEO }.clips.first() as TimelineClip.ProceduralFilmClip
        assertEquals("Before Edit", reverted.sceneSpec.headline)
    }
}
