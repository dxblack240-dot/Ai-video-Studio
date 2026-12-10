package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.aistudio.aivideostudio.aiproviders.DefaultAiProviderRegistry
import com.aistudio.aivideostudio.designsystem.theme.AiVideoStudioTheme
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.BillingTier
import com.aistudio.aivideostudio.domain.model.VoiceboxHealthInfo
import com.aistudio.aivideostudio.domain.model.VoiceboxProfile
import com.aistudio.aivideostudio.domain.repository.StudioSettings
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.example.ui.screens.AiVideoGeneratorScreen
import com.example.ui.screens.MusicStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SoundEffectsScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.VoiceboxScreen
import com.example.viewmodel.ImageGenUiState
import com.example.viewmodel.MusicGenUiState
import com.example.viewmodel.SfxGenUiState
import com.example.viewmodel.VideoGenUiState
import com.example.viewmodel.VoiceGenUiState
import com.example.viewmodel.VoiceboxUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class OnlineOnlyV21RobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `billing tier no longer contains OFFLINE_FREE and all providers require network including voicebox`() = runTest {
        val tiers = BillingTier.entries.map { it.name }
        assertFalse(tiers.contains("OFFLINE_FREE"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val registry = DefaultAiProviderRegistry(context)
        val providers = registry.getAllProviders()
        assertEquals(10, providers.size)
        assertTrue(providers.all { it.requiresNetwork })
        assertTrue(providers.any { it.id == "voicebox_tts" && it.capability == AiCapability.VOICE_TTS })
        assertFalse(registry.isProviderConfigured("gemini_omni_video_proxy", ""))
        assertTrue(registry.isProviderConfigured("gemini_omni_video_proxy", "https://proxy.example.com"))
    }

    @Test
    fun `ai video generator screen displays online provider selector and cancel button when generating`() {
        var cancelled = false
        val registry = DefaultAiProviderRegistry(ApplicationProvider.getApplicationContext())
        val videoProviders = registry.getProvidersFor(AiCapability.VIDEO_GENERATION)

        composeTestRule.setContent {
            AiVideoStudioTheme {
                AiVideoGeneratorScreen(
                    videoProviders = videoProviders,
                    activeStyle = BuiltInFilmStyleCatalog.allStyles.first(),
                    imageGenState = ImageGenUiState.Idle,
                    videoGenState = VideoGenUiState.Loading(45, "Rendering cloud video..."),
                    onGenerateKeyframe = { _, _, _ -> },
                    onAddImageToTimeline = { _, _ -> },
                    onGenerateVideo = { _, _, _, _, _ -> },
                    onCancelVideoGeneration = { cancelled = true },
                    onAddVideoToTimeline = { _, _ -> },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("AI Video & Image Studio").assertIsDisplayed()
        composeTestRule.onNodeWithText("Batalkan Generasi").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `voice music and sfx studio screens render online headers`() {
        val screen = androidx.compose.runtime.mutableIntStateOf(0)
        composeTestRule.setContent {
            AiVideoStudioTheme {
                when (screen.intValue) {
                    0 -> VoiceStudioScreen(
                        voiceGenState = VoiceGenUiState.Idle,
                        playingPreviewUri = null,
                        onTogglePreview = {},
                        onSynthesizeVoice = { _, _, _, _, _, _ -> },
                        onOpenEditor = {},
                        onBack = {}
                    )
                    1 -> MusicStudioScreen(
                        musicGenState = MusicGenUiState.Idle,
                        playingPreviewUri = null,
                        onTogglePreview = {},
                        onGenerateMusic = { _, _, _, _, _ -> },
                        onAddMusicToTimeline = { _, _ -> },
                        onBack = {}
                    )
                    else -> SoundEffectsScreen(
                        sfxGenState = SfxGenUiState.Idle,
                        playingPreviewUri = null,
                        onTogglePreview = {},
                        onGenerateSfx = { _, _, _ -> },
                        onAddSfxToTimeline = { _, _ -> },
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("AI Voice Studio").assertIsDisplayed()

        screen.intValue = 1
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("AI Music Studio").assertIsDisplayed()

        screen.intValue = 2
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("AI Sound Effects").assertIsDisplayed()
    }

    @Test
    fun `voicebox screen renders server controls, profiles, and speech synthesis`() {
        var savedUrl = ""
        var generatedProfileId = ""

        composeTestRule.setContent {
            AiVideoStudioTheme {
                VoiceboxScreen(
                    uiState = VoiceboxUiState(
                        serverUrl = "http://192.168.1.50:17493",
                        health = VoiceboxHealthInfo(isReachable = true, status = "ok", detail = "cuda"),
                        profiles = listOf(
                            VoiceboxProfile(id = "prof_1", name = "Narator Epik", language = "en", voiceType = "cloned")
                        ),
                        selectedProfileId = "prof_1"
                    ),
                    playingPreviewUri = null,
                    onSaveServerUrl = { savedUrl = it },
                    onTestAndRefresh = {},
                    onSelectProfile = {},
                    onCreateProfile = { _, _, _, _, _, _ -> },
                    onUploadSample = { _, _, _ -> },
                    onDeleteProfile = {},
                    onGenerateSpeech = { pid, _, _, _, _ -> generatedProfileId = pid },
                    onTogglePreview = {},
                    onAddToTimeline = {},
                    onOpenEditor = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Voicebox AI Voice Studio").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voicebox_save_url_button").assertIsDisplayed().performClick()
        assertEquals("http://192.168.1.50:17493", savedUrl)

        composeTestRule.onNodeWithTag("voicebox_generate_button").performScrollTo().performClick()
        assertEquals("prof_1", generatedProfileId)
    }

    @Test
    fun `settings screen saves backend proxy and voicebox urls`() {
        var savedProxy = ""
        var savedVoicebox = ""
        composeTestRule.setContent {
            AiVideoStudioTheme {
                SettingsScreen(
                    settings = StudioSettings(
                        proxyBaseUrl = "https://initial.example.com",
                        voiceboxBaseUrl = "http://192.168.1.50:17493"
                    ),
                    providers = emptyList(),
                    healthResults = emptyMap(),
                    signedInDisplayName = "Creator",
                    signedInEmail = null,
                    isLocalMode = true,
                    isCloudAuthAvailable = false,
                    onSignOut = {},
                    onUpdateProxyUrl = { savedProxy = it },
                    onUpdateVoiceboxUrl = { savedVoicebox = it },
                    onToggleAutoDuck = {},
                    onSelectProvider = { _, _ -> },
                    onTestProvider = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_save_proxy_button").assertIsDisplayed().performClick()
        assertEquals("https://initial.example.com", savedProxy)

        composeTestRule.onNodeWithTag("settings_save_voicebox_button").assertIsDisplayed().performClick()
        assertEquals("http://192.168.1.50:17493", savedVoicebox)
    }
}
