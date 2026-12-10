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
import androidx.compose.material3.OutlinedButton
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
    onToggleDemoMode: (Boolean) -> Unit,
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
                subtitle = "Google Cloud Account • AI Providers • Offline Mode",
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
                StudioPanelCard {
                    Text("Engine Preferences", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline Demo Mode", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Use local procedural & demo assets without cloud API keys.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.demoModeEnabled,
                            onCheckedChange = onToggleDemoMode,
                            modifier = Modifier.testTag("settings_demo_mode_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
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
                    BillingTier.OFFLINE_FREE, BillingTier.FREE_APP_CHECK -> StudioColors.EmeraldReady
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
