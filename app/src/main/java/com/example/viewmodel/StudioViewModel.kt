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
import com.aistudio.aivideostudio.audioengine.ProceduralPcmWavGenerator
import com.aistudio.aivideostudio.domain.model.AiCapability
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

sealed interface VoiceGenUiState {
    data object Idle : VoiceGenUiState
    data class Loading(val engineLabel: String) : VoiceGenUiState
    data class Success(val engineUsed: String, val durationUs: Long) : VoiceGenUiState
    data class Error(val message: String) : VoiceGenUiState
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

    private val _providerHealth = MutableStateFlow<Map<String, ProviderHealthResult>>(emptyMap())
    val providerHealth: StateFlow<Map<String, ProviderHealthResult>> = _providerHealth.asStateFlow()

    val allProviders = container.aiProviderRegistry.getAllProviders()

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

    // AI Director Storyboard (Gemini 4 Hydrogen + 3.5 Flash-Lite failover via Firebase AI Logic)
    fun buildStoryboardDraft(
        prompt: String,
        durationSeconds: Int,
        languageCode: String,
        narratorGender: String,
        musicMood: String,
        forceOffline: Boolean = false
    ) {
        if (prompt.isBlank()) return
        val selectedDirectorId = settings.value.selectedProviders[AiCapability.DIRECTOR_SCRIPT]
            ?: "firebase_gemini_director"
        val useOffline = forceOffline || settings.value.demoModeEnabled || selectedDirectorId == "offline_demo_director"

        viewModelScope.launch {
            _isDirectorBusy.value = true
            _directorError.value = null
            _directorStreamStatus.value = if (useOffline) {
                "Building deterministic offline storyboard..."
            } else {
                "Connecting to Gemini 4 Hydrogen..."
            }

            if (useOffline) {
                delay(300L)
                _storyboard.value = createOfflineStoryboard(prompt, durationSeconds, languageCode, narratorGender, musicMood)
                _isDirectorBusy.value = false
                _directorStreamStatus.value = null
                return@launch
            }

            try {
                val sb = container.geminiDirectorService.generateStoryboard(
                    userPrompt = prompt,
                    durationSeconds = durationSeconds,
                    languageCode = languageCode,
                    narratorGender = narratorGender,
                    musicMood = musicMood,
                    activeStyleId = _activeStyleId.value,
                    onStreamingProgress = { chars ->
                        _directorStreamStatus.value = "Streaming Gemini Director JSON ($chars chars)..."
                    }
                )
                _storyboard.value = sb
                showNotice("Gemini Director generated ${sb.scenes.size} scenes.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Gemini Director timed out", e)
                _directorError.value = "Gemini Director timed out. Retry or switch to Offline Storyboard."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Gemini Director failed", e)
                _directorError.value = e.localizedMessage ?: "Gemini Director failed."
            } finally {
                _isDirectorBusy.value = false
                _directorStreamStatus.value = null
            }
        }
    }

