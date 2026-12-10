package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioEmptyState
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.components.WaveformBarsView
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.VoiceboxGenerationResult
import com.aistudio.aivideostudio.domain.model.VoiceboxHealthInfo
import com.aistudio.aivideostudio.domain.model.VoiceboxProfile
import com.example.viewmodel.VoiceboxUiState

@Composable
fun VoiceboxScreen(
    uiState: VoiceboxUiState,
    playingPreviewUri: String?,
    onSaveServerUrl: (String) -> Unit,
    onTestAndRefresh: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onCreateProfile: (name: String, description: String, language: String, voiceType: String, designPrompt: String, defaultEngine: String) -> Unit,
    onUploadSample: (profileId: String, audioUri: Uri, referenceText: String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onGenerateSpeech: (profileId: String, text: String, language: String, engine: String, instruct: String) -> Unit,
    onTogglePreview: (String) -> Unit,
    onAddToTimeline: (VoiceboxGenerationResult) -> Unit,
    onOpenEditor: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var serverUrlDraft by remember(uiState.serverUrl) { mutableStateOf(uiState.serverUrl) }
    var showCreateProfile by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var newProfileDesc by remember { mutableStateOf("") }
    var newProfileLang by remember { mutableStateOf("en") }
    var newProfileType by remember { mutableStateOf("cloned") }
    var newDesignPrompt by remember { mutableStateOf("") }
    var newProfileEngine by remember { mutableStateOf("qwen") }

    var sampleRefText by remember { mutableStateOf("") }
    var ttsText by remember { mutableStateOf("Selamat datang di AI Video Studio. Suara ini dihasilkan menggunakan Voicebox.") }
    var ttsLanguage by remember { mutableStateOf("en") }
    var ttsEngine by remember { mutableStateOf("qwen") }
    var ttsInstruct by remember { mutableStateOf("") }

    val selectedProfile = uiState.profiles.firstOrNull { it.id == uiState.selectedProfileId }

    val samplePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val pid = selectedProfile?.id
        if (uri != null && pid != null) {
            onUploadSample(pid, uri, sampleRefText)
        }
    }

    val engines = listOf(
        "qwen" to "Qwen3-TTS",
        "kokoro" to "Kokoro",
        "chatterbox" to "Chatterbox",
        "chatterbox_turbo" to "Chatterbox Turbo",
        "omnivoice" to "OmniVoice",
        "luxtts" to "LuxTTS"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "Voicebox AI Voice Studio",
                subtitle = "Voice Cloning • Voice Design • 9 TTS Engines",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Server Connection Card
            item {
                val health = uiState.health
                StudioPanelCard(
                    borderColor = if (health?.isReachable == true) {
                        StudioColors.EmeraldReady.copy(alpha = 0.45f)
                    } else {
                        StudioColors.ElectricCyan.copy(alpha = 0.35f)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Server Voicebox", style = MaterialTheme.typography.titleMedium)
                        if (health != null) {
                            StudioBadge(
                                text = if (health.isReachable) "ONLINE • ${health.detail}" else "OFFLINE (${health.status})",
                                color = if (health.isReachable) StudioColors.EmeraldReady else StudioColors.CrimsonPlayhead
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = serverUrlDraft,
                        onValueChange = { serverUrlDraft = it },
                        label = { Text("Voicebox Server URL (http://... atau https://...)") },
                        placeholder = { Text("http://192.168.1.10:17493") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voicebox_server_url_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveServerUrl(serverUrlDraft) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voicebox_save_url_button")
                        ) {
                            Text("Simpan URL")
                        }
                        OutlinedButton(
                            onClick = onTestAndRefresh,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voicebox_connect_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hubungkan & Muat")
                        }
                    }
                }
            }

            if (uiState.isBusy) {
                item {
                    StudioLoadingBanner(uiState.statusMessage ?: "Memproses permintaan ke server Voicebox...")
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                item {
                    StudioErrorBanner(uiState.errorMessage)
                }
            }

            // 2. Voice Profiles & Cloning Card
            item {
                StudioPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Profil Suara (${uiState.profiles.size})", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(
                            onClick = { showCreateProfile = !showCreateProfile },
                            modifier = Modifier.testTag("voicebox_toggle_create_profile")
                        ) {
                            Text(if (showCreateProfile) "Tutup Form" else "+ Buat Profil")
                        }
                    }

                    if (showCreateProfile) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            label = { Text("Nama Profil Suara") },
                            placeholder = { Text("Narator Dokumenter") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = newProfileDesc,
                            onValueChange = { newProfileDesc = it },
                            label = { Text("Deskripsi (Opsional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("cloned" to "Voice Cloning", "voice_design" to "Voice Design").forEach { (type, label) ->
                                FilterChip(
                                    selected = newProfileType == type,
                                    onClick = { newProfileType = type },
                                    label = { Text(label) }
                                )
                            }
                            listOf("en" to "EN", "zh" to "ZH").forEach { (code, label) ->
                                FilterChip(
                                    selected = newProfileLang == code,
                                    onClick = { newProfileLang = code },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (newProfileType == "voice_design") {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = newDesignPrompt,
                                onValueChange = { newDesignPrompt = it },
                                label = { Text("Deskripsi Karakter Suara (Voice Design)") },
                                placeholder = { Text("Warm, deep male narrator with calm cinematic pacing") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                onCreateProfile(
                                    newProfileName,
                                    newProfileDesc,
                                    newProfileLang,
                                    newProfileType,
                                    newDesignPrompt,
                                    newProfileEngine
                                )
                                newProfileName = ""
                                newProfileDesc = ""
                                newDesignPrompt = ""
                                showCreateProfile = false
                            },
                            enabled = newProfileName.isNotBlank() && !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Simpan Profil ke Voicebox")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.profiles.isEmpty()) {
                        Text(
                            "Belum ada profil dimuat. Hubungkan ke server Voicebox atau buat profil baru.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioColors.TextSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.profiles.forEach { profile ->
                                FilterChip(
                                    selected = profile.id == uiState.selectedProfileId,
                                    onClick = { onSelectProfile(profile.id) },
                                    label = { Text("${profile.name} (${profile.language})") }
                                )
                            }
                        }
                        if (selectedProfile != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(selectedProfile.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Tipe: ${selectedProfile.voiceType} • Bahasa: ${selectedProfile.language}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioColors.TextSecondary
                                    )
                                }
                                IconButton(onClick = { onDeleteProfile(selectedProfile.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Hapus Profil", tint = StudioColors.CrimsonPlayhead)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = sampleRefText,
                                onValueChange = { sampleRefText = it },
                                label = { Text("Transkrip Sampel Audio (untuk Voice Cloning)") },
                                placeholder = { Text("Ketik teks yang diucapkan dalam rekaman sampel...") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { samplePickerLauncher.launch("audio/*") },
                                enabled = sampleRefText.isNotBlank() && !uiState.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Unggah Sampel Suara (WAV/MP3)")
                            }
                        }
                    }
                }
            }

            // 3. Speech Generation Card
            item {
                StudioPanelCard {
                    Text("Sintesis Suara Voicebox", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ttsText,
                        onValueChange = { ttsText = it },
                        label = { Text("Naskah / Teks yang Akan Diucapkan") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voicebox_tts_text_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Pilih Engine TTS:", style = MaterialTheme.typography.labelMedium, color = StudioColors.TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        engines.forEach { (id, label) ->
                            FilterChip(
                                selected = ttsEngine == id,
                                onClick = { ttsEngine = id },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("en" to "English (en)", "zh" to "Chinese (zh)").forEach { (code, label) ->
                            FilterChip(
                                selected = ttsLanguage == code,
                                onClick = { ttsLanguage = code },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = ttsInstruct,
                        onValueChange = { ttsInstruct = it },
                        label = { Text("Instruksi Gaya Bicara (Opsional, Qwen/Chatterbox)") },
                        placeholder = { Text("Speak calmly with warm cinematic emphasis") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val pid = selectedProfile?.id ?: return@Button
                            onGenerateSpeech(pid, ttsText, ttsLanguage, ttsEngine, ttsInstruct)
                        },
                        enabled = selectedProfile != null && ttsText.isNotBlank() && !uiState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voicebox_generate_button")
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate Suara dengan Voicebox")
                    }
                }
            }

            // 4. Generated Audio List
            if (uiState.generations.isEmpty()) {
                item {
                    StudioEmptyState(
                        title = "Belum Ada Audio Voicebox",
                        description = "Pilih profil suara di atas, ketik naskah, dan tekan Generate Suara untuk membuat audio siap timeline.",
                        icon = Icons.Filled.GraphicEq
                    )
                }
            } else {
                items(uiState.generations, key = { it.generationId }) { item ->
                    val fileUri = Uri.fromFile(java.io.File(item.localAudioFilePath)).toString()
                    val isPlaying = playingPreviewUri == fileUri
                    StudioPanelCard(borderColor = StudioColors.ElectricCyan.copy(alpha = 0.35f)) {
                        Text(item.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Engine: ${item.engine ?: "qwen"} • Durasi: ${String.format("%.1f", item.durationMs / 1000.0)} dtk",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        WaveformBarsView(
                            peaks = item.waveformPeaks,
                            barColor = StudioColors.ElectricCyan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onTogglePreview(fileUri) },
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
                                onClick = {
                                    onAddToTimeline(item)
                                    onOpenEditor()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.CinemaAmber),
                                modifier = Modifier.weight(1f)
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
