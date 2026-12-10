package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import com.aistudio.aivideostudio.aiproviders.GeneratedImageResult
import com.aistudio.aivideostudio.aiproviders.GeneratedMusicResult
import com.aistudio.aivideostudio.aiproviders.GeneratedSfxResult
import com.aistudio.aivideostudio.aiproviders.GeneratedSpeechResult
import com.aistudio.aivideostudio.aiproviders.GeneratedVideoResult
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.AiQualityPreset
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ColorAdjustment
import com.aistudio.aivideostudio.domain.model.DeviceHardwareProfile
import com.aistudio.aivideostudio.domain.model.FilmStyleCategory
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.ProductionMode
import com.aistudio.aivideostudio.domain.model.ProviderHealthResult
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.model.StoryboardProject
import com.aistudio.aivideostudio.domain.model.StoryboardScene
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineConfig
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TrackType
import com.aistudio.aivideostudio.domain.model.TransitionSpec
import com.aistudio.aivideostudio.domain.model.TransitionType
import com.aistudio.aivideostudio.domain.model.VideoProjectSummary
import com.aistudio.aivideostudio.domain.model.VoiceboxGenerationResult
import com.aistudio.aivideostudio.domain.model.VoiceboxHealthInfo
import com.aistudio.aivideostudio.domain.model.VoiceboxProfile
import com.aistudio.aivideostudio.domain.model.VideoTransform
import com.aistudio.aivideostudio.domain.model.VisualMotif
import com.aistudio.aivideostudio.domain.model.defaultStudioTracks
import com.aistudio.aivideostudio.domain.repository.StudioSettings
import com.aistudio.aivideostudio.exportengine.ExportConfigRequest
import com.aistudio.aivideostudio.exportengine.ExportProgressState
import com.aistudio.aivideostudio.filmstyles.FilmStylePresetMapper
import com.aistudio.aivideostudio.timeline.TimelineController
import com.aistudio.aivideostudio.videopreview.StudioCompositionPlayerController
import com.example.di.AppContainer
import com.example.firebase.CloudVideoProject
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface CloudUiState<out T> {
    data object Idle : CloudUiState<Nothing>
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val result: GeneratedImageResult) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

data class VoiceboxUiState(
    val serverUrl: String = "",
    val health: VoiceboxHealthInfo? = null,
    val profiles: List<VoiceboxProfile> = emptyList(),
    val selectedProfileId: String? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val generations: List<VoiceboxGenerationResult> = emptyList()
)

sealed interface VoiceGenUiState {
    data object Idle : VoiceGenUiState
    data class Loading(val engineLabel: String) : VoiceGenUiState
    data class Success(val result: GeneratedSpeechResult) : VoiceGenUiState
    data class Error(val message: String) : VoiceGenUiState
}

sealed interface VideoGenUiState {
    data object Idle : VideoGenUiState
    data class Loading(val progressPercent: Int, val stage: String) : VideoGenUiState
    data class Success(val result: GeneratedVideoResult) : VideoGenUiState
    data class Error(val message: String) : VideoGenUiState
}

sealed interface MusicGenUiState {
    data object Idle : MusicGenUiState
    data class Loading(val progressPercent: Int, val stage: String) : MusicGenUiState
    data class Success(val result: GeneratedMusicResult) : MusicGenUiState
    data class Error(val message: String) : MusicGenUiState
}

sealed interface SfxGenUiState {
    data object Idle : SfxGenUiState
    data class Loading(val progressPercent: Int, val stage: String) : SfxGenUiState
    data class Success(val result: GeneratedSfxResult) : SfxGenUiState
    data class Error(val message: String) : SfxGenUiState
}

private const val TAG_VM = "StudioViewModel"

