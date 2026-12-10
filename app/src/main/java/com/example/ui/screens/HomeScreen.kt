package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.DeviceHardwareProfile
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.example.R
import com.example.navigation.StudioRoute

private data class StudioToolTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val route: StudioRoute,
    val testTag: String
)

@Composable
fun HomeScreen(
    activeProject: TimelineProject,
    hardwareProfile: DeviceHardwareProfile?,
    styleCount: Int,
    onNavigate: (StudioRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val studioTools = listOf(
        StudioToolTile("AI Director", "Naskah & Storyboard", Icons.Filled.AutoAwesome, StudioColors.CinemaAmber, StudioRoute.AiDirector, "tile_ai_director"),
        StudioToolTile("AI Video Gen", "Mode A & Cloud Video", Icons.Filled.SmartDisplay, StudioColors.ElectricCyan, StudioRoute.AiVideoGenerator, "tile_ai_video"),
        StudioToolTile("Video Editor", "Multi-Track Timeline", Icons.Filled.MovieCreation, StudioColors.CinemaAmber, StudioRoute.VideoEditor, "tile_video_editor"),
        StudioToolTile("Lemo Styles", "$styleCount Film Styles", Icons.Filled.Palette, StudioColors.VioletTrack, StudioRoute.FilmStyles, "tile_film_styles"),
        StudioToolTile("Voice Studio", "Gemini & ElevenLabs", Icons.Filled.RecordVoiceOver, StudioColors.EmeraldReady, StudioRoute.VoiceStudio, "tile_voice_studio"),
        StudioToolTile("Voicebox", "Voice Clone & 9 TTS", Icons.Filled.GraphicEq, StudioColors.ElectricCyan, StudioRoute.VoiceboxStudio, "tile_voicebox_studio"),
        StudioToolTile("Music Studio", "Score & Ducking", Icons.Filled.MusicNote, StudioColors.IndigoTrack, StudioRoute.MusicStudio, "tile_music_studio"),
        StudioToolTile("Sound Effects", "Foley & Synth SFX", Icons.Filled.GraphicEq, StudioColors.CrimsonPlayhead, StudioRoute.SoundEffects, "tile_sfx_studio"),
        StudioToolTile("Export MP4", "Media3 Hardware", Icons.Filled.Publish, StudioColors.ElectricCyan, StudioRoute.Export, "tile_export"),
        StudioToolTile("Projects", "Autosave & Recovery", Icons.Filled.FolderOpen, StudioColors.TextPrimary, StudioRoute.ProjectLibrary, "tile_projects"),
        StudioToolTile("Settings", "Providers & Hardware", Icons.Filled.VideoSettings, StudioColors.TextSecondary, StudioRoute.Settings, "tile_settings")
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.ObsidianBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AI VIDEO STUDIO • v2.1 ONLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.CinemaAmber
                    )
                    Text(
                        text = "Hybrid Film Workstation",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                IconButton(
                    onClick = { onNavigate(StudioRoute.Settings) },
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Open Settings",
                        tint = StudioColors.TextSecondary
                    )
                }
            }
        }

        // Hero Studio Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onNavigate(StudioRoute.AiDirector) }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_studio),
                    contentDescription = "AI Video Studio workspace banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    StudioColors.ObsidianBg.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("HYBRID CLOUD + NATIVE", StudioColors.CinemaAmber)
                        StudioBadge("OFFLINE EDITOR", StudioColors.ElectricCyan)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Direct with AI. Edit & Render Locally.",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onNavigate(StudioRoute.AiDirector) },
                            modifier = Modifier.testTag("hero_open_director_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioColors.CinemaAmber,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Director")
                        }
                        OutlinedButton(
                            onClick = { onNavigate(StudioRoute.VideoEditor) },
                            modifier = Modifier.testTag("hero_open_editor_button")
                        ) {
                            Text("Open Editor")
                        }
                    }
                }
            }
        }

        // Active Timeline Project Card
        item {
            StudioPanelCard(
                containerColor = StudioColors.StudioSurfaceElevated,
                borderColor = StudioColors.CinemaAmber.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTIVE TIMELINE PROJECT",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeProject.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${TimeFormatter.formatDurationReadable(activeProject.totalDurationUs)} • ${activeProject.config.width}x${activeProject.config.height} • ${activeProject.tracks.sumOf { it.clips.size }} clips",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioColors.TextSecondary
                        )
                    }
                    Button(
                        onClick = { onNavigate(StudioRoute.VideoEditor) },
                        modifier = Modifier.testTag("active_project_edit_button")
                    ) {
                        Text("Edit")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                if (hardwareProfile != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Device Hardware: Max ${hardwareProfile.maxSupportedWidth}x${hardwareProfile.maxSupportedHeight} @ ${hardwareProfile.maxSupportedFps}fps • Recommended ${hardwareProfile.recommendedResolution.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.ElectricCyan
                    )
                }
            }
        }

        // Studio Modules Grid
        item {
            Text(
                text = "Studio Modules",
                style = MaterialTheme.typography.titleLarge
            )
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 600.dp) 3 else 2
                val rows = studioTools.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowTools ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowTools.forEach { tool ->
                                StudioPanelCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tool.testTag)
                                        .clickable { onNavigate(tool.route) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(tool.accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = tool.title,
                                            tint = tool.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat(columns - rowTools.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
