package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.aistudio.aivideostudio.aiproviders.DefaultAiProviderRegistry
import com.aistudio.aivideostudio.aiproviders.GeminiAiExecutor
import com.aistudio.aivideostudio.aiproviders.GeminiDirectorService
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ProductionMode
import com.example.ai.configureAppCheck
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase5AiIntegrationRobolectricTest {

    @Test
    fun `transient failover policy retries 429 503 504 resource exhausted but never 403 appcheck or 400`() {
        assertTrue(GeminiAiExecutor.isTransientServerMessage("HTTP 429 Too Many Requests"))
        assertTrue(GeminiAiExecutor.isTransientServerMessage("503 Service Unavailable"))
        assertTrue(GeminiAiExecutor.isTransientServerMessage("504 Gateway Timeout"))
        assertTrue(GeminiAiExecutor.isTransientServerMessage("RESOURCE_EXHAUSTED on backend"))
        assertTrue(GeminiAiExecutor.isTransientServerMessage("Model overloaded due to high demand"))

        assertFalse(GeminiAiExecutor.isTransientServerMessage("403 App Check token rejected"))
        assertFalse(GeminiAiExecutor.isTransientServerMessage("HTTP 400 Bad Request: schema mismatch"))
        assertFalse(GeminiAiExecutor.isTransientServerMessage("401 Unauthorized"))
        assertFalse(GeminiAiExecutor.isTransientAiFailure(IllegalStateException("Generic parse failure")))
    }

    @Test
    fun `director service parses strict structured json into StoryboardProject cleanly`() {
        val service = GeminiDirectorService()
        val sampleJson = """
            {
              "filmTitle": "Kejayaan Majapahit",
              "logline": "Epik maritim Nusantara menuju puncak kejayaan.",
              "scenes": [
                {
                  "title": "Fajar di Pelabuhan Tuban",
                  "narrationText": "Di ufuk timur, armada Nusantara mulai berlayar.",
                  "visualPrompt": "Golden sunrise over wooden galleons anchored at ancient Javanese harbor",
                  "cameraMovement": "ORBIT_SWEEP",
                  "durationSec": 12,
                  "sfxCue": "Deep Ocean Swell"
                },
                {
                  "title": "Sumpah Palapa",
                  "narrationText": "Persatuan pulau-pulau di bawah tekad yang tak tergoyahkan.",
                  "visualPrompt": "Dramatic torchlit royal hall with amber dust motes",
                  "cameraMovement": "UNKNOWN_FALLBACK_TEST",
                  "durationSec": 99
                }
              ]
            }
        """.trimIndent()

        val project = service.parseStoryboardJson(
            rawJson = sampleJson,
            userPrompt = "Sejarah Majapahit",
            languageCode = "id",
            narratorGender = "male",
            musicMood = "Dramatic Orchestral",
            activeStyleId = "style_01_amber_anamorphic"
        )

        assertEquals("Kejayaan Majapahit", project.filmTitle)
        assertEquals(2, project.scenes.size)
        assertEquals(CameraMotionType.ORBIT_SWEEP, project.scenes[0].cameraMovement)
        assertEquals(12_000_000L, project.scenes[0].durationUs)
        assertEquals("Deep Ocean Swell", project.scenes[0].sfxCue)
        // Unknown camera falls back cleanly to SLOW_PUSH_IN; duration clamped <= 25s
        assertEquals(CameraMotionType.SLOW_PUSH_IN, project.scenes[1].cameraMovement)
        assertEquals(25_000_000L, project.scenes[1].durationUs)
        assertEquals(ProductionMode.CODE_BASED_FILM, project.scenes[0].mode)
    }

    @Test(expected = SerializationException::class)
    fun `director service rejects malformed non-json output without silent fallback`() {
        val service = GeminiDirectorService()
        service.parseStoryboardJson(
            rawJson = "```json\nnot valid json\n```",
            userPrompt = "Test",
            languageCode = "en",
            narratorGender = "female",
            musicMood = "Ambient",
            activeStyleId = "style_01_amber_anamorphic"
        )
    }

    @Test
    fun `provider registry lists online-only capabilities with zero offline providers`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val registry = DefaultAiProviderRegistry(context)
        val all = registry.getAllProviders()

        assertEquals(10, all.size)
        assertTrue(all.all { it.requiresNetwork })
        assertTrue(all.any { it.capability == AiCapability.DIRECTOR_SCRIPT && it.id == "firebase_gemini_director" })
        assertTrue(all.any { it.capability == AiCapability.IMAGE_GENERATION && it.id == "firebase_nano_banana" })
        assertTrue(all.any { it.capability == AiCapability.VOICE_TTS && it.id == "firebase_gemini_tts" })
        assertTrue(all.any { it.capability == AiCapability.VOICE_TTS && it.id == "elevenlabs_tts_proxy" })
        assertTrue(all.any { it.capability == AiCapability.VOICE_TTS && it.id == "voicebox_tts" })
        assertTrue(all.any { it.capability == AiCapability.VIDEO_GENERATION && it.id == "gemini_omni_video_proxy" })
        assertTrue(all.any { it.capability == AiCapability.VIDEO_GENERATION && it.id == "runway_gen45_proxy" })
        assertTrue(all.any { it.capability == AiCapability.VIDEO_GENERATION && it.id == "kling_fal_proxy" })
        assertTrue(all.any { it.capability == AiCapability.MUSIC_GENERATION && it.id == "lyria_3_5_proxy" })
        assertTrue(all.any { it.capability == AiCapability.SOUND_EFFECTS && it.id == "elevenlabs_sfx_proxy" })

        assertFalse(all.any { it.id == "offline_demo_director" })
        assertFalse(all.any { it.id == "native_code_film_mode_a" })
        assertFalse(all.any { it.id == "local_ambient_synth" })
        assertFalse(all.any { it.id == "local_pcm_sfx_synth" })

        assertFalse(registry.isProviderConfigured("gemini_omni_video_proxy", ""))
        assertTrue(registry.isProviderConfigured("gemini_omni_video_proxy", "https://api.example.com"))
    }

    @Test
    fun `configureAppCheck persists debug token synchronously when provided via launch intent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // google-services.json tidak selalu ada (mis. di CI), jadi sediakan konfigurasi Firebase
        // palsu khusus test agar FirebaseApp tetap terinisialisasi.
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "test-debug-token-1234")
        configureAppCheck(context, intent)

        assertTrue(FirebaseApp.getApps(context).isNotEmpty())
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        assertEquals(
            "test-debug-token-1234",
            prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
        )
    }
}
