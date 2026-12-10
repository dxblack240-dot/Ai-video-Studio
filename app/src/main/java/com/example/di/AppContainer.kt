package com.example.di

import android.content.Context
import com.aistudio.aivideostudio.aiproviders.CloudAiProxyClient
import com.aistudio.aivideostudio.aiproviders.VoiceboxClient
import com.aistudio.aivideostudio.aiproviders.DefaultAiProviderRegistry
import com.aistudio.aivideostudio.aiproviders.GeminiDirectorService
import com.aistudio.aivideostudio.aiproviders.GeminiImageService
import com.aistudio.aivideostudio.aiproviders.GeminiVoiceAndOfflineTtsService
import com.example.audio.AudioPreviewPlayer
import kotlinx.coroutines.tasks.await
import com.aistudio.aivideostudio.core.device.DeviceCapabilityProbe
import com.aistudio.aivideostudio.data.DataContainer
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineConfig
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TimelineTrack
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.TransitionSpec
import com.aistudio.aivideostudio.domain.model.TransitionType
import com.aistudio.aivideostudio.domain.repository.AiProviderRegistry
import com.aistudio.aivideostudio.domain.repository.PreferencesRepository
import com.aistudio.aivideostudio.domain.repository.ProjectRepository
import com.aistudio.aivideostudio.domain.repository.StyleRepository
import com.aistudio.aivideostudio.exportengine.StudioExportManager
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.filmstyles.FilmStylePresetMapper
import com.aistudio.aivideostudio.mediaimport.AssetStorageManager
import com.aistudio.aivideostudio.mediaimport.MediaImportManager
import com.aistudio.aivideostudio.videopreview.TimelineToCompositionMapper
import com.example.firebase.FirebaseAvailability
import com.example.firebase.FirestoreCloudSyncRepository
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    private val dataContainer by lazy { DataContainer(appContext) }

    val firestore: FirebaseFirestore? by lazy {
        FirebaseAvailability.firestoreOrNull(appContext)
    }

    val cloudSyncRepository: FirestoreCloudSyncRepository? by lazy {
        val db = firestore ?: return@lazy null
        val auth = FirebaseAvailability.authOrNull(appContext) ?: return@lazy null
        FirestoreCloudSyncRepository(db, auth)
    }

    val projectRepository: ProjectRepository
        get() = dataContainer.projectRepository

    val styleRepository: StyleRepository
        get() = dataContainer.styleRepository

    val preferencesRepository: PreferencesRepository
        get() = dataContainer.preferencesRepository

    val cloudAiProxyClient: CloudAiProxyClient by lazy {
        CloudAiProxyClient(
            context = appContext,
            idTokenProvider = {
                val user = FirebaseAvailability.authOrNull(appContext)?.currentUser ?: return@CloudAiProxyClient null
                runCatching { user.getIdToken(false).await()?.token }.getOrNull()
            }
        )
    }

    val aiProviderRegistry: AiProviderRegistry by lazy {
        DefaultAiProviderRegistry(appContext, cloudAiProxyClient)
    }

    val geminiDirectorService: GeminiDirectorService by lazy {
        GeminiDirectorService(appContext)
    }

    val geminiImageService: GeminiImageService by lazy {
        GeminiImageService(appContext)
    }

    val voiceboxClient: VoiceboxClient by lazy {
        VoiceboxClient(appContext)
    }

    val voiceTtsService: GeminiVoiceAndOfflineTtsService by lazy {
        GeminiVoiceAndOfflineTtsService(appContext, cloudAiProxyClient)
    }

    val audioPreviewPlayer: AudioPreviewPlayer by lazy {
        AudioPreviewPlayer(appContext)
    }

    val deviceCapabilityProbe: DeviceCapabilityProbe by lazy {
        DeviceCapabilityProbe(appContext)
    }

    val assetStorageManager: AssetStorageManager by lazy {
        AssetStorageManager(appContext)
    }

    val mediaImportManager: MediaImportManager by lazy {
        MediaImportManager(appContext)
    }

    val compositionMapper: TimelineToCompositionMapper by lazy {
        TimelineToCompositionMapper(assetStorageManager)
    }

    val exportManager: StudioExportManager by lazy {
        StudioExportManager(appContext)
    }

    fun createStarterDemoTimeline(): TimelineProject {
        val defaultStyle = BuiltInFilmStyleCatalog.allStyles.first()
        val nusantaraStyle = BuiltInFilmStyleCatalog.allStyles.firstOrNull { it.id == "style_15_nusantara_chronicle" }
            ?: defaultStyle
        val videoTrack = TimelineTrack(
            id = "track_video",
            type = TrackType.VIDEO,
            name = "Video / Visual",
            orderIndex = 0,
            clips = listOf(
                TimelineClip.ProceduralFilmClip(
                    id = "clip_intro",
                    label = "Scene 1: Golden Era",
                    styleId = defaultStyle.id,
                    sceneSpec = FilmStylePresetMapper.buildSceneSpecForStyle(
                        style = defaultStyle,
                        headline = "NUSANTARA CHRONICLE",
                        subtitle = "Mode A Procedural Cinema Preview",
                        seed = 101L
                    ).copy(
                        cameraMotion = CameraMotionSpec(CameraMotionType.SLOW_PUSH_IN, 0.45f)
                    ),
                    startTimeUs = 0L,
                    durationUs = 6_000_000L,
                    transitionOut = TransitionSpec(TransitionType.CROSSFADE, 500_000L)
                ),
                TimelineClip.ProceduralFilmClip(
                    id = "clip_act2",
                    label = "Scene 2: Maritime Fleet",
                    styleId = nusantaraStyle.id,
                    sceneSpec = FilmStylePresetMapper.buildSceneSpecForStyle(
                        style = nusantaraStyle,
                        headline = "Sumpah Palapa • 1336",
                        subtitle = "Archipelago Unification",
                        seed = 202L
                    ).copy(
                        cameraMotion = CameraMotionSpec(CameraMotionType.PAN_RIGHT, 0.5f)
                    ),
                    startTimeUs = 6_000_000L,
                    durationUs = 6_000_000L,
                    transitionIn = TransitionSpec(TransitionType.CROSSFADE, 500_000L)
                )
            )
        )
        val imageTrack = TimelineTrack(id = "track_image", type = TrackType.IMAGE, name = "Image Overlay", orderIndex = 1)
        val textTrack = TimelineTrack(
            id = "track_text",
            type = TrackType.TEXT_OVERLAY,
            name = "Text & Subtitles",
            orderIndex = 2,
            clips = listOf(
                TimelineClip.TextOverlayClip(
                    id = "sub_01",
                    label = "Di abad ke-14...",
                    text = "Di abad ke-14, Nusantara bersatu di bawah panji Majapahit.",
                    isSubtitle = true,
                    startTimeUs = 500_000L,
                    durationUs = 5_000_000L,
                    animation = TextAnimationType.FADE_UP
                ),
                TimelineClip.TextOverlayClip(
                    id = "sub_02",
                    label = "Armada laut berlayar...",
                    text = "Armada laut berlayar melintasi samudra membawa kejayaan.",
                    isSubtitle = true,
                    startTimeUs = 6_500_000L,
                    durationUs = 5_000_000L,
                    animation = TextAnimationType.FADE_UP
                )
            )
        )
        val voiceTrack = TimelineTrack(
            id = "track_voice",
            type = TrackType.VOICE_OVER,
            name = "Voice-Over",
            orderIndex = 3,
            clips = emptyList()
        )
        val musicTrack = TimelineTrack(
            id = "track_music",
            type = TrackType.MUSIC,
            name = "Music",
            orderIndex = 4,
            volume = 0.45f,
            clips = emptyList()
        )
        val sfxTrack = TimelineTrack(
            id = "track_sfx",
            type = TrackType.SFX,
            name = "Sound Effects",
            orderIndex = 5,
            clips = emptyList()
        )

        return TimelineProject(
            projectId = "proj_studio_01",
            title = "Majapahit Chronicle",
            config = TimelineConfig(width = 1280, height = 720, fps = 30),
            tracks = listOf(videoTrack, imageTrack, textTrack, voiceTrack, musicTrack, sfxTrack)
        )
    }
}
