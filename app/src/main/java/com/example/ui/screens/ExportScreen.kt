package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.DeviceHardwareProfile
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.exportengine.ExportProgressState

@Composable
fun ExportScreen(
    project: TimelineProject,
    hardwareProfile: DeviceHardwareProfile?,
    selectedResolution: ResolutionPreset,
    selectedFps: FpsPreset,
    exportState: ExportProgressState,
    onSelectResolution: (ResolutionPreset) -> Unit,
    onSelectFps: (FpsPreset) -> Unit,
    onStartExport: (ResolutionPreset, FpsPreset, useHevc: Boolean) -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var useHevc by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Export proceeds regardless; notification is optional foreground progress feedback
        onStartExport(selectedResolution, selectedFps, useHevc)
    }

    fun launchExport() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onStartExport(selectedResolution, selectedFps, useHevc)
    }

    val estimatedMb = remember(project.totalDurationUs, selectedResolution) {
        val sec = (project.totalDurationUs / 1_000_000.0).coerceAtLeast(1.0)
        ((selectedResolution.bitrateBps / 8.0) * sec / (1024.0 * 1024.0))
    }
    val isExportRunning = exportState is ExportProgressState.Preparing || exportState is ExportProgressState.Rendering

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "Export MP4",
                subtitle = "Native Media3 Transformer + WorkManager Pipeline",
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
                StudioPanelCard(containerColor = StudioColors.StudioSurfaceElevated) {
                    Text(project.title, style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Duration: ${TimeFormatter.formatDurationReadable(project.totalDurationUs)} • Est. Size: ${"%.1f".format(estimatedMb)} MB",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioColors.TextSecondary
                    )
                    if (hardwareProfile != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        StudioBadge(
                            text = "RAM: ${hardwareProfile.totalRamMb}MB • Max HW: ${hardwareProfile.maxSupportedWidth}x${hardwareProfile.maxSupportedHeight} @ ${hardwareProfile.maxSupportedFps}fps",
                            color = StudioColors.ElectricCyan
                        )
                    }
                }
            }

            item {
                StudioPanelCard {
                    Text("Adaptive Resolution", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ResolutionPreset.entries.forEach { res ->
                            val supported = res != ResolutionPreset.UHD_4K || (hardwareProfile?.supports4kExport == true)
                            FilterChip(
                                selected = selectedResolution == res,
                                onClick = { onSelectResolution(res) },
                                enabled = supported && !isExportRunning,
                                label = { Text(res.label.substringBefore(" ")) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Frame Rate", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FpsPreset.entries.forEach { fps ->
                            val supported = fps != FpsPreset.FPS_60 || (hardwareProfile?.supports60FpsExport == true)
                            FilterChip(
                                selected = selectedFps == fps,
                                onClick = { onSelectFps(fps) },
                                enabled = supported && !isExportRunning,
                                label = { Text("${fps.fps}fps") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Video Codec", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !useHevc,
                            onClick = { useHevc = false },
                            enabled = !isExportRunning,
                            label = { Text("H.264 (Universal)") }
                        )
                        FilterChip(
                            selected = useHevc,
                            onClick = { useHevc = true },
                            enabled = !isExportRunning && (hardwareProfile?.supportsHevc == true),
                            label = { Text("H.265 (HEVC)") }
                        )
                    }
                }
            }

            // Export Progress / Result Card
            when (exportState) {
                ExportProgressState.Idle -> {
                    item {
                        Button(
                            onClick = ::launchExport,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_start_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioColors.CinemaAmber,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Filled.Publish, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Start Native MP4 Render")
                        }
                    }
                }
                is ExportProgressState.Preparing -> {
                    item {
                        StudioPanelCard {
                            Text("Preparing Export...", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(exportState.stage, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = onCancelExport, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Filled.Cancel, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancel")
                            }
                        }
                    }
                }
                is ExportProgressState.Rendering -> {
                    item {
                        StudioPanelCard {
                            Text("Rendering MP4 (${exportState.percent}%)", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(exportState.stage, style = MaterialTheme.typography.bodyMedium, color = StudioColors.ElectricCyan)
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (exportState.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = onCancelExport, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Filled.Cancel, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancel Render")
                            }
                        }
                    }
                }
                is ExportProgressState.Completed -> {
                    item {
                        val sizeMb = exportState.fileSizeBytes / (1024.0 * 1024.0)
                        StudioPanelCard(containerColor = StudioColors.StudioSurfaceElevated) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", tint = StudioColors.EmeraldReady)
                                Text("MP4 Render Complete!", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Size: ${"%.2f".format(sizeMb)} MB • Duration: ${TimeFormatter.formatDurationReadable(exportState.durationMs * 1_000L)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioColors.TextSecondary
                            )
                            Text(
                                text = "Saved to Movies/AI Video Studio (${exportState.filePath.substringAfterLast('/')})",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioColors.ElectricCyan,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val uri = Uri.parse(exportState.contentUri)
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "video/mp4")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { context.startActivity(viewIntent) }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.PlayCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play MP4")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val uri = Uri.parse(exportState.contentUri)
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share MP4")) }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onResetExport, modifier = Modifier.fillMaxWidth()) {
                                Text("Export Another Preset")
                            }
                        }
                    }
                }
                is ExportProgressState.Failed -> {
                    item {
                        StudioPanelCard {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = "Error", tint = StudioColors.CrimsonPlayhead)
                                Text("Export Failed", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(exportState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = ::launchExport, modifier = Modifier.fillMaxWidth()) {
                                Text("Retry Render")
                            }
                        }
                    }
                }
            }
        }
    }
}