    private fun createOfflineStoryboard(
        prompt: String,
        durationSeconds: Int,
        languageCode: String,
        narratorGender: String,
        musicMood: String
    ): StoryboardProject {
        val sceneCount = (durationSeconds / 10).coerceIn(3, 6)
        val perSceneUs = (durationSeconds.toLong() * 1_000_000L) / sceneCount
        val activeStyle = filmStyles.value.firstOrNull { it.id == _activeStyleId.value }
        val baseBg = FilmStylePresetMapper.resolveBackgroundMode(activeStyle)
        val baseAnim = FilmStylePresetMapper.resolveTextAnimation(activeStyle)
        val baseMotif = FilmStylePresetMapper.resolveVisualMotif(activeStyle)
        val bgCycle = listOf(baseBg, ProceduralBackgroundMode.DUOTONE_RAYS, ProceduralBackgroundMode.AURORA_WAVES, ProceduralBackgroundMode.INK_WASH_LAYERS)
        val scenes = (1..sceneCount).map { idx ->
            StoryboardScene(
                id = "scene_$idx",
                sceneIndex = idx,
                title = "Babak $idx",
                narrationText = when (idx) {
                    1 -> "Pembukaan: ${prompt.take(70)}."
                    sceneCount -> "Penutup: Warisan abadi yang terus dikenang sepanjang masa."
                    else -> "Bagian $idx: Momen penting yang menggerakkan alur cerita utama."
                },
                visualPrompt = "Cinematic wide frame #$idx for: $prompt",
                cameraMovement = if (idx % 2 == 0) CameraMotionType.PAN_RIGHT else CameraMotionType.SLOW_PUSH_IN,
                styleSlug = _activeStyleId.value,
                durationUs = perSceneUs,
                mode = ProductionMode.CODE_BASED_FILM,
                sfxCue = if (idx == 1) "Deep Bass Boom" else "Subtle Whoosh",
                backgroundMode = bgCycle[(idx - 1) % bgCycle.size].id,
                textAnimation = baseAnim,
                visualMotif = baseMotif.id
            )
        }
        return StoryboardProject(
            id = "sb_${UUID.randomUUID().toString().take(8)}",
            userPrompt = prompt,
            filmTitle = prompt.split(" ").take(4).joinToString(" ").ifBlank { "AI Director Film" },
            logline = "Offline storyboard ($durationSeconds s, $languageCode, $narratorGender narrator)",
            languageCode = languageCode,
            narratorGender = narratorGender,
            musicMood = musicMood,
            scenes = scenes
        )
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
        val selectedDirectorId = settings.value.selectedProviders[AiCapability.DIRECTOR_SCRIPT]
            ?: "firebase_gemini_director"
        val useOffline = settings.value.demoModeEnabled || selectedDirectorId == "offline_demo_director"

        if (useOffline) {
            _storyboard.value = current.copy(
                scenes = current.scenes.map {
                    if (it.id == sceneId) {
                        it.copy(visualPrompt = "${it.visualPrompt} [Refined framing]", isGenerated = true)
                    } else it
                }
            )
            showNotice("Refined scene $sceneId locally.")
            return
        }

        viewModelScope.launch {
            _isDirectorBusy.value = true
            _directorError.value = null
            _directorStreamStatus.value = "Refining $sceneId with Gemini..."
            try {
                val refined = container.geminiDirectorService.regenerateSingleScene(current, sceneId)
                _storyboard.value = current.copy(
                    scenes = current.scenes.map { if (it.id == sceneId) refined else it }
                )
                showNotice("Regenerated scene \"${refined.title}\" via Gemini.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Scene regeneration timed out", e)
                _directorError.value = "Scene regeneration timed out."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Scene regeneration failed", e)
                _directorError.value = e.localizedMessage ?: "Scene regeneration failed."
            } finally {
                _isDirectorBusy.value = false
                _directorStreamStatus.value = null
            }
        }
    }

