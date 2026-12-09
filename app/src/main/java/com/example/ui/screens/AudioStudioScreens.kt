package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.components.WaveformBarsView
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.example.viewmodel.VoiceGenUiState

@Composable
fun VoiceStudioScreen(
    voiceGenState: VoiceGenUiState,
    onSynthesizeVoice: (
        scriptText: String,
        languageLabel: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        pitch: Float,
        useCloudGemini: Boolean
    ) -> Unit,
    onOpenEditor: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var scriptText by remember {
        mutableStateOf("Di masa kejayaan Majapahit, armada maritim Nusantara menyatukan samudra dengan keberanian dan kebijaksanaan.")
    }
    var language by remember { mutableStateOf("Bahasa Indonesia") }
    var voiceGender by remember { mutableStateOf("Male Narrator") }
    var voiceCharacter by remember { mutableStateOf("Documentary Epic") }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var pitch by remember { mutableFloatStateOf(1.0f) }
    var useCloudGemini by remember { mutableStateOf(true) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Voice Studio",
                subtitle = "Gemini 3.1 Flash TTS • Offline Android TTS Fallback",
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
                StudioPanelCard {
                    Text("Voice Synthesis Engine", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = useCloudGemini,
                            onClick = { useCloudGemini = true },
                            label = { Text("Gemini 3.1 Flash TTS (Cloud)") }
                        )
                        FilterChip(
                            selected = !useCloudGemini,
                            onClick = { useCloudGemini = false },
                            label = { Text("Android System TTS (Offline)") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Narration Script", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        label = { Text("Text to synthesize") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_script_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Bahasa Indonesia", "English").forEach { lang ->
                            FilterChip(selected = language == lang, onClick = { language = lang }, label = { Text(lang) })
                        }
                        listOf("Male Narrator", "Female Narrator").forEach { g ->
                            FilterChip(selected = voiceGender == g, onClick = { voiceGender = g }, label = { Text(g) })
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Documentary Epic", "Calm Storyteller", "News Anchor", "Energetic Promo").forEach { c ->
                            FilterChip(selected = voiceCharacter == c, onClick = { voiceCharacter = c }, label = { Text(c) })
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Speed: ${"%.2f".format(speed)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.7f..1.4f)
                    Text("Pitch: ${"%.2f".format(pitch)}", style = MaterialTheme.typography.labelLarge)
                    Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.7f..1.3f)
                }
            }

            item {
                StudioPanelCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("VOICE-OVER TRACK", StudioColors.EmeraldReady)
                        StudioBadge(
                            if (useCloudGemini) "GEMINI 3.1 FLASH TTS" else "ANDROID OFFLINE TTS",
                            StudioColors.ElectricCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    WaveformBarsView(
                        peaks = listOf(0.2f, 0.7f, 0.9f, 0.5f, 0.8f, 0.4f, 0.85f, 0.65f, 0.35f, 0.75f, 0.55f, 0.25f),
                        barColor = StudioColors.EmeraldReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSynthesizeVoice(scriptText, language, voiceGender, voiceCharacter, speed, pitch, useCloudGemini)
                        },
                        enabled = voiceGenState !is VoiceGenUiState.Loading && scriptText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (useCloudGemini) "Synthesize Gemini Voice & Add to Track"
                            else "Synthesize Offline Voice & Add to Track"
                        )
                    }

                    when (voiceGenState) {
                        VoiceGenUiState.Idle -> Unit
                        is VoiceGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioLoadingBanner("Synthesizing WAV narration via ${voiceGenState.engineLabel}...")
                        }
                        is VoiceGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(voiceGenState.message)
                        }
                        is VoiceGenUiState.Success -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge(
                                "${voiceGenState.engineUsed} • ${TimeFormatter.formatDurationReadable(voiceGenState.durationUs)}",
                                StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenEditor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_open_editor_button")
                            ) {
                                Text("Open Timeline Editor")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MusicStudioScreen(
    onAddMusicToTimeline: (label: String, durationSec: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var musicPrompt by remember { mutableStateOf("Dramatic orchestral score with deep brass, sweeping strings, and Nusantara bronze percussion.") }
    var genre by remember { mutableStateOf("Orchestral") }
    var mood by remember { mutableStateOf("Dramatic") }
    var instrumentalOnly by remember { mutableStateOf(true) }
    var durationSec by remember { mutableFloatStateOf(30f) }

    val genres = listOf("Orchestral", "Documentary", "Ambient", "Sci-Fi", "Fantasy", "Horror", "Action", "Electronic", "Romantic")
    val moods = listOf("Dramatic", "Inspiring", "Tense", "Mysterious", "Calm", "Energetic")

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Music Studio",
                subtitle = "Lyria / ElevenLabs Adapters + Native Pad Synth",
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
                StudioPanelCard {
                    Text("Soundtrack Description", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = musicPrompt,
                        onValueChange = { musicPrompt = it },
                        label = { Text("Text-to-music prompt") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Genre", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genres.forEach { g ->
                            FilterChip(selected = genre == g, onClick = { genre = g }, label = { Text(g) })
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Mood", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        moods.forEach { m ->
                            FilterChip(selected = mood == m, onClick = { mood = m }, label = { Text(m) })
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = instrumentalOnly, onClick = { instrumentalOnly = true }, label = { Text("Instrumental") })
                        FilterChip(selected = !instrumentalOnly, onClick = { instrumentalOnly = false }, label = { Text("With Vocals") })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Duration: ${durationSec.toInt()}s", style = MaterialTheme.typography.labelLarge)
                    Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 10f..90f)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onAddMusicToTimeline("$mood $genre Score", durationSec.toInt()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Soundtrack to Music Track")
                    }
                }
            }
        }
    }
}

@Composable
fun SoundEffectsScreen(
    onAddSfxToTimeline: (label: String, durationSec: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sfxPrompt by remember { mutableStateOf("Deep cinematic whoosh into metallic impact") }
    var selectedCategory by remember { mutableStateOf("Cinematic") }
    val categories = listOf(
        "Nature", "Environment", "Cinematic", "Whoosh", "Impact", "Explosion",
        "Ambient", "Footsteps", "Mechanical", "Transition", "Horror", "Sci-fi"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Sound Effects",
                subtitle = "Text-to-SFX + Native Offline Foley Library",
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
                StudioPanelCard {
                    Text("SFX Generator & Categories", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sfxPrompt,
                        onValueChange = { sfxPrompt = it },
                        label = { Text("Describe sound effect") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sfx_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onAddSfxToTimeline("$selectedCategory: ${sfxPrompt.take(18)}", 2) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sfx_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add SFX to Timeline")
                    }
                }
            }

            item {
                StudioPanelCard {
                    Text("Built-in Offline Foley Presets", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(
                        "Deep Sub Boom" to 2,
                        "Fast Air Whoosh" to 1,
                        "Forest Wind Ambience" to 6,
                        "Sci-Fi UI Chirp" to 1,
                        "Thunder Rumble" to 4
                    ).forEach { (preset, dur) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("$preset (${dur}s)", style = MaterialTheme.typography.bodyLarge)
                            Button(onClick = { onAddSfxToTimeline(preset, dur) }) {
                                Icon(Icons.Filled.AddToQueue, contentDescription = "Add $preset")
                            }
                        }
                    }
                }
            }
        }
    }
}