class StudioViewModel(
    private val container: AppContainer,
    val currentUserId: String = ""
) : ViewModel() {

    private val timelineController = TimelineController(container.createStarterDemoTimeline())

    val timelineProject: StateFlow<TimelineProject> = timelineController.project
    val canUndo: StateFlow<Boolean> = timelineController.canUndo
    val canRedo: StateFlow<Boolean> = timelineController.canRedo

    val projects: StateFlow<List<VideoProjectSummary>> = container.projectRepository
        .observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudProjectsState: StateFlow<CloudUiState<List<CloudVideoProject>>> =
        if (currentUserId.isBlank() || container.cloudSyncRepository == null) {
            flowOf(CloudUiState.Idle)
        } else {
            container.cloudSyncRepository!!.observeCloudProjects(currentUserId)
                .map<List<CloudVideoProject>, CloudUiState<List<CloudVideoProject>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG_VM, "Error observing cloud projects", rootError)
                    emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud backups"))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = if (currentUserId.isBlank()) CloudUiState.Idle else CloudUiState.Loading
        )

    val filmStyles: StateFlow<List<FilmStyleDefinition>> = container.styleRepository
        .observeStyles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<StudioSettings> = container.preferencesRepository
        .settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StudioSettings())

    private val _hardwareProfile = MutableStateFlow<DeviceHardwareProfile?>(null)
    val hardwareProfile: StateFlow<DeviceHardwareProfile?> = _hardwareProfile.asStateFlow()

    private val _activeStyleId = MutableStateFlow("style_01_amber_anamorphic")
    val activeStyleId: StateFlow<String> = _activeStyleId.asStateFlow()

    private val _playheadUs = MutableStateFlow(0L)
    val playheadUs: StateFlow<Long> = _playheadUs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _storyboard = MutableStateFlow<StoryboardProject?>(null)
    val storyboard: StateFlow<StoryboardProject?> = _storyboard.asStateFlow()

    private val _isDirectorBusy = MutableStateFlow(false)
    val isDirectorBusy: StateFlow<Boolean> = _isDirectorBusy.asStateFlow()

    private val _directorStreamStatus = MutableStateFlow<String?>(null)
    val directorStreamStatus: StateFlow<String?> = _directorStreamStatus.asStateFlow()

    private val _directorError = MutableStateFlow<String?>(null)
    val directorError: StateFlow<String?> = _directorError.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _voiceGenState = MutableStateFlow<VoiceGenUiState>(VoiceGenUiState.Idle)
    val voiceGenState: StateFlow<VoiceGenUiState> = _voiceGenState.asStateFlow()

    private val _voiceboxState = MutableStateFlow(VoiceboxUiState())
    val voiceboxState: StateFlow<VoiceboxUiState> = _voiceboxState.asStateFlow()

    private val _videoGenState = MutableStateFlow<VideoGenUiState>(VideoGenUiState.Idle)
    val videoGenState: StateFlow<VideoGenUiState> = _videoGenState.asStateFlow()

    private val _musicGenState = MutableStateFlow<MusicGenUiState>(MusicGenUiState.Idle)
    val musicGenState: StateFlow<MusicGenUiState> = _musicGenState.asStateFlow()

    private val _sfxGenState = MutableStateFlow<SfxGenUiState>(SfxGenUiState.Idle)
    val sfxGenState: StateFlow<SfxGenUiState> = _sfxGenState.asStateFlow()

    val playingPreviewUri: StateFlow<String?> = container.audioPreviewPlayer.playingUri

    private var videoGenJob: Job? = null

    private val _providerHealth = MutableStateFlow<Map<String, ProviderHealthResult>>(emptyMap())
    val providerHealth: StateFlow<Map<String, ProviderHealthResult>> = _providerHealth.asStateFlow()

    val allProviders = container.aiProviderRegistry.getAllProviders()

    init {
        viewModelScope.launch {
            settings.collect { s ->
                if (_voiceboxState.value.serverUrl != s.voiceboxBaseUrl) {
                    _voiceboxState.value = _voiceboxState.value.copy(serverUrl = s.voiceboxBaseUrl)
                }
            }
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    val compositionPlayerController = StudioCompositionPlayerController(container.appContext)

    private val _useHardwarePreview = MutableStateFlow(false)
    val useHardwarePreview: StateFlow<Boolean> = _useHardwarePreview.asStateFlow()

    private val _isPreparingPreview = MutableStateFlow(false)
    val isPreparingPreview: StateFlow<Boolean> = _isPreparingPreview.asStateFlow()

    private val _isImportingMedia = MutableStateFlow(false)
    val isImportingMedia: StateFlow<Boolean> = _isImportingMedia.asStateFlow()

    private val _exportState = MutableStateFlow<ExportProgressState>(ExportProgressState.Idle)
    val exportState: StateFlow<ExportProgressState> = _exportState.asStateFlow()

    private var playbackJob: Job? = null
    private var exportObserveJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.Default) {
            _hardwareProfile.value = runCatching {
                container.deviceCapabilityProbe.probe()
            }.onFailure { err ->
                Log.w(TAG_VM, "Hardware capability probe failed, using defaults", err)
            }.getOrNull()
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val initial = timelineController.project.value
                if (container.projectRepository.getProjectTimeline(initial.projectId) == null) {
                    container.projectRepository.createProject(initial.title, initial)
                }
            }.onFailure { err ->
                Log.w(TAG_VM, "Failed to seed initial project in Room", err)
            }
        }
        // Debounced local Room autosave whenever timeline changes
        viewModelScope.launch {
            timelineController.project.collectLatest { project ->
                delay(1200L)
                runCatching {
                    withContext(Dispatchers.IO) {
                        container.projectRepository.saveTimelineSnapshot(project, isAutosave = true)
                    }
                }.onFailure { err ->
                    Log.w(TAG_VM, "Autosave snapshot failed", err)
                }
            }
        }
    }

    fun consumeStatusToast() {
        _statusToast.value = null
    }

    fun showNotice(message: String) {
        _statusToast.value = message
    }

    // Playback Transport
    @OptIn(ExperimentalApi::class, UnstableApi::class)
    fun togglePlayPause() {
        if (_isPlaying.value) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    fun pausePlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        if (_useHardwarePreview.value) {
            compositionPlayerController.pause()
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    fun toggleHardwarePreviewMode(enable: Boolean) {
        if (!enable) {
            pausePlayback()
            _useHardwarePreview.value = false
            return
        }
        _useHardwarePreview.value = true
        buildAndPrepareHardwareComposition(autoPlay = false)
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    private fun buildAndPrepareHardwareComposition(autoPlay: Boolean) {
        viewModelScope.launch {
            _isPreparingPreview.value = true
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    container.compositionMapper.mapToComposition(
                        project = timelineProject.value,
                        styles = filmStyles.value,
                        forExport = false
                    )
                }
            }
            _isPreparingPreview.value = false
            result.onSuccess { mapped ->
                compositionPlayerController.prepareComposition(mapped.composition, playWhenReady = autoPlay)
                if (_playheadUs.value > 0L) {
                    compositionPlayerController.seekToUs(_playheadUs.value)
                }
                if (autoPlay) {
                    startHardwarePlayheadSync()
                }
            }.onFailure { err ->
                _useHardwarePreview.value = false
                showNotice("HW preview fallback to Canvas: ${err.message ?: "device codec busy"}")
            }
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    private fun startHardwarePlayheadSync() {
        val total = timelineProject.value.totalDurationUs.coerceAtLeast(1_000_000L)
        _isPlaying.value = true
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (isActive && _isPlaying.value && _useHardwarePreview.value) {
                delay(50L)
                val posUs = compositionPlayerController.currentPositionUs()
                _playheadUs.value = posUs.coerceIn(0L, total)
                val err = compositionPlayerController.errorMessage.value
                if (err != null) {
                    _useHardwarePreview.value = false
                    _isPlaying.value = false
                    showNotice("Switched to Canvas scrub preview ($err)")
                    break
                }
                if (!compositionPlayerController.isPlaying.value && posUs >= total - 100_000L) {
                    _isPlaying.value = false
                    _playheadUs.value = 0L
                    compositionPlayerController.seekToUs(0L)
                    break
                }
            }
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    private fun startPlayback() {
        if (_useHardwarePreview.value) {
            if (compositionPlayerController.isReady.value) {
                compositionPlayerController.play()
                startHardwarePlayheadSync()
            } else {
                buildAndPrepareHardwareComposition(autoPlay = true)
            }
            return
        }
        val total = timelineProject.value.totalDurationUs.coerceAtLeast(1_000_000L)
        if (_playheadUs.value >= total) {
            _playheadUs.value = 0L
        }
        _isPlaying.value = true
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            val frameStepUs = 33_333L
            while (isActive && _isPlaying.value) {
                delay(33L)
                val next = _playheadUs.value + frameStepUs
                if (next >= total) {
                    _playheadUs.value = 0L
                    _isPlaying.value = false
                } else {
                    _playheadUs.value = next
                }
            }
        }
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    fun seekToUs(targetUs: Long) {
        val maxUs = timelineProject.value.totalDurationUs.coerceAtLeast(15_000_000L)
        val clamped = targetUs.coerceIn(0L, maxUs)
        _playheadUs.value = clamped
        if (_useHardwarePreview.value) {
            compositionPlayerController.seekToUs(clamped)
        }
    }

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    // Timeline Edits
    fun undo() = timelineController.undo()
    fun redo() = timelineController.redo()

    fun splitSelectedClip() {
        val id = _selectedClipId.value ?: return showNotice("Select a clip on the timeline first.")
        val ok = timelineController.splitClipAt(id, _playheadUs.value)
        showNotice(if (ok) "Clip split at playhead." else "Move playhead inside the clip (>0.25s from edges).")
    }

    fun trimSelectedClip(deltaStartUs: Long, deltaDurationUs: Long) {
        val clip = findSelectedClip() ?: return
        timelineController.trimClip(
            clipId = clip.id,
            newStartUs = (clip.startTimeUs + deltaStartUs).coerceAtLeast(0L),
            newDurationUs = (clip.durationUs + deltaDurationUs).coerceAtLeast(500_000L)
        )
    }

    fun deleteSelectedClip() {
        val id = _selectedClipId.value ?: return
        timelineController.deleteClip(id)
        _selectedClipId.value = null
        showNotice("Clip removed from timeline.")
    }

    fun copySelectedClip() {
        val id = _selectedClipId.value ?: return
        if (timelineController.copyClip(id)) {
            showNotice("Clip copied to studio clipboard.")
        }
    }

    fun pasteClipAtPlayhead() {
        if (timelineController.pasteClipAt(_playheadUs.value)) {
            showNotice("Clip pasted at current playhead.")
        } else {
            showNotice("Clipboard is empty.")
        }
    }

    fun setSelectedClipSpeed(speed: Float) {
        val id = _selectedClipId.value ?: return
        timelineController.setClipSpeed(id, speed)
    }

    fun updateSelectedTransform(transform: VideoTransform) {
        val id = _selectedClipId.value ?: return
        timelineController.updateVideoTransform(id, transform)
    }

    fun updateSelectedColor(adjustment: ColorAdjustment) {
        val id = _selectedClipId.value ?: return
        timelineController.updateColorAdjustment(id, adjustment)
    }

    fun setSelectedTransition(type: TransitionType) {
        val id = _selectedClipId.value ?: return
        val spec = if (type == TransitionType.NONE) null else TransitionSpec(type, 500_000L)
        timelineController.setClipTransition(id, spec)
    }

    fun updateSelectedText(newText: String) {
        val id = _selectedClipId.value ?: return
        timelineController.updateTextClip(id, newText)
    }

    fun updateSelectedProceduralSpec(spec: ProceduralSceneSpec) {
        val id = _selectedClipId.value ?: return
        timelineController.updateProceduralSceneSpec(id, spec)
    }

    fun addTextOverlay(text: String, isSubtitle: Boolean) {
        if (text.isBlank()) return
        val newId = "txt_${UUID.randomUUID().toString().take(8)}"
        timelineController.addClip(
            TrackType.TEXT_OVERLAY,
            TimelineClip.TextOverlayClip(
                id = newId,
                label = text.take(20),
                text = text,
                isSubtitle = isSubtitle,
                startTimeUs = _playheadUs.value,
                durationUs = 4_000_000L
            )
        )
        _selectedClipId.value = newId
        showNotice(if (isSubtitle) "Subtitle cue added." else "Text overlay added.")
    }

    fun addImportedMedia(uriString: String, label: String, isVideo: Boolean) {
        viewModelScope.launch {
            _isImportingMedia.value = true
            val projectId = timelineProject.value.projectId
            val bundle = runCatching {
                container.mediaImportManager.importAndProbe(
                    projectId = projectId,
                    sourceUri = Uri.parse(uriString),
                    fallbackName = label
                )
            }
            _isImportingMedia.value = false

            bundle.onSuccess { imported ->
                val newId = imported.fileRef.assetId
                val probe = imported.probe
                val detectedVideo = probe.isVideo || isVideo
                if (detectedVideo) {
                    timelineController.appendClipSequentially(TrackType.VIDEO) { startUs ->
                        TimelineClip.VideoClip(
                            id = newId,
                            label = probe.displayName.take(24),
                            assetId = newId,
                            localUri = probe.localUri,
                            startTimeUs = startUs,
                            durationUs = probe.durationUs.coerceAtLeast(500_000L)
                        )
                    }
                } else {
                    timelineController.appendClipSequentially(TrackType.IMAGE) { startUs ->
                        TimelineClip.ImageClip(
                            id = newId,
                            label = probe.displayName.take(24),
                            assetId = newId,
                            localUri = probe.localUri,
                            startTimeUs = startUs,
                            durationUs = 4_000_000L
                        )
                    }
                }
                _selectedClipId.value = newId
                showNotice("Imported \"${probe.displayName}\" (${probe.width}x${probe.height}) to offline project storage.")
            }.onFailure { err ->
                showNotice("Media import failed: ${err.localizedMessage ?: "unreadable source"}")
            }
        }
    }

    fun addProceduralClip(
        headline: String,
        subtitle: String,
        durationSec: Int,
        mode: ProductionMode,
        backgroundMode: ProceduralBackgroundMode? = null,
        textAnimation: TextAnimationType? = null,
        visualMotif: VisualMotif? = null,
        particleDensity: Float = 0.55f,
        anamorphicFlare: Boolean? = null
    ) {
        val styleId = _activeStyleId.value
        val activeStyle = filmStyles.value.firstOrNull { it.id == styleId }
        val newId = "proc_${UUID.randomUUID().toString().take(8)}"
        val baseSpec = FilmStylePresetMapper.buildSceneSpecForStyle(
            style = activeStyle,
            headline = headline.ifBlank { "Untitled Scene" },
            subtitle = subtitle.ifBlank { mode.name.replace('_', ' ') },
            seed = newId.hashCode().toLong(),
            overrideBackgroundMode = backgroundMode,
            overrideTextAnimation = textAnimation,
            overrideMotif = visualMotif,
            particleDensity = particleDensity
        )
        val finalSpec = if (anamorphicFlare != null) baseSpec.copy(anamorphicFlare = anamorphicFlare) else baseSpec
        timelineController.appendClipSequentially(TrackType.VIDEO) { startUs ->
            TimelineClip.ProceduralFilmClip(
                id = newId,
                label = headline.ifBlank { "Procedural Scene" }.take(22),
                styleId = styleId,
                sceneSpec = finalSpec,
                startTimeUs = startUs,
                durationUs = durationSec.coerceIn(2, 30) * 1_000_000L
            )
        }
        _selectedClipId.value = newId
        showNotice("Added ${ProceduralBackgroundMode.fromId(finalSpec.backgroundMode).label} scene to timeline.")
    }

    fun addAudioTrackClip(trackType: TrackType, label: String, durationSec: Int) {
        viewModelScope.launch {
            val newId = "aud_${UUID.randomUUID().toString().take(8)}"
            val durUs = durationSec.coerceIn(1, 60) * 1_000_000L
            val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
            val wavFile = File(audioDir, "${newId}_${trackType.name.lowercase()}.wav")
            val generated = when (trackType) {
                TrackType.VOICE_OVER -> ProceduralPcmWavGenerator.generateVoiceCadenceWav(wavFile, durUs, newId.hashCode())
                TrackType.MUSIC -> ProceduralPcmWavGenerator.generateMusicScoreWav(wavFile, durUs, label)
                else -> ProceduralPcmWavGenerator.generateSfxWav(wavFile, durUs, label)
            }
            timelineController.appendClipSequentially(trackType) { startUs ->
                TimelineClip.AudioClip(
                    id = newId,
                    label = label,
                    assetId = newId,
                    localUri = generated.uriString,
                    startTimeUs = startUs,
                    durationUs = generated.durationUs,
                    duckingEnabled = trackType == TrackType.MUSIC,
                    waveformPeaks = generated.waveformPeaks
                )
            }
            showNotice("Synthesized local WAV \"$label\" on ${trackType.name} track.")
        }
    }

    fun toggleTrackMute(trackId: String) = timelineController.toggleTrackMute(trackId)
    fun setTrackVolume(trackId: String, volume: Float) = timelineController.setTrackVolume(trackId, volume)

    fun findSelectedClip(): TimelineClip? {
        val id = _selectedClipId.value ?: return null
        return timelineProject.value.tracks.flatMap { it.clips }.firstOrNull { it.id == id }
    }

    // Film Styles
    fun applyFilmStyle(style: FilmStyleDefinition) {
        _activeStyleId.value = style.id
        showNotice("Active style set to ${style.name}.")
    }

    fun saveCustomFilmStyle(
        name: String,
        category: FilmStyleCategory,
        description: String,
        audioDirection: String
    ) {
        if (name.isBlank()) return
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val style = FilmStyleDefinition(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            slug = slug,
            name = name,
            category = category,
            description = description.ifBlank { "Custom user film style" },
            visualExampleNote = "Custom procedural grading & motion",
            paletteHexes = listOf(0xFF0A0B0F, 0xFFF59E0B, 0xFF22D3EE),
            colorGradingNote = "Custom balanced contrast",
            typographyPreset = "Space Grotesk Bold",
            cameraMovement = CameraMotionType.SLOW_PUSH_IN,
            animationPattern = "Dynamic keyframe sweep",
            transitionType = TransitionType.CROSSFADE,
            audioDirection = audioDirection.ifBlank { "Ambient cinematic underscore" },
            renderingInstructions = "Custom user preset",
            isBuiltIn = false
        )
        viewModelScope.launch {
            container.styleRepository.saveCustomStyle(style)
            _activeStyleId.value = style.id
            if (currentUserId.isNotBlank()) {
                container.cloudSyncRepository?.upsertCloudStyle(style)
            }
            showNotice("Saved custom style \"$name\".")
        }
    }

    fun importStyleJson(rawJson: String) {
        viewModelScope.launch {
            container.styleRepository.importStyleJson(rawJson)
                .onSuccess { showNotice("Imported style \"${it.name}\".") }
                .onFailure { showNotice("Invalid style JSON: ${it.message}") }
        }
    }

    // AI Director Storyboard (Online-Only: Gemini 4 Hydrogen + 3.5 Flash-Lite failover via Firebase AI Logic)
    fun buildStoryboardDraft(
        prompt: String,
        durationSeconds: Int,
        languageCode: String,
        narratorGender: String,
        musicMood: String
    ) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _isDirectorBusy.value = true
            _directorError.value = null
            _directorStreamStatus.value = "Menghubungkan ke Gemini 4 Hydrogen..."

            try {
                val sb = container.geminiDirectorService.generateStoryboard(
                    userPrompt = prompt,
                    durationSeconds = durationSeconds,
                    languageCode = languageCode,
                    narratorGender = narratorGender,
                    musicMood = musicMood,
                    activeStyleId = _activeStyleId.value,
                    onStreamingProgress = { chars ->
                        _directorStreamStatus.value = "Streaming storyboard JSON ($chars karakter)..."
                    }
                )
                _storyboard.value = sb
                showNotice("AI Director menghasilkan ${sb.scenes.size} adegan.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Gemini Director timed out", e)
                _directorError.value = "Permintaan AI Director timeout. Periksa koneksi internet lalu coba lagi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Gemini Director failed", e)
                _directorError.value = e.localizedMessage ?: "AI Director gagal memproses ide."
            } finally {
                _isDirectorBusy.value = false
                _directorStreamStatus.value = null
            }
        }
    }

    fun updateStoryboardScene(sceneId: String, title: String, narration: String, visualPrompt: String) {
        val current = _storyboard.value ?: return
        _storyboard.value = current.copy(
            scenes = current.scenes.map {
                if (it.id == sceneId) it.copy(title = title, narrationText = narration, visualPrompt = visualPrompt)
                else it
            }
        )
    }

    fun regenerateSingleScene(sceneId: String) {
        val current = _storyboard.value ?: return
        viewModelScope.launch {
            _isDirectorBusy.value = true
            _directorError.value = null
            _directorStreamStatus.value = "Menyempurnakan $sceneId dengan Gemini..."
            try {
                val refined = container.geminiDirectorService.regenerateSingleScene(current, sceneId)
                _storyboard.value = current.copy(
                    scenes = current.scenes.map { if (it.id == sceneId) refined else it }
                )
                showNotice("Adegan "${refined.title}" diperbarui oleh Gemini.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Scene regeneration timed out", e)
                _directorError.value = "Regenerasi adegan timeout. Silakan coba lagi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Scene regeneration failed", e)
                _directorError.value = e.localizedMessage ?: "Gagal meregenerasi adegan."
            } finally {
                _isDirectorBusy.value = false
                _directorStreamStatus.value = null
            }
        }
    }

    // Gemini Nano Banana 2.1 Online Keyframe Generation
    fun generateAiKeyframeImage(
        prompt: String,
        aspectRatio: AspectRatioPreset,
        quality: AiQualityPreset = AiQualityPreset.STANDARD
    ) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val assetsDir = container.assetStorageManager.projectAssetsDir(timelineProject.value.projectId)
                val result = container.geminiImageService.generateKeyframeImage(
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    outputDir = assetsDir,
                    quality = quality
                )
                _imageGenState.value = ImageGenUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Nano Banana image gen timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Generasi gambar timeout setelah 60 detik.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Nano Banana image gen failed", e)
                _imageGenState.value = ImageGenUiState.Error(e.localizedMessage ?: "Generasi gambar gagal.")
            }
        }
    }

    fun addGeneratedImageClipToTimeline(result: GeneratedImageResult, label: String) {
        val newId = "ai_img_${UUID.randomUUID().toString().take(8)}"
        timelineController.appendClipSequentially(TrackType.IMAGE) { startUs ->
            TimelineClip.ImageClip(
                id = newId,
                label = label.ifBlank { "AI Keyframe" }.take(24),
                assetId = newId,
                localUri = result.uriString,
                startTimeUs = startUs,
                durationUs = 5_000_000L
            )
        }
        _selectedClipId.value = newId
        showNotice("Gambar AI (${result.width}x${result.height}) ditambahkan ke track Image.")
    }

    // Online-Only AI Video Generation (Text-to-Video & Image-to-Video via Backend Proxy)
    fun generateAiVideo(
        providerId: String,
        prompt: String,
        aspectRatio: AspectRatioPreset,
        durationSeconds: Int,
        referenceImageFile: File? = null
    ) {
        if (prompt.isBlank()) return
        videoGenJob?.cancel()
        videoGenJob = viewModelScope.launch {
            _videoGenState.value = VideoGenUiState.Loading(0, "Memvalidasi koneksi & backend proxy...")
            try {
                val assetsDir = container.assetStorageManager.projectAssetsDir(timelineProject.value.projectId)
                val result = container.cloudAiProxyClient.generateVideoAsync(
                    proxyBaseUrl = settings.value.proxyBaseUrl,
                    providerId = providerId,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    durationSeconds = durationSeconds,
                    referenceImageFile = referenceImageFile,
                    outputDir = assetsDir,
                    onProgress = { pct, stage ->
                        _videoGenState.value = VideoGenUiState.Loading(pct, stage)
                    }
                )
                _videoGenState.value = VideoGenUiState.Success(result)
                showNotice("Video AI selesai dibuat dan siap ditambahkan ke timeline.")
            } catch (e: CancellationException) {
                _videoGenState.value = VideoGenUiState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Cloud video generation failed", e)
                _videoGenState.value = VideoGenUiState.Error(e.localizedMessage ?: "Generasi video AI gagal.")
            }
        }
    }

    fun cancelAiVideoGeneration() {
        videoGenJob?.cancel()
        videoGenJob = null
        _videoGenState.value = VideoGenUiState.Idle
        showNotice("Generasi video AI dibatalkan.")
    }

    fun addGeneratedVideoClipToTimeline(result: GeneratedVideoResult, label: String) {
        val newId = "ai_vid_${UUID.randomUUID().toString().take(8)}"
        timelineController.appendClipSequentially(TrackType.VIDEO) { startUs ->
            TimelineClip.VideoClip(
                id = newId,
                label = label.ifBlank { "AI Video" }.take(24),
                assetId = newId,
                localUri = result.uriString,
                startTimeUs = startUs,
                durationUs = result.durationUs.coerceAtLeast(1_000_000L),
                trimOutUs = result.durationUs.coerceAtLeast(1_000_000L),
                sourceDurationUs = result.durationUs.coerceAtLeast(1_000_000L)
            )
        }
        _selectedClipId.value = newId
        showNotice("Video AI ditambahkan ke track Video.")
    }

    // Online-Only AI Voice TTS (Gemini 3.8 Flash TTS or ElevenLabs v4 Proxy)
    fun generateAndAddVoiceOver(
        scriptText: String,
        languageLabel: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        providerId: String = "firebase_gemini_tts"
    ) {
        if (scriptText.isBlank()) return
        viewModelScope.launch {
            val engineLabel = if (providerId == "elevenlabs_tts_proxy") "ElevenLabs v4" else "Gemini 3.8 Flash TTS"
            _voiceGenState.value = VoiceGenUiState.Loading(engineLabel)
            try {
                val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
                val speech = if (providerId == "voicebox_tts") {
                    val vbUrl = settings.value.voiceboxBaseUrl
                    val profiles = _voiceboxState.value.profiles.ifEmpty {
                        container.voiceboxClient.listProfiles(vbUrl).also { loaded ->
                            _voiceboxState.value = _voiceboxState.value.copy(
                                profiles = loaded,
                                selectedProfileId = loaded.firstOrNull()?.id
                            )
                        }
                    }
                    val targetProfile = profiles.firstOrNull { it.id == _voiceboxState.value.selectedProfileId }
                        ?: profiles.firstOrNull()
                        ?: throw IllegalStateException("Belum ada profil Voicebox. Buka Voicebox Studio untuk membuat/memilih profil.")
                    val vbRes = container.voiceboxClient.generateSpeech(
                        baseUrl = vbUrl,
                        profileId = targetProfile.id,
                        text = scriptText,
                        language = if (languageLabel.startsWith("zh", ignoreCase = true)) "zh" else "en",
                        engine = targetProfile.defaultEngine ?: "qwen",
                        instruct = characterStyle.takeIf { it.isNotBlank() },
                        outputDir = audioDir
                    )
                    com.aistudio.aivideostudio.aiproviders.GeneratedSpeechResult(
                        audioFile = java.io.File(vbRes.localAudioFilePath),
                        uriString = Uri.fromFile(java.io.File(vbRes.localAudioFilePath)).toString(),
                        durationUs = vbRes.durationMs * 1000L,
                        engineUsed = "Voicebox (${targetProfile.name})",
                        waveformPeaks = vbRes.waveformPeaks
                    )
                } else if (providerId == "elevenlabs_tts_proxy") {
                    container.voiceTtsService.synthesizeElevenLabsTts(
                        proxyBaseUrl = settings.value.proxyBaseUrl,
                        scriptText = scriptText,
                        languageCode = languageLabel,
                        voiceGender = voiceGender,
                        characterStyle = characterStyle,
                        speed = speed,
                        outputDir = audioDir
                    )
                } else {
                    container.voiceTtsService.synthesizeGeminiTts(
                        scriptText = scriptText,
                        languageCode = languageLabel,
                        voiceGender = voiceGender,
                        characterStyle = characterStyle,
                        outputDir = audioDir,
                        speed = speed
                    )
                }

                val newId = "vo_${UUID.randomUUID().toString().take(8)}"
                timelineController.appendClipSequentially(TrackType.VOICE_OVER) { startUs ->
                    TimelineClip.AudioClip(
                        id = newId,
                        label = "${speech.engineUsed.take(16)}: ${scriptText.take(14)}",
                        assetId = newId,
                        localUri = speech.uriString,
                        startTimeUs = startUs,
                        durationUs = speech.durationUs,
                        waveformPeaks = speech.waveformPeaks
                    )
                }
                _voiceGenState.value = VoiceGenUiState.Success(speech)
                showNotice("Narasi ${speech.engineUsed} ditambahkan ke track Voice-Over.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Voice TTS timed out", e)
                _voiceGenState.value = VoiceGenUiState.Error("Sintesis suara timeout. Periksa koneksi internet.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Voice TTS failed", e)
                _voiceGenState.value = VoiceGenUiState.Error(e.localizedMessage ?: "Sintesis suara gagal.")
            }
        }
    }

    // Online-Only AI Music (Google Lyria 3.5 via Backend Proxy)
    fun generateAiMusic(
        prompt: String,
        genre: String,
        mood: String,
        instrumentalOnly: Boolean,
        durationSec: Int
    ) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _musicGenState.value = MusicGenUiState.Loading(10, "Menghubungkan ke Google Lyria 3.5...")
            try {
                val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
                val providerId = settings.value.selectedProviders[AiCapability.MUSIC_GENERATION] ?: "lyria_3_5_proxy"
                val result = container.cloudAiProxyClient.generateMusic(
                    proxyBaseUrl = settings.value.proxyBaseUrl,
                    providerId = providerId,
                    prompt = prompt,
                    genre = genre,
                    mood = mood,
                    instrumentalOnly = instrumentalOnly,
                    durationSeconds = durationSec,
                    outputDir = audioDir,
                    onProgress = { pct, stage ->
                        _musicGenState.value = MusicGenUiState.Loading(pct, stage)
                    }
                )
                _musicGenState.value = MusicGenUiState.Success(result)
                showNotice("Musik AI selesai dibuat dan siap dipratinjau.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Music generation failed", e)
                _musicGenState.value = MusicGenUiState.Error(e.localizedMessage ?: "Generasi musik AI gagal.")
            }
        }
    }

    fun addGeneratedMusicToTimeline(result: GeneratedMusicResult, label: String) {
        val newId = "mus_${UUID.randomUUID().toString().take(8)}"
        timelineController.appendClipSequentially(TrackType.MUSIC) { startUs ->
            TimelineClip.AudioClip(
                id = newId,
                label = label.ifBlank { "AI Music" }.take(28),
                assetId = newId,
                localUri = result.uriString,
                startTimeUs = startUs,
                durationUs = result.durationUs,
                waveformPeaks = result.waveformPeaks
            )
        }
        showNotice("Musik AI ditambahkan ke track Music.")
    }

    // Online-Only AI Sound Effects (ElevenLabs SFX v3 via Backend Proxy)
    fun generateAiSfx(
        prompt: String,
        category: String,
        durationSec: Int
    ) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _sfxGenState.value = SfxGenUiState.Loading(15, "Menghubungkan ke ElevenLabs SFX v3...")
            try {
                val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
                val providerId = settings.value.selectedProviders[AiCapability.SOUND_EFFECTS] ?: "elevenlabs_sfx_proxy"
                val result = container.cloudAiProxyClient.generateSoundEffect(
                    proxyBaseUrl = settings.value.proxyBaseUrl,
                    providerId = providerId,
                    prompt = prompt,
                    category = category,
                    durationSeconds = durationSec,
                    outputDir = audioDir,
                    onProgress = { pct, stage ->
                        _sfxGenState.value = SfxGenUiState.Loading(pct, stage)
                    }
                )
                _sfxGenState.value = SfxGenUiState.Success(result)
                showNotice("Sound effect AI selesai dibuat.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "SFX generation failed", e)
                _sfxGenState.value = SfxGenUiState.Error(e.localizedMessage ?: "Generasi sound effect AI gagal.")
            }
        }
    }

    fun addGeneratedSfxToTimeline(result: GeneratedSfxResult, label: String) {
        val newId = "sfx_${UUID.randomUUID().toString().take(8)}"
        timelineController.appendClipSequentially(TrackType.SFX) { startUs ->
            TimelineClip.AudioClip(
                id = newId,
                label = label.ifBlank { "AI SFX" }.take(28),
                assetId = newId,
                localUri = result.uriString,
                startTimeUs = startUs,
                durationUs = result.durationUs,
                waveformPeaks = result.waveformPeaks
            )
        }
        showNotice("Sound effect ditambahkan ke track SFX.")
    }

    fun toggleAudioPreview(uriString: String) {
        container.audioPreviewPlayer.togglePlay(uriString)
    }

    fun stopAudioPreview() {
        container.audioPreviewPlayer.stop()
    }

    fun sendStoryboardToTimeline() {
        val sb = _storyboard.value ?: return
        var cursorUs = 0L
        val videoClips = mutableListOf<TimelineClip>()
        val textClips = mutableListOf<TimelineClip>()

        val activeStyle = filmStyles.value.firstOrNull { it.id == _activeStyleId.value }
        sb.scenes.forEach { scene ->
            val spec = FilmStylePresetMapper.buildSceneSpecForStyle(
                style = activeStyle,
                headline = scene.title,
                subtitle = scene.visualPrompt.take(54),
                seed = (scene.sceneIndex * 97L) + 17L,
                overrideBackgroundMode = ProceduralBackgroundMode.fromId(scene.backgroundMode),
                overrideTextAnimation = scene.textAnimation,
                overrideMotif = VisualMotif.fromId(scene.visualMotif)
            ).copy(
                cameraMotion = CameraMotionSpec(scene.cameraMovement, 0.45f)
            )
            videoClips += TimelineClip.ProceduralFilmClip(
                id = "dir_v_${scene.sceneIndex}",
                label = scene.title,
                styleId = _activeStyleId.value,
                sceneSpec = spec,
                startTimeUs = cursorUs,
                durationUs = scene.durationUs,
                transitionIn = TransitionSpec(TransitionType.CROSSFADE, 400_000L)
            )
            textClips += TimelineClip.TextOverlayClip(
                id = "dir_sub_${scene.sceneIndex}",
                label = scene.narrationText.take(20),
                text = scene.narrationText,
                isSubtitle = true,
                startTimeUs = cursorUs + 200_000L,
                durationUs = (scene.durationUs - 400_000L).coerceAtLeast(1_000_000L),
                animation = scene.textAnimation
            )
            cursorUs += scene.durationUs
        }

        val tracks = defaultStudioTracks().map { track ->
            when (track.type) {
                TrackType.VIDEO -> track.copy(clips = videoClips)
                TrackType.TEXT_OVERLAY -> track.copy(clips = textClips)
                else -> track
            }
        }

        val newProject = TimelineProject(
            projectId = "proj_${UUID.randomUUID().toString().take(8)}",
            title = sb.filmTitle,
            config = TimelineConfig(),
            tracks = tracks
        )
        timelineController.replaceProject(newProject)
        _playheadUs.value = 0L
        _selectedClipId.value = null
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { container.projectRepository.createProject(newProject.title, newProject) }
        }
        showNotice("Storyboard dikirim ke Timeline Editor. Gunakan Voice/Music/SFX Studio untuk audio AI.")
    }

    // Project Library
    fun createNewBlankProject(title: String, aspect: AspectRatioPreset) {
        val (w, h) = when (aspect) {
            AspectRatioPreset.LANDSCAPE_16_9 -> 1280 to 720
            AspectRatioPreset.PORTRAIT_9_16 -> 720 to 1280
            AspectRatioPreset.SQUARE_1_1 -> 1080 to 1080
        }
        val project = TimelineProject(
            projectId = "proj_${UUID.randomUUID().toString().take(8)}",
            title = title.ifBlank { "Untitled Studio Project" },
            config = TimelineConfig(width = w, height = h, fps = 30)
        )
        timelineController.replaceProject(project)
        _playheadUs.value = 0L
        _selectedClipId.value = null
        viewModelScope.launch {
            container.projectRepository.createProject(project.title, project)
        }
        showNotice("Created \"${project.title}\".")
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val loaded = container.projectRepository.getProjectTimeline(projectId)
            if (loaded != null) {
                timelineController.replaceProject(loaded)
                _playheadUs.value = 0L
                _selectedClipId.value = null
                showNotice("Opened \"${loaded.title}\".")
            } else {
                showNotice("Project snapshot not found.")
            }
        }
    }

    fun recoverAutosave(projectId: String) {
        viewModelScope.launch {
            val recovered = container.projectRepository.recoverLatestAutosave(projectId)
            if (recovered != null) {
                timelineController.replaceProject(recovered)
                _playheadUs.value = 0L
                showNotice("Recovered autosave checkpoint for \"${recovered.title}\".")
            } else {
                showNotice("No autosave checkpoint found.")
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            container.projectRepository.deleteProject(projectId)
            showNotice("Project deleted.")
        }
    }

    fun syncProjectToCloud(projectId: String) {
        if (currentUserId.isBlank()) {
            showNotice("Sign in with Google to sync projects to Firestore.")
            return
        }
        viewModelScope.launch {
            val target = if (timelineProject.value.projectId == projectId) {
                timelineProject.value
            } else {
                container.projectRepository.getProjectTimeline(projectId)
            }
            if (target == null) {
                showNotice("Local project snapshot not found.")
                return@launch
            }
            val repo = container.cloudSyncRepository
            if (repo == null) {
                showNotice("Cloud sync unavailable: Firebase not configured.")
                return@launch
            }
            repo.upsertCloudProject(target, _activeStyleId.value)
                .onSuccess { showNotice("Synced \"${target.title}\" to Firestore.") }
                .onFailure { err -> showNotice("Cloud sync failed: ${err.localizedMessage ?: "error"}") }
        }
    }

    fun restoreCloudProjectToLocal(cloudProject: CloudVideoProject) {
        viewModelScope.launch {
            val repo = container.cloudSyncRepository
            if (repo == null) {
                showNotice("Cloud sync unavailable: Firebase not configured.")
                return@launch
            }
            val decoded = runCatching { repo.decodeTimelineJson(cloudProject.timelineJson) }
            decoded.onSuccess { restored ->
                container.projectRepository.createProject(restored.title, restored)
                timelineController.replaceProject(restored)
                _activeStyleId.value = cloudProject.activeStyleId
                _playheadUs.value = 0L
                _selectedClipId.value = null
                showNotice("Restored \"${restored.title}\" from Firestore.")
            }.onFailure { err ->
                showNotice("Could not decode cloud snapshot: ${err.localizedMessage}")
            }
        }
    }

    fun deleteCloudProject(projectId: String) {
        if (currentUserId.isBlank()) return
        viewModelScope.launch {
            val repo = container.cloudSyncRepository
            if (repo == null) {
                showNotice("Cloud sync unavailable: Firebase not configured.")
                return@launch
            }
            repo.deleteCloudProject(projectId)
                .onSuccess { showNotice("Removed backup from Firestore.") }
                .onFailure { err -> showNotice("Delete failed: ${err.localizedMessage ?: "error"}") }
        }
    }

    // Settings & Providers
    fun updateResolution(res: ResolutionPreset) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(defaultResolution = res) }
        }
    }

    fun updateFps(fps: FpsPreset) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(defaultFps = fps) }
        }
    }

    fun updateProxyBaseUrl(url: String) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(proxyBaseUrl = url.trim()) }
        }
    }

    fun updateVoiceboxBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        _voiceboxState.value = _voiceboxState.value.copy(serverUrl = cleaned, errorMessage = null)
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(voiceboxBaseUrl = cleaned) }
        }
        showNotice("URL Server Voicebox disimpan.")
    }

    fun testAndRefreshVoicebox() {
        val url = _voiceboxState.value.serverUrl.ifBlank { settings.value.voiceboxBaseUrl }
        viewModelScope.launch {
            _voiceboxState.value = _voiceboxState.value.copy(
                isBusy = true,
                statusMessage = "Menghubungkan ke server Voicebox...",
                errorMessage = null
            )
            try {
                val health = container.voiceboxClient.checkHealth(url)
                val profiles = if (health.isReachable) {
                    container.voiceboxClient.listProfiles(url)
                } else {
                    emptyList()
                }
                val currentSel = _voiceboxState.value.selectedProfileId
                val nextSel = if (profiles.any { it.id == currentSel }) currentSel else profiles.firstOrNull()?.id
                _voiceboxState.value = _voiceboxState.value.copy(
                    health = health,
                    profiles = profiles,
                    selectedProfileId = nextSel,
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = if (health.isReachable) null else "Server Voicebox tidak dapat dijangkau (${health.status}): ${health.detail}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = e.localizedMessage ?: "Gagal terhubung ke server Voicebox."
                )
            }
        }
    }

    fun selectVoiceboxProfile(profileId: String) {
        _voiceboxState.value = _voiceboxState.value.copy(selectedProfileId = profileId)
    }

    fun createVoiceboxProfile(
        name: String,
        description: String,
        language: String,
        voiceType: String,
        designPrompt: String,
        defaultEngine: String
    ) {
        val url = _voiceboxState.value.serverUrl.ifBlank { settings.value.voiceboxBaseUrl }
        viewModelScope.launch {
            _voiceboxState.value = _voiceboxState.value.copy(
                isBusy = true,
                statusMessage = "Membuat profil suara "$name"...",
                errorMessage = null
            )
            try {
                val created = container.voiceboxClient.createProfile(
                    baseUrl = url,
                    name = name,
                    description = description.takeIf { it.isNotBlank() },
                    language = language,
                    voiceType = voiceType,
                    designPrompt = designPrompt.takeIf { it.isNotBlank() },
                    defaultEngine = defaultEngine.takeIf { it.isNotBlank() }
                )
                val updatedList = _voiceboxState.value.profiles + created
                _voiceboxState.value = _voiceboxState.value.copy(
                    profiles = updatedList,
                    selectedProfileId = created.id,
                    isBusy = false,
                    statusMessage = null
                )
                showNotice("Profil Voicebox "${created.name}" dibuat.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = e.localizedMessage ?: "Gagal membuat profil Voicebox."
                )
            }
        }
    }

    fun uploadVoiceboxSample(profileId: String, audioUri: Uri, referenceText: String) {
        val url = _voiceboxState.value.serverUrl.ifBlank { settings.value.voiceboxBaseUrl }
        viewModelScope.launch {
            _voiceboxState.value = _voiceboxState.value.copy(
                isBusy = true,
                statusMessage = "Mengunggah sampel suara untuk voice cloning...",
                errorMessage = null
            )
            try {
                val tmpFile = File(container.appContext.cacheDir, "vb_sample_${System.currentTimeMillis()}.wav")
                withContext(Dispatchers.IO) {
                    container.appContext.contentResolver.openInputStream(audioUri)?.use { input ->
                        tmpFile.outputStream().use { out -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Tidak dapat membaca file audio sampel.")
                }
                container.voiceboxClient.uploadProfileSample(url, profileId, tmpFile, referenceText)
                tmpFile.delete()
                _voiceboxState.value = _voiceboxState.value.copy(isBusy = false, statusMessage = null)
                showNotice("Sampel suara berhasil diunggah ke profil.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = e.localizedMessage ?: "Gagal mengunggah sampel suara."
                )
            }
        }
    }

    fun deleteVoiceboxProfile(profileId: String) {
        val url = _voiceboxState.value.serverUrl.ifBlank { settings.value.voiceboxBaseUrl }
        viewModelScope.launch {
            _voiceboxState.value = _voiceboxState.value.copy(isBusy = true, statusMessage = "Menghapus profil...", errorMessage = null)
            try {
                container.voiceboxClient.deleteProfile(url, profileId)
                val remaining = _voiceboxState.value.profiles.filterNot { it.id == profileId }
                _voiceboxState.value = _voiceboxState.value.copy(
                    profiles = remaining,
                    selectedProfileId = remaining.firstOrNull()?.id,
                    isBusy = false,
                    statusMessage = null
                )
                showNotice("Profil Voicebox dihapus.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = e.localizedMessage ?: "Gagal menghapus profil."
                )
            }
        }
    }

    fun generateVoiceboxSpeech(
        profileId: String,
        text: String,
        language: String,
        engine: String,
        instruct: String
    ) {
        val url = _voiceboxState.value.serverUrl.ifBlank { settings.value.voiceboxBaseUrl }
        viewModelScope.launch {
            _voiceboxState.value = _voiceboxState.value.copy(
                isBusy = true,
                statusMessage = "Mensintesis suara dengan Voicebox ($engine)...",
                errorMessage = null
            )
            try {
                val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
                val result = container.voiceboxClient.generateSpeech(
                    baseUrl = url,
                    profileId = profileId,
                    text = text,
                    language = language,
                    engine = engine,
                    instruct = instruct.takeIf { it.isNotBlank() },
                    outputDir = audioDir
                )
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    generations = listOf(result) + _voiceboxState.value.generations
                )
                showNotice("Audio Voicebox selesai dibuat.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceboxState.value = _voiceboxState.value.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = e.localizedMessage ?: "Gagal membuat audio Voicebox."
                )
            }
        }
    }

    fun addVoiceboxAudioToTimeline(result: VoiceboxGenerationResult) {
        val newId = "vb_${UUID.randomUUID().toString().take(8)}"
        val fileUri = Uri.fromFile(File(result.localAudioFilePath)).toString()
        timelineController.appendClipSequentially(TrackType.VOICE_OVER) { startUs ->
            TimelineClip.AudioClip(
                id = newId,
                label = "Voicebox (${result.engine ?: "qwen"}): ${result.text.take(14)}",
                assetId = newId,
                localUri = fileUri,
                startTimeUs = startUs,
                durationUs = (result.durationMs * 1000L).coerceAtLeast(500_000L),
                waveformPeaks = result.waveformPeaks
            )
        }
        showNotice("Audio Voicebox ditambahkan ke track Voice-Over.")
    }

    fun toggleAutoDuck(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(autoDuckMusic = enabled) }
        }
    }

    fun selectProvider(capability: AiCapability, providerId: String) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { current ->
                current.copy(selectedProviders = current.selectedProviders + (capability to providerId))
            }
        }
    }

    fun testProviderConnection(providerId: String) {
        viewModelScope.launch {
            val result = container.aiProviderRegistry.testProviderConnection(
                providerId = providerId,
                proxyBaseUrl = settings.value.proxyBaseUrl
            )
            _providerHealth.value = _providerHealth.value + (providerId to result)
        }
    }

    // Native Media3 Transformer + WorkManager MP4 Export
    fun startMp4Export(resolution: ResolutionPreset, fps: FpsPreset, useHevc: Boolean) {
        pausePlayback()
        val project = timelineProject.value
        exportObserveJob?.cancel()
        exportObserveJob = viewModelScope.launch {
            _exportState.value = ExportProgressState.Preparing("Saving timeline snapshot...")
            container.projectRepository.saveTimelineSnapshot(project, isAutosave = false)
            val workId = container.exportManager.startExport(
                ExportConfigRequest(
                    projectId = project.projectId,
                    resolution = resolution,
                    fps = fps,
                    useHevc = useHevc
                )
            )
            container.exportManager.observeExportWork(workId).collect { state ->
                _exportState.value = state
            }
        }
    }

    fun cancelMp4Export() {
        container.exportManager.cancelExport()
        exportObserveJob?.cancel()
        _exportState.value = ExportProgressState.Idle
        showNotice("Export cancelled.")
    }

    fun resetExportState() {
        _exportState.value = ExportProgressState.Idle
    }

    @OptIn(ExperimentalApi::class, UnstableApi::class)
    override fun onCleared() {
        playbackJob?.cancel()
        exportObserveJob?.cancel()
        videoGenJob?.cancel()
        container.audioPreviewPlayer.stop()
        compositionPlayerController.release()
        super.onCleared()
    }

    class Factory(
        private val container: AppContainer,
        private val currentUserId: String = ""
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StudioViewModel(container, currentUserId) as T
    }
}
