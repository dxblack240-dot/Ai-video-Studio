package com.aistudio.aivideostudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AspectRatioPreset(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    LANDSCAPE_16_9("16:9 Cinema", 16, 9),
    PORTRAIT_9_16("9:16 Reels/Shorts", 9, 16),
    SQUARE_1_1("1:1 Square", 1, 1)
}

@Serializable
enum class ResolutionPreset(val label: String, val shortEdgePx: Int, val bitrateBps: Int) {
    SD_480P("480p Fast", 480, 2_500_000),
    HD_720P("720p Balanced", 720, 5_000_000),
    FHD_1080P("1080p Studio", 1080, 10_000_000),
    UHD_4K("4K Ultra", 2160, 24_000_000)
}

@Serializable
enum class FpsPreset(val fps: Int, val label: String) {
    FPS_24(24, "24 fps (Film)"),
    FPS_25(25, "25 fps (PAL)"),
    FPS_30(30, "30 fps (Standard)"),
    FPS_60(60, "60 fps (Smooth)")
}

@Serializable
enum class ProjectStatus {
    DRAFT,
    GENERATING,
    READY,
    EXPORTING
}

@Serializable
data class VideoProjectSummary(
    val id: String,
    val title: String,
    val aspectRatio: AspectRatioPreset,
    val resolution: ResolutionPreset,
    val fps: Int,
    val activeStyleId: String?,
    val durationUs: Long,
    val status: ProjectStatus,
    val updatedAtEpochMs: Long,
    val clipCount: Int = 0
)

@Serializable
enum class ProductionMode {
    CODE_BASED_FILM,
    GENERATIVE_AI_VIDEO,
    HYBRID_MIX
}

@Serializable
data class StoryboardScene(
    val id: String,
    val sceneIndex: Int,
    val title: String,
    val narrationText: String,
    val visualPrompt: String,
    val cameraMovement: CameraMotionType = CameraMotionType.SLOW_PUSH_IN,
    val styleSlug: String = "cinematic_noir_amber",
    val durationUs: Long = 5_000_000L,
    val mode: ProductionMode = ProductionMode.CODE_BASED_FILM,
    val sfxCue: String = "",
    val isGenerated: Boolean = false,
    val backgroundMode: String = ProceduralBackgroundMode.GRADIENT_ORBS.id,
    val textAnimation: TextAnimationType = TextAnimationType.FADE_UP,
    val visualMotif: String = VisualMotif.CINEMATIC_BARS.id
)

@Serializable
data class StoryboardProject(
    val id: String,
    val userPrompt: String,
    val filmTitle: String,
    val logline: String,
    val languageCode: String = "id",
    val narratorGender: String = "male",
    val musicMood: String = "Dramatic Orchestral",
    val scenes: List<StoryboardScene> = emptyList()
)

enum class AiCapability {
    DIRECTOR_SCRIPT,
    IMAGE_GENERATION,
    VIDEO_GENERATION,
    VOICE_TTS,
    MUSIC_GENERATION,
    SOUND_EFFECTS
}

enum class BillingTier(val label: String) {
    FREE_APP_CHECK("Free Tier (App Check)"),
    FREEMIUM_NON_COMMERCIAL("Free Tier (Non-Commercial)"),
    PAID_BLAZE("Paid (Blaze Plan)"),
    PAID_METERED("Paid (Pay-per-use API)")
}

@Serializable
enum class AiQualityPreset(val label: String) {
    STANDARD("Standard (Fast)"),
    HIGH("High Quality")
}

data class AiProviderDescriptor(
    val id: String,
    val displayName: String,
    val capability: AiCapability,
    val billingTier: BillingTier,
    val requiresNetwork: Boolean,
    val supportsIndonesian: Boolean = true,
    val costHint: String,
    val notes: String
)

data class ProviderHealthResult(
    val providerId: String,
    val isReady: Boolean,
    val latencyMs: Long,
    val statusMessage: String
)

data class DeviceHardwareProfile(
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val maxSupportedFps: Int,
    val supports4kExport: Boolean,
    val supports60FpsExport: Boolean,
    val supportsHevc: Boolean,
    val totalRamMb: Long,
    val recommendedResolution: ResolutionPreset,
    val recommendedFps: FpsPreset
)

@Serializable
data class VoiceboxProfile(
    val id: String,
    val name: String,
    val description: String? = null,
    val language: String = "en",
    val voiceType: String = "cloned",
    val defaultEngine: String? = null
)

@Serializable
data class VoiceboxGenerationResult(
    val generationId: String,
    val profileId: String,
    val text: String,
    val language: String,
    val localAudioFilePath: String,
    val durationMs: Long,
    val waveformPeaks: List<Float> = emptyList(),
    val engine: String? = null
)

data class VoiceboxHealthInfo(
    val isReachable: Boolean,
    val status: String,
    val gpuAvailable: Boolean = false,
    val modelLoaded: Boolean = false,
    val detail: String = ""
)
