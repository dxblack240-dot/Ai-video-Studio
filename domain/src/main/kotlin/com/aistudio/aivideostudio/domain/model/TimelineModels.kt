package com.aistudio.aivideostudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class TimelineProject(
    val projectId: String,
    val title: String,
    val config: TimelineConfig = TimelineConfig(),
    val tracks: List<TimelineTrack> = defaultStudioTracks(),
    val masterAudio: MasterAudioSettings = MasterAudioSettings()
) {
    val totalDurationUs: Long
        get() = tracks.flatMap { it.clips }.maxOfOrNull { it.startTimeUs + it.durationUs } ?: 0L
}

fun defaultStudioTracks(): List<TimelineTrack> = listOf(
    TimelineTrack(id = "track_video", type = TrackType.VIDEO, name = "Video / Visual", orderIndex = 0),
    TimelineTrack(id = "track_image", type = TrackType.IMAGE, name = "Image Overlay", orderIndex = 1),
    TimelineTrack(id = "track_text", type = TrackType.TEXT_OVERLAY, name = "Text & Subtitles", orderIndex = 2),
    TimelineTrack(id = "track_voice", type = TrackType.VOICE_OVER, name = "Voice-Over", orderIndex = 3),
    TimelineTrack(id = "track_music", type = TrackType.MUSIC, name = "Music", orderIndex = 4, volume = 0.45f),
    TimelineTrack(id = "track_sfx", type = TrackType.SFX, name = "Sound Effects", orderIndex = 5, volume = 0.8f)
)

@Serializable
data class TimelineConfig(
    val width: Int = 1280,
    val height: Int = 720,
    val fps: Int = 30,
    val sampleRateHz: Int = 48_000
)

@Serializable
enum class TrackType {
    VIDEO,
    IMAGE,
    PROCEDURAL,
    TEXT_OVERLAY,
    SUBTITLE,
    VOICE_OVER,
    MUSIC,
    SFX
}

@Serializable
data class TimelineTrack(
    val id: String,
    val type: TrackType,
    val name: String,
    val orderIndex: Int,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val volume: Float = 1.0f,
    val clips: List<TimelineClip> = emptyList()
)

@Serializable
data class VideoTransform(
    val scale: Float = 1.0f,
    val rotationDegrees: Float = 0f,
    val offsetXNormalized: Float = 0f,
    val offsetYNormalized: Float = 0f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f
)

@Serializable
data class ColorAdjustment(
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0f,
    val vignette: Float = 0f,
    val filmGrain: Float = 0f
)

@Serializable
enum class TransitionType {
    NONE,
    CROSSFADE,
    DIP_TO_BLACK,
    SLIDE_LEFT,
    ZOOM_IN,
    GLITCH_FLASH
}

@Serializable
data class TransitionSpec(
    val type: TransitionType = TransitionType.CROSSFADE,
    val durationUs: Long = 500_000L
)

@Serializable
enum class CameraMotionType {
    STATIC,
    SLOW_PUSH_IN,
    ZOOM_IN,
    PULL_OUT,
    PAN_LEFT,
    PAN_RIGHT,
    HANDHELD_DRIFT,
    ORBIT_SWEEP
}

@Serializable
data class CameraMotionSpec(
    val type: CameraMotionType = CameraMotionType.SLOW_PUSH_IN,
    val intensity: Float = 0.35f
)

@Serializable
enum class TextAnimationType(val label: String) {
    NONE("Static"),
    FADE_UP("Fade Up"),
    TYPEWRITER("Typewriter"),
    KINETIC_POP("Kinetic Pop"),
    SLIDE_IN_LEFT("Slide Wipe"),
    WORD_REVEAL("Word Reveal")
}

@Serializable
enum class ProceduralBackgroundMode(val id: String, val label: String) {
    GRADIENT_ORBS("GRADIENT_ORBS", "Gradient Orbs"),
    AURORA_WAVES("AURORA_WAVES", "Aurora Waves"),
    CYBER_GRID("CYBER_GRID", "Cyber Grid"),
    STARFIELD_WARP("STARFIELD_WARP", "Starfield Warp"),
    DUOTONE_RAYS("DUOTONE_RAYS", "Duotone Rays"),
    INK_WASH_LAYERS("INK_WASH_LAYERS", "Ink Wash"),
    GEOMETRIC_KINETICS("GEOMETRIC_KINETICS", "Swiss Geometric"),
    NOIR_SPOTLIGHT("NOIR_SPOTLIGHT", "Noir Spotlight");

    companion object {
        fun fromId(raw: String): ProceduralBackgroundMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: GRADIENT_ORBS
    }
}

