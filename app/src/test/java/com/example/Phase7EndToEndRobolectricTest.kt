package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.aistudio.aivideostudio.designsystem.theme.AiVideoStudioTheme
import com.aistudio.aivideostudio.domain.model.DeviceHardwareProfile
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.defaultStudioTracks
import com.aistudio.aivideostudio.exportengine.ExportProgressState
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.videopreview.StudioCompositionPlayerController
import com.example.navigation.StudioRoute
import com.example.ui.screens.AiDirectorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.VideoEditorScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase7EndToEndRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val lazyListMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)

    private fun scrollLazyListToTag(tag: String) {
        composeTestRule.onAllNodes(lazyListMatcher).onFirst()
            .performScrollToNode(hasTestTag(tag))
        composeTestRule.waitForIdle()
    }

    private fun scrollLazyListToText(text: String) {
        composeTestRule.onAllNodes(lazyListMatcher).onFirst()
            .performScrollToNode(hasText(text))
        composeTestRule.waitForIdle()
    }

    private fun sampleHardwareProfile() = DeviceHardwareProfile(
        totalRamMb = 8192,
        maxSupportedWidth = 3840,
        maxSupportedHeight = 2160,
        maxSupportedFps = 60,
        supportsHevc = true,
        supports4kExport = true,
        supports60FpsExport = true,
        recommendedResolution = ResolutionPreset.FHD_1080P,
        recommendedFps = FpsPreset.FPS_30
    )

    private fun sampleProceduralProject(): Pair<TimelineProject, TimelineClip.ProceduralFilmClip> {
        val procClip = TimelineClip.ProceduralFilmClip(
            id = "proc_e2e_1",
            label = "Majapahit Opening",
            styleId = BuiltInFilmStyleCatalog.allStyles.first().id,
            sceneSpec = ProceduralSceneSpec(
                headline = "Nusantara Rising",
                subtitle = "Golden Age of Majapahit",
                backgroundMode = ProceduralBackgroundMode.GRADIENT_ORBS.id
            ),
            startTimeUs = 0L,
            durationUs = 4_000_000L
        )
        val project = TimelineProject(
            projectId = "proj_e2e_1",
            title = "Majapahit Chronicle",
            tracks = defaultStudioTracks().map { track ->
                if (track.type == TrackType.VIDEO) track.copy(clips = listOf(procClip)) else track
            }
        )
        return project to procClip
    }

    @Test
    fun `home screen renders hero, studio tiles, and navigates cleanly`() {
        val (project, _) = sampleProceduralProject()
        val navigatedRoutes = mutableListOf<StudioRoute>()

        composeTestRule.setContent {
            AiVideoStudioTheme {
                HomeScreen(
                    activeProject = project,
                    hardwareProfile = sampleHardwareProfile(),
                    styleCount = BuiltInFilmStyleCatalog.allStyles.size,
                    onNavigate = { navigatedRoutes.add(it) }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("AI VIDEO STUDIO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hero_open_director_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("home_settings_button").assertIsDisplayed().performClick()

        scrollLazyListToTag("tile_video_editor")
        composeTestRule.onNodeWithTag("tile_ai_director").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("tile_video_editor").assertIsDisplayed().performClick()

        assertEquals(
            listOf(
                StudioRoute.AiDirector,
                StudioRoute.Settings,
                StudioRoute.AiDirector,
                StudioRoute.VideoEditor
            ),
            navigatedRoutes
        )
    }

    @Test
    fun `ai director screen invokes generation and displays retry and offline fallback controls`() {
        var generateClicked = false
        var offlineFallbackClicked = false
        var errorState by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            AiVideoStudioTheme {
                AiDirectorScreen(
                    storyboard = null,
                    isBusy = false,
                    streamStatus = null,
                    errorMessage = errorState,
                    onGenerateStoryboard = { _, _, _, _, _ ->
                        generateClicked = true
                        errorState = "Temporary cloud network error"
                    },
                    onRetryOffline = { _, _, _, _, _ ->
                        offlineFallbackClicked = true
                    },
                    onUpdateScene = { _, _, _, _ -> },
                    onRegenerateScene = {},
                    onSendToTimeline = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("director_prompt_input").assertIsDisplayed()
        scrollLazyListToTag("director_generate_storyboard_button")
        composeTestRule.onNodeWithTag("director_generate_storyboard_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(generateClicked)

        scrollLazyListToTag("director_offline_fallback_button")
        composeTestRule.onNodeWithTag("director_retry_gemini_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("director_offline_fallback_button")
            .assertIsDisplayed()
            .performClick()

        assertTrue(offlineFallbackClicked)
    }

    @Test
    fun `video editor screen supports transport, split, Lemo Code Film inspector, and export navigation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val playerController = StudioCompositionPlayerController(context)
        val (project, procClip) = sampleProceduralProject()
        var playToggled = false
        var splitTriggered = false
        var exportOpened = false
        var updatedSpec by mutableStateOf(procClip.sceneSpec)

        composeTestRule.setContent {
            AiVideoStudioTheme {
                VideoEditorScreen(
                    project = project,
                    activeStyle = BuiltInFilmStyleCatalog.allStyles.first(),
                    playheadUs = 1_200_000L,
                    isPlaying = false,
                    useHardwarePreview = false,
                    isPreparingPreview = false,
                    isImportingMedia = false,
                    compositionPlayerController = playerController,
                    selectedClipId = procClip.id,
                    selectedClip = procClip.copy(sceneSpec = updatedSpec),
                    canUndo = false,
                    canRedo = false,
                    onTogglePlay = { playToggled = true },
                    onToggleHardwarePreview = {},
                    onSeekUs = {},
                    onSelectClip = {},
                    onToggleTrackMute = {},
                    onSetTrackVolume = { _, _ -> },
                    onUndo = {},
                    onRedo = {},
                    onSplit = { splitTriggered = true },
                    onTrimDelta = { _, _ -> },
                    onCopy = {},
                    onPaste = {},
                    onDelete = {},
                    onSetSpeed = {},
                    onUpdateTransform = {},
                    onUpdateColor = {},
                    onSetTransition = {},
                    onAddText = { _, _ -> },
                    onUpdateText = {},
                    onUpdateProceduralSpec = { updatedSpec = it },
                    onImportMediaUri = { _, _, _ -> },
                    onOpenExport = { exportOpened = true },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_play_pause_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("editor_export_button").assertIsDisplayed().performClick()
        assertTrue(playToggled)
        assertTrue(exportOpened)

        scrollLazyListToTag("editor_split_button")
        composeTestRule.onNodeWithTag("editor_split_button").assertIsDisplayed().performClick()
        assertTrue(splitTriggered)

        scrollLazyListToText("Code Film")
        composeTestRule.onNodeWithText("Code Film").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        scrollLazyListToText(ProceduralBackgroundMode.CYBER_GRID.label)
        composeTestRule.onNodeWithText(ProceduralBackgroundMode.CYBER_GRID.label).performClick()
        composeTestRule.waitForIdle()

        assertEquals(ProceduralBackgroundMode.CYBER_GRID.id, updatedSpec.backgroundMode)
        playerController.release()
    }

    @Test
    fun `export screen starts native render and renders completion card cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val (project, _) = sampleProceduralProject()
        var exportState by mutableStateOf<ExportProgressState>(ExportProgressState.Idle)
        var exportStarted = false

        composeTestRule.setContent {
            AiVideoStudioTheme {
                ExportScreen(
                    project = project,
                    hardwareProfile = sampleHardwareProfile(),
                    selectedResolution = ResolutionPreset.FHD_1080P,
                    selectedFps = FpsPreset.FPS_30,
                    exportState = exportState,
                    onSelectResolution = {},
                    onSelectFps = {},
                    onStartExport = { _, _, _ ->
                        exportStarted = true
                        exportState = ExportProgressState.Completed(
                            contentUri = "content://media/external/video/media/42",
                            filePath = "/storage/emulated/0/Movies/AI Video Studio/majapahit_final.mp4",
                            fileSizeBytes = 6_291_456L,
                            durationMs = 4_000L
                        )
                    },
                    onCancelExport = {},
                    onResetExport = { exportState = ExportProgressState.Idle },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        scrollLazyListToTag("export_start_button")
        composeTestRule.onNodeWithTag("export_start_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(exportStarted)
        scrollLazyListToText("MP4 Render Complete!")
        composeTestRule.onNodeWithText("MP4 Render Complete!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play MP4").assertIsDisplayed()
    }
}