    // Gemini Nano Banana 2.1 Runtime Keyframe Generation (strict no-mock rule)
    fun generateAiKeyframeImage(prompt: String, aspectRatio: AspectRatioPreset) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val assetsDir = container.assetStorageManager.projectAssetsDir(timelineProject.value.projectId)
                val result = container.geminiImageService.generateKeyframeImage(prompt, aspectRatio, assetsDir)
                _imageGenState.value = ImageGenUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Nano Banana image gen timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Nano Banana image gen failed", e)
                _imageGenState.value = ImageGenUiState.Error(e.localizedMessage ?: "Image generation failed.")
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
        showNotice("Added AI keyframe (${result.width}x${result.height}) to Image Overlay track.")
    }

    // Dual-mode AI Voice TTS (Gemini 3.1 Flash TTS or Offline Android TextToSpeech)
    fun generateAndAddVoiceOver(
        scriptText: String,
        languageLabel: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        pitch: Float,
        useCloudGemini: Boolean
    ) {
        if (scriptText.isBlank()) return
        viewModelScope.launch {
            _voiceGenState.value = VoiceGenUiState.Loading(
                if (useCloudGemini) "Gemini 3.1 Flash TTS" else "Android Offline TTS"
            )
            try {
                val audioDir = container.assetStorageManager.projectAudioDir(timelineProject.value.projectId)
                val speech = if (useCloudGemini) {
                    container.voiceTtsService.synthesizeGeminiTts(
                        scriptText = scriptText,
                        languageCode = languageLabel,
                        voiceGender = voiceGender,
                        characterStyle = characterStyle,
                        outputDir = audioDir
                    )
                } else {
                    container.voiceTtsService.synthesizeOfflineAndroidTts(
                        scriptText = scriptText,
                        languageCode = languageLabel,
                        speed = speed,
                        pitch = pitch,
                        outputDir = audioDir
                    )
                }

                val newId = "vo_${UUID.randomUUID().toString().take(8)}"
                timelineController.appendClipSequentially(TrackType.VOICE_OVER) { startUs ->
                    TimelineClip.AudioClip(
                        id = newId,
                        label = "${speech.engineUsed.take(18)}: ${scriptText.take(14)}",
                        assetId = newId,
                        localUri = speech.uriString,
                        startTimeUs = startUs,
                        durationUs = speech.durationUs,
                        waveformPeaks = speech.waveformPeaks
                    )
                }
                _voiceGenState.value = VoiceGenUiState.Success(speech.engineUsed, speech.durationUs)
                showNotice("Added ${speech.engineUsed} clip to Voice-Over track.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG_VM, "Voice TTS timed out", e)
                _voiceGenState.value = VoiceGenUiState.Error("Voice synthesis timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG_VM, "Voice TTS failed", e)
                _voiceGenState.value = VoiceGenUiState.Error(e.localizedMessage ?: "Voice synthesis failed.")
            }
        }
    }

    fun sendStoryboardToTimeline() {
        val sb = _storyboard.value ?: return
        var cursorUs = 0L
        val videoClips = mutableListOf<TimelineClip>()
        val textClips = mutableListOf<TimelineClip>()
        val voiceClips = mutableListOf<TimelineClip>()
        val sfxClips = mutableListOf<TimelineClip>()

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
            voiceClips += TimelineClip.AudioClip(
                id = "dir_vo_${scene.sceneIndex}",
                label = "VO ${scene.sceneIndex} (${sb.languageCode})",
                assetId = "vo_${scene.id}",
                localUri = "demo://voice/${scene.id}",
                startTimeUs = cursorUs + 150_000L,
                durationUs = (scene.durationUs - 300_000L).coerceAtLeast(1_000_000L)
            )
            if (scene.sfxCue.isNotBlank()) {
                sfxClips += TimelineClip.AudioClip(
                    id = "dir_sfx_${scene.sceneIndex}",
                    label = scene.sfxCue,
                    assetId = "sfx_${scene.id}",
                    localUri = "demo://sfx/${scene.id}",
                    startTimeUs = cursorUs,
                    durationUs = 1_200_000L
                )
            }
            cursorUs += scene.durationUs
        }

        val musicTrack = TimelineClip.AudioClip(
            id = "dir_bgm",
            label = sb.musicMood,
            assetId = "bgm_director",
            localUri = "demo://music/director_score",
            startTimeUs = 0L,
            durationUs = cursorUs,
            gain = 0.4f,
            duckingEnabled = true
        )

        val tracks = defaultStudioTracks().map { track ->
            when (track.type) {
                TrackType.VIDEO -> track.copy(clips = videoClips)
                TrackType.TEXT_OVERLAY -> track.copy(clips = textClips)
                TrackType.VOICE_OVER -> track.copy(clips = voiceClips)
                TrackType.MUSIC -> track.copy(clips = listOf(musicTrack))
                TrackType.SFX -> track.copy(clips = sfxClips)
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
        viewModelScope.launch {
            container.projectRepository.createProject(newProject.title, newProject)
        }
        showNotice("Storyboard sent to native Timeline Editor.")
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

    fun toggleDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.updateSettings { it.copy(demoModeEnabled = enabled) }
        }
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
            val result = container.aiProviderRegistry.testProviderConnection(providerId)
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
