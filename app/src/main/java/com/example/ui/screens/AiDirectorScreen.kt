package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioEmptyState
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.StoryboardProject
import com.example.R

@Composable
fun AiDirectorScreen(
    storyboard: StoryboardProject?,
    isBusy: Boolean,
    streamStatus: String?,
    errorMessage: String?,
    onGenerateStoryboard: (prompt: String, durationSec: Int, lang: String, gender: String, mood: String) -> Unit,
    onRetryOffline: (prompt: String, durationSec: Int, lang: String, gender: String, mood: String) -> Unit,
    onUpdateScene: (sceneId: String, title: String, narration: String, visualPrompt: String) -> Unit,
    onRegenerateScene: (sceneId: String) -> Unit,
    onSendToTimeline: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var prompt by remember {
        mutableStateOf(
            "Buat video sinematik berdurasi 60 detik tentang sejarah Kerajaan Majapahit. Gunakan narator pria berbahasa Indonesia, musik orkestra dramatis, visual sinematik, subtitle otomatis, dan transisi profesional."
        )
    }
    var durationSec by remember { mutableFloatStateOf(60f) }
    var language by remember { mutableStateOf("id") }
    var gender by remember { mutableStateOf("male") }
    var musicMood by remember { mutableStateOf("Dramatic Orchestral") }
    var editingSceneId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Film Director",
                subtitle = "Concept -> Script -> Editable Storyboard -> Native Timeline",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(MaterialTheme.shapes.medium)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_director_banner),
                        contentDescription = "AI Film Director holographic storyboard banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(StudioColors.ObsidianBg.copy(alpha = 0.88f), Color.Transparent)
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(16.dp)
                    ) {
                        StudioBadge("MULTI-SCENE ORCHESTRATOR", StudioColors.CinemaAmber)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Describe your film in Indonesian or English",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                }
            }

            item {
                StudioPanelCard {
                    Text("Creative Brief", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Film instruction") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("director_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Target Duration: ${durationSec.toInt()} seconds",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = durationSec,
                        onValueChange = { durationSec = it },
                        valueRange = 15f..120f,
                        steps = 6
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = language == "id",
                            onClick = { language = "id" },
                            label = { Text("Bahasa ID") }
                        )
                        FilterChip(
                            selected = language == "en",
                            onClick = { language = "en" },
                            label = { Text("English") }
                        )
                        FilterChip(
                            selected = gender == "male",
                            onClick = { gender = "male" },
                            label = { Text("Male VO") }
                        )
                        FilterChip(
                            selected = gender == "female",
                            onClick = { gender = "female" },
                            label = { Text("Female VO") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onGenerateStoryboard(prompt, durationSec.toInt(), language, gender, musicMood)
                        },
                        enabled = !isBusy && prompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("director_generate_storyboard_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.CinemaAmber,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Storyboard & Script")
                    }
                }
            }

            if (isBusy) {
                item {
                    StudioLoadingBanner(
                        streamStatus ?: "AI Director is structuring script, scenes, camera motion, and subtitle cues..."
                    )
                }
            }

            if (!isBusy && !errorMessage.isNullOrBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioErrorBanner(errorMessage)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onGenerateStoryboard(prompt, durationSec.toInt(), language, gender, musicMood)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("director_retry_gemini_button")
                            ) {
                                Text("Retry Gemini")
                            }
                            OutlinedButton(
                                onClick = {
                                    onRetryOffline(prompt, durationSec.toInt(), language, gender, musicMood)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("director_offline_fallback_button")
                            ) {
                                Text("Use Offline Storyboard")
                            }
                        }
                    }
                }
            }

            if (storyboard == null && !isBusy) {
                item {
                    StudioEmptyState(
                        title = "No Storyboard Generated Yet",
                        description = "Tap Generate Storyboard & Script above to plan scenes, voice narration, music mood, and subtitles before producing.",
                        icon = Icons.Filled.AutoAwesome
                    )
                }
            } else if (storyboard != null) {
                item {
                    StudioPanelCard(
                        containerColor = StudioColors.StudioSurfaceElevated,
                        borderColor = StudioColors.ElectricCyan.copy(alpha = 0.45f)
                    ) {
                        Text(storyboard.filmTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = storyboard.logline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onSendToTimeline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("director_send_to_timeline_button")
                        ) {
                            Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Storyboard to Native Timeline")
                        }
                    }
                }

                items(storyboard.scenes, key = { it.id }) { scene ->
                    val isEditing = editingSceneId == scene.id
                    var editTitle by remember(scene.id, scene.title) { mutableStateOf(scene.title) }
                    var editNarration by remember(scene.id, scene.narrationText) { mutableStateOf(scene.narrationText) }
                    var editVisual by remember(scene.id, scene.visualPrompt) { mutableStateOf(scene.visualPrompt) }

                    StudioPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                StudioBadge("SCENE ${scene.sceneIndex}", StudioColors.CinemaAmber)
                                StudioBadge(TimeFormatter.formatDurationReadable(scene.durationUs), StudioColors.ElectricCyan)
                            }
                            Row {
                                OutlinedButton(
                                    onClick = { editingSceneId = if (isEditing) null else scene.id }
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit scene", modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isEditing) "Done" else "Edit")
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                OutlinedButton(onClick = { onRegenerateScene(scene.id) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Regenerate scene", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (isEditing) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Scene Title") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = editNarration,
                                onValueChange = { editNarration = it },
                                label = { Text("Narration / Subtitle") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = editVisual,
                                onValueChange = { editVisual = it },
                                label = { Text("Visual Prompt") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onUpdateScene(scene.id, editTitle, editNarration, editVisual)
                                    editingSceneId = null
                                }
                            ) {
                                Text("Save Scene Changes")
                            }
                        } else {
                            Text(scene.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Narration: ${scene.narrationText}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Visual: ${scene.visualPrompt}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Camera: ${scene.cameraMovement.name} • Engine: ${scene.backgroundMode} • Type: ${scene.textAnimation.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.ElectricCyan
                            )
                            Text(
                                text = "Motif: ${scene.visualMotif} • SFX: ${scene.sfxCue.ifBlank { "None" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.CinemaAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