@Serializable
enum class VisualMotif(val id: String, val label: String) {
    NONE("NONE", "Clean Frame"),
    CINEMATIC_BARS("CINEMATIC_BARS", "2.39:1 Letterbox"),
    HUD_RETICLE("HUD_RETICLE", "HUD Reticle"),
    GLOW_FRAME("GLOW_FRAME", "Neon Frame"),
    MINIMAL_RULE("MINIMAL_RULE", "Editorial Rule");

    companion object {
        fun fromId(raw: String): VisualMotif =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CINEMATIC_BARS
    }
}

@Serializable
data class TextOverlayStyle(
    val fontSizeSp: Float = 28f,
    val colorHex: Long = 0xFFFFFFFF,
    val backgroundColorHex: Long = 0xAA0A0B0F,
    val positionXNormalized: Float = 0.5f,
    val positionYNormalized: Float = 0.84f,
    val bold: Boolean = true,
    val shadowEnabled: Boolean = true
)

@Serializable
data class ProceduralSceneSpec(
    val headline: String,
    val subtitle: String = "",
    val backgroundMode: String = ProceduralBackgroundMode.GRADIENT_ORBS.id,
    val particleDensity: Float = 0.5f,
    val cameraMotion: CameraMotionSpec = CameraMotionSpec(),
    val primaryColorHex: Long = 0xFFF59E0B,
    val secondaryColorHex: Long = 0xFF22D3EE,
    val backgroundColorHex: Long = 0xFF0A0B0F,
    val seed: Long = 42L,
    val textAnimation: TextAnimationType = TextAnimationType.FADE_UP,
    val visualMotif: String = VisualMotif.CINEMATIC_BARS.id,
    val grainStrength: Float = 0.25f,
    val vignetteStrength: Float = 0.55f,
    val anamorphicFlare: Boolean = false
)

@Serializable
data class MasterAudioSettings(
    val masterVolume: Float = 1.0f,
    val autoDuckMusicOnVoice: Boolean = true,
    val duckingGain: Float = 0.35f
)

@Serializable
sealed interface TimelineClip {
    val id: String
    val label: String
    val startTimeUs: Long
    val durationUs: Long
    val sourceInUs: Long
    val sourceOutUs: Long

    @Serializable
    data class VideoClip(
        override val id: String,
        override val label: String,
        val assetId: String,
        val localUri: String,
        override val startTimeUs: Long,
        override val durationUs: Long,
        override val sourceInUs: Long = 0L,
        override val sourceOutUs: Long = durationUs,
        val speed: Float = 1.0f,
        val transform: VideoTransform = VideoTransform(),
        val colorAdjustment: ColorAdjustment = ColorAdjustment(),
        val filterId: String? = null,
        val transitionIn: TransitionSpec? = null,
        val transitionOut: TransitionSpec? = null,
        val audioVolume: Float = 1.0f
    ) : TimelineClip

    @Serializable
    data class ImageClip(
        override val id: String,
        override val label: String,
        val assetId: String,
        val localUri: String,
        override val startTimeUs: Long,
        override val durationUs: Long,
        override val sourceInUs: Long = 0L,
        override val sourceOutUs: Long = durationUs,
        val transform: VideoTransform = VideoTransform(),
        val kenBurnsMotion: CameraMotionSpec = CameraMotionSpec(),
        val colorAdjustment: ColorAdjustment = ColorAdjustment(),
        val transitionIn: TransitionSpec? = null,
        val transitionOut: TransitionSpec? = null
    ) : TimelineClip

    @Serializable
    data class ProceduralFilmClip(
        override val id: String,
        override val label: String,
        val styleId: String,
        val sceneSpec: ProceduralSceneSpec,
        override val startTimeUs: Long,
        override val durationUs: Long,
        override val sourceInUs: Long = 0L,
        override val sourceOutUs: Long = durationUs,
        val renderedCachePath: String? = null,
        val transitionIn: TransitionSpec? = null,
        val transitionOut: TransitionSpec? = null
    ) : TimelineClip

    @Serializable
    data class TextOverlayClip(
        override val id: String,
        override val label: String,
        val text: String,
        val isSubtitle: Boolean = false,
        override val startTimeUs: Long,
        override val durationUs: Long,
        override val sourceInUs: Long = 0L,
        override val sourceOutUs: Long = durationUs,
        val style: TextOverlayStyle = TextOverlayStyle(),
        val animation: TextAnimationType = TextAnimationType.FADE_UP
    ) : TimelineClip

    @Serializable
    data class AudioClip(
        override val id: String,
        override val label: String,
        val assetId: String,
        val localUri: String,
        override val startTimeUs: Long,
        override val durationUs: Long,
        override val sourceInUs: Long = 0L,
        override val sourceOutUs: Long = durationUs,
        val gain: Float = 1.0f,
        val fadeInUs: Long = 200_000L,
        val fadeOutUs: Long = 300_000L,
        val duckingEnabled: Boolean = false,
        val waveformPeaks: List<Float> = emptyList()
    ) : TimelineClip
}
