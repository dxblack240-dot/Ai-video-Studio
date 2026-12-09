package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioEmptyState
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.aistudio.aivideostudio.domain.model.VideoProjectSummary
import com.example.firebase.CloudVideoProject
import com.example.viewmodel.CloudUiState

@Composable
fun ProjectLibraryScreen(
    projects: List<VideoProjectSummary>,
    activeProjectId: String,
    cloudProjectsState: CloudUiState<List<CloudVideoProject>>,
    onCreateProject: (title: String, aspect: AspectRatioPreset) -> Unit,
    onOpenProject: (projectId: String) -> Unit,
    onRecoverAutosave: (projectId: String) -> Unit,
    onDeleteProject: (projectId: String) -> Unit,
    onSyncProjectToCloud: (projectId: String) -> Unit,
    onRestoreCloudProject: (CloudVideoProject) -> Unit,
    onDeleteCloudProject: (projectId: String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "Project Library",
                subtitle = "Room Offline Storage + Firestore Cloud Backup",
                onBack = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = StudioColors.CinemaAmber,
                contentColor = Color.Black,
                modifier = Modifier.testTag("projects_create_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New Project")
            }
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
                Text("Device Projects (Offline Room)", style = MaterialTheme.typography.titleMedium)
            }

            if (projects.isEmpty()) {
                item {
                    StudioEmptyState(
                        title = "No Local Projects",
                        description = "Create a new timeline project, generate from AI Director, or restore a cloud backup below.",
                        icon = Icons.Filled.FolderOpen,
                        actionLabel = "New Project",
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                items(projects, key = { it.id }) { item ->
                    val isCurrent = item.id == activeProjectId
                    StudioPanelCard(
                        borderColor = if (isCurrent) StudioColors.CinemaAmber else StudioColors.StudioBorder
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StudioBadge(item.aspectRatio.label, StudioColors.ElectricCyan)
                                    if (isCurrent) StudioBadge("OPEN", StudioColors.EmeraldReady)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${TimeFormatter.formatDurationReadable(item.durationUs)} • ${item.clipCount} clips • ${item.fps} fps",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteProject(item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete ${item.title}", tint = StudioColors.CrimsonPlayhead)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenProject(item.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open")
                            }
                            OutlinedButton(onClick = { onRecoverAutosave(item.id) }) {
                                Icon(Icons.Filled.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Recover")
                            }
                            OutlinedButton(
                                onClick = { onSyncProjectToCloud(item.id) },
                                modifier = Modifier.testTag("sync_cloud_${item.id}")
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sync")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cloud Backups (Firestore)", style = MaterialTheme.typography.titleMedium)
                    StudioBadge("USER ISOLATED", StudioColors.EmeraldReady)
                }
            }

            when (cloudProjectsState) {
                CloudUiState.Idle -> Unit
                CloudUiState.Loading -> {
                    item {
                        StudioLoadingBanner("Loading your synced Firestore projects...")
                    }
                }
                is CloudUiState.Error -> {
                    item {
                        StudioErrorBanner(cloudProjectsState.message)
                    }
                }
                is CloudUiState.Success -> {
                    if (cloudProjectsState.data.isEmpty()) {
                        item {
                            StudioPanelCard {
                                Text(
                                    text = "Tap Sync on any device project above to back up its timeline and storyboard to your Google account.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioColors.TextSecondary
                                )
                            }
                        }
                    } else {
                        items(cloudProjectsState.data, key = { "cloud_${it.id}" }) { cloud ->
                            StudioPanelCard(borderColor = StudioColors.ElectricCyan.copy(alpha = 0.4f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StudioBadge("CLOUD SYNCED", StudioColors.EmeraldReady)
                                            StudioBadge("${cloud.clipCount} clips", StudioColors.ElectricCyan)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(cloud.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Style: ${cloud.activeStyleId} • ${TimeFormatter.formatDurationReadable(cloud.durationMs * 1000L)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioColors.TextSecondary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCloudProject(cloud.projectId.ifBlank { cloud.id }) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete cloud backup ${cloud.title}", tint = StudioColors.CrimsonPlayhead)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onRestoreCloudProject(cloud) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Restore Cloud Snapshot to Editor")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var aspect by remember { mutableStateOf(AspectRatioPreset.LANDSCAPE_16_9) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Studio Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Project Title") }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AspectRatioPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = aspect == preset,
                                onClick = { aspect = preset },
                                label = { Text(preset.label.substringBefore(" ")) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateProject(title, aspect)
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
