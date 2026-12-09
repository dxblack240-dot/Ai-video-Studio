package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.FilmStyleCategory
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.filmstyles.FilmStyleJsonCodec

@Composable
fun FilmStylesScreen(
    styles: List<FilmStyleDefinition>,
    activeStyleId: String,
    onApplyStyle: (FilmStyleDefinition) -> Unit,
    onCreateCustomStyle: (name: String, category: FilmStyleCategory, description: String, audio: String) -> Unit,
    onImportStyleJson: (String) -> Unit,
    onShowNotice: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<FilmStyleCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val filteredStyles = remember(styles, selectedCategory, searchQuery) {
        styles.filter { style ->
            val matchesCat = selectedCategory == null || style.category == selectedCategory
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                style.name.contains(q, ignoreCase = true) ||
                style.description.contains(q, ignoreCase = true) ||
                style.category.displayName.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "Lemo Film Styles (${styles.size})",
                subtitle = "15 Categories • Custom, Import & Export JSON",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.testTag("styles_import_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Import Style JSON")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = StudioColors.CinemaAmber,
                contentColor = Color.Black,
                modifier = Modifier.testTag("styles_create_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create Custom Film Style")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search ${styles.size} film styles...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("styles_search_input")
            )

            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (${styles.size})") }
                )
                FilmStyleCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category.displayName) }
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredStyles, key = { it.id }) { style ->
                    val isSelected = style.id == activeStyleId
                    val colors = style.paletteHexes.map { Color(it) }
                    StudioPanelCard(
                        borderColor = if (isSelected) StudioColors.CinemaAmber else StudioColors.StudioBorder
                    ) {
                        // Visual Preview Header Bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(
                                    Brush.horizontalGradient(
                                        if (colors.size >= 2) colors else listOf(StudioColors.ObsidianBg, StudioColors.CinemaAmber)
                                    )
                                )
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioBadge(style.category.displayName, Color.White)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    colors.forEach { c ->
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(style.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = style.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Camera: ${style.cameraMovement.name} • Transition: ${style.transitionType.name} • Grading: ${style.colorGradingNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.ElectricCyan
                        )
                        Text(
                            text = "Audio: ${style.audioDirection}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApplyStyle(style) },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Active Style")
                                } else {
                                    Text("Use Style")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val json = FilmStyleJsonCodec.encode(style)
                                    clipboard.setText(AnnotatedString(json))
                                    onShowNotice("Exported \"${style.name}\" JSON to clipboard.")
                                }
                            ) {
                                Text("Export JSON")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var audio by remember { mutableStateOf("Warm orchestral underscore") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Custom Film Style") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Style Name") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Visual & Grading Description") })
                    OutlinedTextField(value = audio, onValueChange = { audio = it }, label = { Text("Audio Direction") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateCustomStyle(name, FilmStyleCategory.CINEMATIC, desc, audio)
                    showCreateDialog = false
                }) { Text("Save Style") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        var rawJson by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Film Style JSON") },
            text = {
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    label = { Text("Paste exported FilmStyleDefinition JSON") },
                    minLines = 4
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportStyleJson(rawJson)
                    showImportDialog = false
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
