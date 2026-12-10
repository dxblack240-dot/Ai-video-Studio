package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.AiProviderDescriptor
import com.aistudio.aivideostudio.domain.model.BillingTier
import com.aistudio.aivideostudio.domain.model.ProviderHealthResult
import com.aistudio.aivideostudio.domain.repository.AiProviderRegistry
import com.google.firebase.FirebaseApp

/**
 * Online-only AI Provider Registry for v2.1.
 * All offline/procedural AI providers have been removed; every provider requires
 * active internet connectivity and valid Firebase / backend proxy configuration.
 */
class DefaultAiProviderRegistry(
    private val context: Context,
    private val proxyClient: CloudAiProxyClient = CloudAiProxyClient(context)
) : AiProviderRegistry {

    private val providers: List<AiProviderDescriptor> = listOf(
        // Director / Script
        AiProviderDescriptor(
            id = "firebase_gemini_director",
            displayName = "Gemini 4 Hydrogen (Firebase AI Logic)",
            capability = AiCapability.DIRECTOR_SCRIPT,
            billingTier = BillingTier.FREE_APP_CHECK,
            requiresNetwork = true,
            costHint = "Firebase AI Logic (failover: Gemini 3.5 Flash-Lite)",
            notes = "Mesin utama naskah film, konsep video, dan storyboard JSON terstruktur."
        ),
        // Image
        AiProviderDescriptor(
            id = "firebase_nano_banana",
            displayName = "Gemini Nano Banana 2.1 (Image)",
            capability = AiCapability.IMAGE_GENERATION,
            billingTier = BillingTier.PAID_BLAZE,
            requiresNetwork = true,
            costHint = "Firebase Blaze Plan",
            notes = "Generasi gambar 1K/2K nyata untuk keyframe, konsep visual, dan overlay."
        ),
        // Video
        AiProviderDescriptor(
            id = "gemini_omni_video_proxy",
            displayName = "Gemini Omni Flash / Veo GA (via Proxy)",
            capability = AiCapability.VIDEO_GENERATION,
            billingTier = BillingTier.PAID_METERED,
            requiresNetwork = true,
            costHint = "Gemini API / Enterprise Proxy",
            notes = "Text-to-Video & Image-to-Video dengan audio native melalui backend proxy."
        ),
        AiProviderDescriptor(
            id = "runway_gen45_proxy",
            displayName = "Runway Gen-4 Turbo (via Proxy)",
            capability = AiCapability.VIDEO_GENERATION,
            billingTier = BillingTier.PAID_METERED,
            requiresNetwork = true,
            costHint = "Runway Developer API (credits/sec)",
            notes = "Text-to-Video & Image-to-Video asinkron (/v1/tasks) melalui backend proxy."
        ),
        AiProviderDescriptor(
            id = "kling_fal_proxy",
            displayName = "Kling v3 / fal.ai (via Proxy)",
            capability = AiCapability.VIDEO_GENERATION,
            billingTier = BillingTier.PAID_METERED,
            requiresNetwork = true,
            costHint = "Kling / fal.ai Serverless Proxy",
            notes = "Generasi video sinematik asinkron melalui backend proxy."
        ),
        // Voice TTS
        AiProviderDescriptor(
            id = "firebase_gemini_tts",
            displayName = "Gemini 3.8 Flash TTS",
            capability = AiCapability.VOICE_TTS,
            billingTier = BillingTier.FREE_APP_CHECK,
            requiresNetwork = true,
            costHint = "Firebase AI Logic",
            notes = "Narasi ekspresif Bahasa Indonesia & Inggris langsung melalui Firebase AI Logic."
        ),
        AiProviderDescriptor(
            id = "elevenlabs_tts_proxy",
            displayName = "ElevenLabs v4 Voice API (via Proxy)",
            capability = AiCapability.VOICE_TTS,
            billingTier = BillingTier.FREEMIUM_NON_COMMERCIAL,
            requiresNetwork = true,
            costHint = "ElevenLabs API (1 credit/char)",
            notes = "Suara karakter premium & multibahasa melalui backend proxy."
        ),
        AiProviderDescriptor(
            id = "voicebox_tts",
            displayName = "Voicebox AI Voice Studio (Server)",
            capability = AiCapability.VOICE_TTS,
            billingTier = BillingTier.FREE_APP_CHECK,
            requiresNetwork = true,
            costHint = "Self-Hosted / LAN / Cloud Server",
            notes = "Voice cloning zero-shot, Voice Design, & 9 engine TTS (Qwen3, Kokoro, Chatterbox, OmniVoice)."
        ),
        // Music
        AiProviderDescriptor(
            id = "lyria_3_5_proxy",
            displayName = "Google Lyria 3.5 Music API (via Proxy)",
            capability = AiCapability.MUSIC_GENERATION,
            billingTier = BillingTier.PAID_METERED,
            requiresNetwork = true,
            costHint = "~\$0.08 / track (44.1 kHz stereo)",
            notes = "Generasi musik orkestra, ambient, elektronik, dan sinematik nyata."
        ),
        // SFX
        AiProviderDescriptor(
            id = "elevenlabs_sfx_proxy",
            displayName = "ElevenLabs SFX v3 API (via Proxy)",
            capability = AiCapability.SOUND_EFFECTS,
            billingTier = BillingTier.FREEMIUM_NON_COMMERCIAL,
            requiresNetwork = true,
            costHint = "ElevenLabs eleven_text_to_sound_v3",
            notes = "Text-to-SFX foley, impact, whoosh, ambience, dan efek mekanis nyata."
        )
    )

    override fun getAllProviders(): List<AiProviderDescriptor> = providers

    override fun getProvidersFor(capability: AiCapability): List<AiProviderDescriptor> =
        providers.filter { it.capability == capability }

    override fun isNetworkOnline(): Boolean = OnlineAiUtils.isInternetAvailable(context)

    override fun isProviderConfigured(providerId: String, proxyBaseUrl: String): Boolean {
        return if (providerId.startsWith("firebase_")) {
            runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        } else {
            val trimmed = proxyBaseUrl.trim()
            trimmed.startsWith("https://") || trimmed.startsWith("http://")
        }
    }

    override suspend fun testProviderConnection(
        providerId: String,
        proxyBaseUrl: String
    ): ProviderHealthResult {
        val start = System.currentTimeMillis()
        providers.firstOrNull { it.id == providerId }
            ?: return ProviderHealthResult(providerId, false, 0L, "Provider tidak dikenal.")

        if (!isNetworkOnline()) {
            return ProviderHealthResult(
                providerId = providerId,
                isReady = false,
                latencyMs = System.currentTimeMillis() - start,
                statusMessage = "Tidak ada koneksi internet aktif."
            )
        }

        if (providerId.startsWith("firebase_")) {
            val initialized = isProviderConfigured(providerId, proxyBaseUrl)
            return ProviderHealthResult(
                providerId = providerId,
                isReady = initialized,
                latencyMs = System.currentTimeMillis() - start,
                statusMessage = if (initialized) {
                    "Firebase AI Logic + App Check aktif & online."
                } else {
                    "Firebase belum dikonfigurasi (google-services.json tidak tersedia)."
                }
            )
        }

        if (!isProviderConfigured(providerId, proxyBaseUrl)) {
            return ProviderHealthResult(
                providerId = providerId,
                isReady = false,
                latencyMs = System.currentTimeMillis() - start,
                statusMessage = "Backend Proxy URL belum dikonfigurasi di Settings."
            )
        }

        val (ok, msg) = proxyClient.pingHealth(proxyBaseUrl)
        return ProviderHealthResult(
            providerId = providerId,
            isReady = ok,
            latencyMs = System.currentTimeMillis() - start,
            statusMessage = msg
        )
    }
}
