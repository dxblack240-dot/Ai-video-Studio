package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.MultiTrackTimelineView
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.components.StudioVideoPreviewViewport
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.designsystem.theme.StudioMonoTextStyle
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ColorAdjustment
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.TransitionType
import com.aistudio.aivideostudio.domain.model.VideoTransform
import com.aistudio.aivideostudio.domain.model.VisualMotif
import com.aistudio.aivideostudio.videopreview.StudioCompositionPlayerController

private enum class EditorToolTab(val label: String) {
    TRIM_SPLIT("Trim & Split"),
    CODE_SCENE("Code Film"),
    TRANSFORM("Transform & Speed"),
    COLOR("Color & Filter"),
    TRANSITIONS("Transitions"),
    TEXT_SUBTITLE("Text & Subtitles"),
    AUDIO_MIX("Audio Mix")
}

@OptIn(ExperimentalApi::class, UnstableApi::class)
@Composable
fun VideoEditorScreen(
    project: TimelineProject,
    activeStyle: FilmStyleDefinition?,
    playheadUs: Long,
    isPlaying: Boolean,
    useHardwarePreview: Boolean,
    isPreparingPreview: Boolean,
    isImportingMedia: Boolean,
    compositionPlayerController: StudioCompositionPlayerController,
    selectedClipId: String?,
    selectedClip: TimelineClip?,
    canUndo: Boolean,
    canRedo: Boolean,
    onTogglePlay: () -> Unit,
    onToggleHardwarePreview: (Boolean) -> Unit,
    onSeekUs: (Long) -> Unit,
    onSelectClip: (String?) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onSetTrackVolume: (String, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSplit: () -> Unit,
    onTrimDelta: (deltaStartUs: Long, deltaDurationUs: Long) -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDelete: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onUpdateTransform: (VideoTransform) -> Unit,
    onUpdateColor: (ColorAdjustment) -> Unit,
    onSetTransition: (TransitionType) -> Unit,
    onAddText: (String, isSubtitle: Boolean) -> Unit,
    onUpdateText: (String) -> Unit,
    onUpdateProceduralSpec: (ProceduralSceneSpec) -> Unit,
    onImportMediaUri: (uri: String, label: String, isVideo: Boolean) -> Unit,
    onOpenExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(EditorToolTab.TRIM_SPLIT) }
    var newOverlayText by remember { mutableStateOf("") }

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val isVid = mime.startsWith("video/") || uri.toString().contains("video", ignoreCase = true)
            onImportMediaUri(uri.toString(), if (isVid) "Video Clip" else "Image Asset", isVid)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = project.title,
                subtitle = if (useHardwarePreview) "Media3 CompositionPlayer Preview" else "Native Multi-Track Timeline Editor",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("editor_undo_button")) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("editor_redo_button")) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = onOpenExport, modifier = Modifier.testTag("editor_export_button")) {
                        Icon(Icons.Filled.Publish, contentDescription = "Export MP4", tint = StudioColors.CinemaAmber)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Video Preview Viewport (Media3 CompositionPlayer HW Surface or Compose Canvas Scrub)
            item {
                val ratio = (project.config.width.toFloat() / project.config.height.toFloat()).coerceIn(0.5f, 2.2f)
                if (useHardwarePreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioColors.ElectricCyan, RoundedCornerShape(14.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    player = compositionPlayerController.getOrCreatePlayer()
                                }
                            },
                            update = { view ->
                                val targetPlayer = compositionPlayerController.getOrCreatePlayer()
                                if (view.player !== targetPlayer) {
                                    view.player = targetPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isPreparingPreview) {
                            CircularProgressIndicator(
                                color = StudioColors.ElectricCyan,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            StudioBadge(text = "MEDIA3 HW", color = StudioColors.ElectricCyan)
                        }
                    }
                } else {
                    StudioVideoPreviewViewport(
                        project = project,
                        playheadUs = playheadUs,
                        activeStyle = activeStyle,
                        timecodeText = TimeFormatter.formatTimecode(playheadUs, project.config.fps)
                    )
                }
            }

            // 2. Transport & Quick Action Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = onTogglePlay,
                            modifier = Modifier.testTag("editor_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play"
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPlaying) "Pause" else "Play")
                        }
                        Text(
                            text = "${TimeFormatter.formatTimecode(playheadUs)} / ${TimeFormatter.formatTimecode(project.totalDurationUs)}",
                            style = StudioMonoTextStyle,
                            color = StudioColors.TextSecondary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = useHardwarePreview,
                            onClick = { onToggleHardwarePreview(!useHardwarePreview) },
                            label = { Text(if (useHardwarePreview) "HW On" else "HW Preview") },
                            modifier = Modifier.testTag("editor_hw_preview_toggle")
                        )
                        OutlinedButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            enabled = !isImportingMedia,
                            modifier = Modifier.testTag("editor_import_media_button")
                        ) {
                            if (isImportingMedia) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Import media", modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isImportingMedia) "Importing..." else "Import")
                        }
                    }
                }
            }

            // 3. Multi-Track NLE Timeline
            item {
                MultiTrackTimelineView(
                    project = project,
                    playheadUs = playheadUs,
                    selectedClipId = selectedClipId,
                    onSeekUs = onSeekUs,
                    onSelectClip = onSelectClip,
                    onToggleTrackMute = onToggleTrackMute
                )
            }

            // 4. Tool Tabs
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorToolTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            // 5. Contextual Inspector Panel
            item {
                StudioPanelCard {
                    when (activeTab) {
                        EditorToolTab.TRIM_SPLIT -> {
                            Text(
                                text = selectedClip?.let { "Selected: ${it.label} (${TimeFormatter.formatDurationReadable(it.durationUs)})" }
                                    ?: "Tap any clip on the timeline to trim, split, copy, or delete.",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = onSplit, enabled = selectedClip != null, modifier = Modifier.testTag("editor_split_button")) {
                                    Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Split")
                                }
                                OutlinedButton(onClick = { onTrimDelta(0L, -500_000L) }, enabled = selectedClip != null) {
                                    Text("-0.5s End")
                                }
                                OutlinedButton(onClick = { onTrimDelta(0L, 500_000L) }, enabled = selectedClip != null) {
                                    Text("+0.5s End")
                                }
                                OutlinedButton(onClick = onCopy, enabled = selectedClip != null) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(onClick = onPaste) {
                                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Paste")
                                }
                                OutlinedButton(onClick = onDelete, enabled = selectedClip != null) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete")
                                }
                            }
                        }

                        EditorToolTab.CODE_SCENE -> {
                            val procClip = selectedClip as? TimelineClip.ProceduralFilmClip
                            if (procClip == null) {
                                Text(
                                    text = "Select a Code Film (Mode A) clip on the Video track to customize its procedural shaders, kinetic text, motif, and camera choreography.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioColors.TextSecondary
                                )
                            } else {
                                val spec = procClip.sceneSpec
                                val activeBg = ProceduralBackgroundMode.fromId(spec.backgroundMode)
                                val activeMotif = VisualMotif.fromId(spec.visualMotif)
                                Text("Lemo-Opuscar Scene: ${procClip.label}", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))

                                Text("Background Shader Engine", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ProceduralBackgroundMode.entries.forEach { bgMode ->
                                        FilterChip(
                                            selected = activeBg == bgMode,
                                            onClick = { onUpdateProceduralSpec(spec.copy(backgroundMode = bgMode.id)) },
                                            label = { Text(bgMode.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Kinetic Text Animation", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextAnimationType.entries.forEach { anim ->
                                        FilterChip(
                                            selected = spec.textAnimation == anim,
                                            onClick = { onUpdateProceduralSpec(spec.copy(textAnimation = anim)) },
                                            label = { Text(anim.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Framing Motif", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VisualMotif.entries.forEach { motif ->
                                        FilterChip(
                                            selected = activeMotif == motif,
                                            onClick = { onUpdateProceduralSpec(spec.copy(visualMotif = motif.id)) },
                                            label = { Text(motif.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Camera Motion", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CameraMotionType.entries.forEach { cam ->
                                        FilterChip(
                                            selected = spec.cameraMotion.type == cam,
                                            onClick = {
                                                onUpdateProceduralSpec(
                                                    spec.copy(cameraMotion = CameraMotionSpec(cam, spec.cameraMotion.intensity))
                                                )
                                            },
                                            label = { Text(cam.name.replace('_', ' ')) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Particle Density: ${(spec.particleDensity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = spec.particleDensity,
                                    onValueChange = { onUpdateProceduralSpec(spec.copy(particleDensity = it)) },
                                    valueRange = 0f..1f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Anamorphic Lens Flare", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = spec.anamorphicFlare,
                                        onCheckedChange = { onUpdateProceduralSpec(spec.copy(anamorphicFlare = it)) }
                                    )
                                }
                            }
                        }

                        EditorToolTab.TRANSFORM -> {
                            val currentTransform = when (selectedClip) {
                                is TimelineClip.VideoClip -> selectedClip.transform
                                is TimelineClip.ImageClip -> selectedClip.transform
                                else -> VideoTransform()
                            }
                            val currentSpeed = (selectedClip as? TimelineClip.VideoClip)?.speed ?: 1.0f
                            Text("Scale: ${"%.2f".format(currentTransform.scale)}x", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentTransform.scale,
                                onValueChange = { onUpdateTransform(currentTransform.copy(scale = it)) },
                                valueRange = 0.5f..2.5f,
                                enabled = selectedClip != null
                            )
                            Text("Rotate: ${currentTransform.rotationDegrees.toInt()}°", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentTransform.rotationDegrees,
                                onValueChange = { onUpdateTransform(currentTransform.copy(rotationDegrees = it)) },
                                valueRange = -180f..180f,
                                enabled = selectedClip != null
                            )
                            Text("Playback Speed: ${"%.2f".format(currentSpeed)}x", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentSpeed,
                                onValueChange = onSetSpeed,
                                valueRange = 0.25f..3.0f,
                                enabled = selectedClip is TimelineClip.VideoClip
                            )
                        }

                        EditorToolTab.COLOR -> {
                            val currentColor = when (selectedClip) {
                                is TimelineClip.VideoClip -> selectedClip.colorAdjustment
                                is TimelineClip.ImageClip -> selectedClip.colorAdjustment
                                else -> ColorAdjustment()
                            }
                            Text("Contrast: ${"%.2f".format(currentColor.contrast)}", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentColor.contrast,
                                onValueChange = { onUpdateColor(currentColor.copy(contrast = it)) },
                                valueRange = 0.5f..1.8f,
                                enabled = selectedClip != null
                            )
                            Text("Saturation: ${"%.2f".format(currentColor.saturation)}", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentColor.saturation,
                                onValueChange = { onUpdateColor(currentColor.copy(saturation = it)) },
                                valueRange = 0f..2.0f,
                                enabled = selectedClip != null
                            )
                            Text("Film Grain: ${"%.2f".format(currentColor.filmGrain)}", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = currentColor.filmGrain,
                                onValueChange = { onUpdateColor(currentColor.copy(filmGrain = it)) },
                                valueRange = 0f..1.0f,
                                enabled = selectedClip != null
                            )
                        }

                        EditorToolTab.TRANSITIONS -> {
                            Text("Clip Entrance Transition", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TransitionType.entries.forEach { tType ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onSetTransition(tType) },
                                        enabled = selectedClip != null,
                                        label = { Text(tType.name) }
                                    )
                                }
                            }
                        }

                        EditorToolTab.TEXT_SUBTITLE -> {
                            val editingTextClip = selectedClip as? TimelineClip.TextOverlayClip
                            OutlinedTextField(
                                value = newOverlayText,
                                onValueChange = { newOverlayText = it },
                                label = { Text(if (editingTextClip != null) "Edit or Add Text/Subtitle" else "New Text / Subtitle Cue") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    onAddText(newOverlayText, true)
                                    newOverlayText = ""
                                }) {
                                    Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Subtitle")
                                }
                                OutlinedButton(onClick = {
                                    onAddText(newOverlayText, false)
                                    newOverlayText = ""
                                }) {
                                    Text("Add Title")
                                }
                                if (editingTextClip != null && newOverlayText.isNotBlank()) {
                                    OutlinedButton(onClick = {
                                        onUpdateText(newOverlayText)
                                        newOverlayText = ""
                                    }) {
                                        Text("Update Selected")
                                    }
                                }
                            }
                        }

                        EditorToolTab.AUDIO_MIX -> {
                            Text("Track Mixer & Volume", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            project.tracks.filter {
                                it.type == com.aistudio.aivideostudio.domain.model.TrackType.VOICE_OVER ||
                                    it.type == com.aistudio.aivideostudio.domain.model.TrackType.MUSIC ||
                                    it.type == com.aistudio.aivideostudio.domain.model.TrackType.SFX
                            }.forEach { track ->
                                Text(
                                    text = "${track.name}: ${(track.volume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Slider(
                                    value = track.volume,
                                    onValueChange = { onSetTrackVolume(track.id, it) },
                                    valueRange = 0f..1.5f
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
