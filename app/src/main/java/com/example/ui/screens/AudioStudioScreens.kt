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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.aiproviders.GeneratedMusicResult
import com.aistudio.aivideostudio.aiproviders.GeneratedSfxResult
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.components.WaveformBarsView
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.example.viewmodel.MusicGenUiState
import com.example.viewmodel.SfxGenUiState
import com.example.viewmodel.VoiceGenUiState

@Composable
fun VoiceStudioScreen(
    voiceGenState: VoiceGenUiState,
    playingPreviewUri: String?,
    onTogglePreview: (String) -> Unit,
    onSynthesizeVoice: (
        scriptText: String,
        languageLabel: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        providerId: String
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
    var selectedProviderId by remember { mutableStateOf("firebase_gemini_tts") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Voice Studio",
                subtitle = "Online-Only • Gemini 3.8 Flash TTS & ElevenLabs v4",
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
                    Text("Provider Suara AI (Online)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedProviderId == "firebase_gemini_tts",
                            onClick = { selectedProviderId = "firebase_gemini_tts" },
                            label = { Text("Gemini 3.8 Flash TTS") }
                        )
                        FilterChip(
                            selected = selectedProviderId == "elevenlabs_tts_proxy",
                            onClick = { selectedProviderId = "elevenlabs_tts_proxy" },
                            label = { Text("ElevenLabs v4 (Proxy)") }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Naskah Narasi", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        label = { Text("Teks yang akan disuarakan") },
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
                    Text("Kecepatan Bicara: ${"%.2f".format(speed)}x", style = MaterialTheme.typography.labelLarge)
                    Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.7f..1.3f)
                }
            }

            item {
                StudioPanelCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("VOICE-OVER TRACK", StudioColors.EmeraldReady)
                        StudioBadge(
                            if (selectedProviderId == "firebase_gemini_tts") "GEMINI 3.8 FLASH TTS" else "ELEVENLABS V4",
                            StudioColors.ElectricCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val waveform = (voiceGenState as? VoiceGenUiState.Success)?.result?.waveformPeaks
                        ?: listOf(0.2f, 0.5f, 0.7f, 0.4f, 0.8f, 0.6f, 0.4f, 0.7f, 0.5f, 0.3f)
                    WaveformBarsView(
                        peaks = waveform,
                        barColor = StudioColors.EmeraldReady,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSynthesizeVoice(scriptText, language, voiceGender, voiceCharacter, speed, selectedProviderId)
                        },
                        enabled = voiceGenState !is VoiceGenUiState.Loading && scriptText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Voice AI & Tambah ke Track")
                    }

                    when (voiceGenState) {
                        VoiceGenUiState.Idle -> Unit
                        is VoiceGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioLoadingBanner("Menghasilkan audio narasi via ${voiceGenState.engineLabel}...")
                        }
                        is VoiceGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(voiceGenState.message)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    onSynthesizeVoice(scriptText, language, voiceGender, voiceCharacter, speed, selectedProviderId)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                        is VoiceGenUiState.Success -> {
                            val res = voiceGenState.result
                            val isPlaying = playingPreviewUri == res.uriString
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge(
                                "${res.engineUsed} • ${TimeFormatter.formatDurationReadable(res.durationUs)}",
                                StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTogglePreview(res.uriString) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPlaying) "Stop Preview" else "Putar Preview")
                                }
                                OutlinedButton(
                                    onClick = onOpenEditor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("voice_open_editor_button")
                                ) {
                                    Text("Buka Timeline")
                                }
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
    musicGenState: MusicGenUiState,
    playingPreviewUri: String?,
    onTogglePreview: (String) -> Unit,
    onGenerateMusic: (prompt: String, genre: String, mood: String, instrumentalOnly: Boolean, durationSec: Int) -> Unit,
    onAddMusicToTimeline: (result: GeneratedMusicResult, label: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var musicPrompt by remember { mutableStateOf("Dramatic orchestral score with deep brass, sweeping strings, and Nusantara bronze percussion.") }
    var genre by remember { mutableStateOf("Orchestral") }
    var mood by remember { mutableStateOf("Dramatic") }
    var instrumentalOnly by remember { mutableStateOf(true) }
    var durationSec by remember { mutableFloatStateOf(30f) }

    val genres = listOf("Orchestral", "Cinematic", "Ambient", "Electronic", "Documentary", "Sci-Fi", "Fantasy", "Action")
    val moods = listOf("Dramatic", "Inspiring", "Tense", "Mysterious", "Calm", "Energetic")

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Music Studio",
                subtitle = "Online-Only • Google Lyria 3.5 (44.1 kHz Stereo)",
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
                    StudioBadge("GOOGLE LYRIA 3.5 • ONLINE", StudioColors.IndigoTrack)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Deskripsi Musik (Text-to-Music)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = musicPrompt,
                        onValueChange = { musicPrompt = it },
                        label = { Text("Prompt musik AI") },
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
                        FilterChip(selected = !instrumentalOnly, onClick = { instrumentalOnly = false }, label = { Text("Dengan Vokal") })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Durasi: ${durationSec.toInt()} detik", style = MaterialTheme.typography.labelLarge)
                    Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 10f..90f)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onGenerateMusic(musicPrompt, genre, mood, instrumentalOnly, durationSec.toInt()) },
                        enabled = musicGenState !is MusicGenUiState.Loading && musicPrompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Musik AI (Lyria 3.5)")
                    }

                    when (musicGenState) {
                        MusicGenUiState.Idle -> Unit
                        is MusicGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (musicGenState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StudioLoadingBanner(musicGenState.stage)
                        }
                        is MusicGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(musicGenState.message)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onGenerateMusic(musicPrompt, genre, mood, instrumentalOnly, durationSec.toInt()) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                        is MusicGenUiState.Success -> {
                            val res = musicGenState.result
                            val isPlaying = playingPreviewUri == res.uriString
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge(
                                "AUDIO SIAP • ${TimeFormatter.formatDurationReadable(res.durationUs)}",
                                StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            WaveformBarsView(
                                peaks = res.waveformPeaks,
                                barColor = StudioColors.IndigoTrack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTogglePreview(res.uriString) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPlaying) "Stop" else "Putar")
                                }
                                Button(
                                    onClick = { onAddMusicToTimeline(res, "$mood $genre Score") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StudioColors.EmeraldReady,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    Icon(Icons.Filled.AddToQueue, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ke Timeline")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SoundEffectsScreen(
    sfxGenState: SfxGenUiState,
    playingPreviewUri: String?,
    onTogglePreview: (String) -> Unit,
    onGenerateSfx: (prompt: String, category: String, durationSec: Int) -> Unit,
    onAddSfxToTimeline: (result: GeneratedSfxResult, label: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sfxPrompt by remember { mutableStateOf("Deep cinematic whoosh into metallic impact") }
    var selectedCategory by remember { mutableStateOf("Cinematic") }
    var durationSec by remember { mutableFloatStateOf(3f) }
    val categories = listOf(
        "Nature", "Cinematic", "Whoosh", "Impact", "Explosion",
        "Ambience", "Footsteps", "Mechanical", "Transition", "Sci-Fi"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Sound Effects",
                subtitle = "Online-Only • ElevenLabs SFX v3",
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
                    StudioBadge("ELEVENLABS SFX V3 • ONLINE", StudioColors.CrimsonPlayhead)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Generator Sound Effects (Text-to-SFX)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sfxPrompt,
                        onValueChange = { sfxPrompt = it },
                        label = { Text("Deskripsikan efek suara") },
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Durasi SFX: ${durationSec.toInt()} detik", style = MaterialTheme.typography.labelLarge)
                    Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 1f..15f, steps = 13)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onGenerateSfx(sfxPrompt, selectedCategory, durationSec.toInt()) },
                        enabled = sfxGenState !is SfxGenUiState.Loading && sfxPrompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sfx_add_timeline_button")
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate SFX AI (ElevenLabs v3)")
                    }

                    when (sfxGenState) {
                        SfxGenUiState.Idle -> Unit
                        is SfxGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (sfxGenState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StudioLoadingBanner(sfxGenState.stage)
                        }
                        is SfxGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(sfxGenState.message)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onGenerateSfx(sfxPrompt, selectedCategory, durationSec.toInt()) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                        is SfxGenUiState.Success -> {
                            val res = sfxGenState.result
                            val isPlaying = playingPreviewUri == res.uriString
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge(
                                "SFX SIAP • ${TimeFormatter.formatDurationReadable(res.durationUs)}",
                                StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            WaveformBarsView(
                                peaks = res.waveformPeaks,
                                barColor = StudioColors.CrimsonPlayhead,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTogglePreview(res.uriString) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPlaying) "Stop" else "Putar")
                                }
                                Button(
                                    onClick = { onAddSfxToTimeline(res, "$selectedCategory: ${sfxPrompt.take(16)}") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StudioColors.EmeraldReady,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    Icon(Icons.Filled.AddToQueue, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Ke Timeline")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
