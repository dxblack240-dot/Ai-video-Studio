package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.AiProviderDescriptor
import com.aistudio.aivideostudio.domain.model.BillingTier
import com.aistudio.aivideostudio.domain.model.ProviderHealthResult
import com.aistudio.aivideostudio.domain.repository.StudioSettings

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    providers: List<AiProviderDescriptor>,
    healthResults: Map<String, ProviderHealthResult>,
    signedInDisplayName: String,
    signedInEmail: String?,
    isLocalMode: Boolean = false,
    isCloudAuthAvailable: Boolean = true,
    onSignOut: () -> Unit,
    onUpdateProxyUrl: (String) -> Unit,
    onUpdateVoiceboxUrl: (String) -> Unit = {},
    onToggleAutoDuck: (Boolean) -> Unit,
    onSelectProvider: (AiCapability, String) -> Unit,
    onTestProvider: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "Studio Settings & Providers",
                subtitle = "v2.1 Online-Only • Cloud Proxy • AI Providers",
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
            item {
                StudioPanelCard(
                    borderColor = if (isLocalMode) {
                        StudioColors.CinemaAmber.copy(alpha = 0.45f)
                    } else {
                        StudioColors.EmeraldReady.copy(alpha = 0.45f)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StudioBadge(
                                text = if (isLocalMode) "LOCAL STUDIO MODE" else "GOOGLE ACCOUNT CONNECTED",
                                color = if (isLocalMode) StudioColors.CinemaAmber else StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(signedInDisplayName, style = MaterialTheme.typography.titleMedium)
                            val subtitleText = when {
                                !signedInEmail.isNullOrBlank() -> signedInEmail
                                isLocalMode && !isCloudAuthAvailable -> "Offline workspace (google-services.json not bundled)"
                                isLocalMode -> "Offline workspace (Cloud Sync paused)"
                                else -> null
                            }
                            if (!subtitleText.isNullOrBlank()) {
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioColors.TextSecondary
                                )
                            }
                        }
                        if (!isLocalMode || isCloudAuthAvailable) {
                            OutlinedButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (isLocalMode) StudioColors.CinemaAmber else StudioColors.CrimsonPlayhead
                                ),
                                modifier = Modifier.testTag("settings_sign_out_button")
                            ) {
                                Text(if (isLocalMode) "Sign In" else "Sign Out")
                            }
                        }
                    }
                }
            }

            item {
                var proxyDraft by remember(settings.proxyBaseUrl) { mutableStateOf(settings.proxyBaseUrl) }
                StudioPanelCard {
                    Text("Backend Proxy & Engine Preferences", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = proxyDraft,
                        onValueChange = { proxyDraft = it },
                        label = { Text("Backend Proxy URL (https://...)") },
                        placeholder = { Text("https://api.example.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_proxy_url_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Digunakan untuk Veo/Omni, Runway, Kling, Lyria 3.5, & ElevenLabs.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateProxyUrl(proxyDraft) },
                            modifier = Modifier.testTag("settings_save_proxy_button")
                        ) {
                            Text("Simpan URL")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    var voiceboxDraft by remember(settings.voiceboxBaseUrl) { mutableStateOf(settings.voiceboxBaseUrl) }
                    OutlinedTextField(
                        value = voiceboxDraft,
                        onValueChange = { voiceboxDraft = it },
                        label = { Text("Voicebox Server URL (http://... atau https://...)") },
                        placeholder = { Text("http://192.168.1.10:17493") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_voicebox_url_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Server Voicebox (Voice Cloning, Voice Design, & 9 Engine TTS).",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateVoiceboxUrl(voiceboxDraft) },
                            modifier = Modifier.testTag("settings_save_voicebox_button")
                        ) {
                            Text("Simpan Voicebox")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Duck Music on Voice-Over", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Automatically lowers background music gain when narration plays.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.autoDuckMusic,
                            onCheckedChange = onToggleAutoDuck
                        )
                    }
                }
            }

            item {
                Text("Modular AI Provider Registry", style = MaterialTheme.typography.titleLarge)
            }

            items(providers, key = { it.id }) { provider ->
                val isSelected = settings.selectedProviders[provider.capability] == provider.id
                val health = healthResults[provider.id]
                val badgeColor = when (provider.billingTier) {
                    BillingTier.FREE_APP_CHECK -> StudioColors.EmeraldReady
                    BillingTier.FREEMIUM_NON_COMMERCIAL -> StudioColors.ElectricCyan
                    BillingTier.PAID_BLAZE, BillingTier.PAID_METERED -> StudioColors.CinemaAmber
                }

                StudioPanelCard(
                    borderColor = if (isSelected) StudioColors.CinemaAmber else StudioColors.StudioBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioBadge(provider.capability.name, StudioColors.TextSecondary)
                        StudioBadge(provider.billingTier.label, badgeColor)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(provider.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${provider.costHint} — ${provider.notes}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioColors.TextSecondary
                    )
                    if (health != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${if (health.isReady) "READY" else "OFFLINE"} (${health.latencyMs}ms): ${health.statusMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (health.isReady) StudioColors.EmeraldReady else StudioColors.CrimsonPlayhead
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onSelectProvider(provider.capability, provider.id) }) {
                            Text(if (isSelected) "Active" else "Set Default")
                        }
                        OutlinedButton(onClick = { onTestProvider(provider.id) }) {
                            Text("Test Connection")
                        }
                    }
                }
            }
        }
    }
}
