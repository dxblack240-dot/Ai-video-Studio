package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.aiproviders.GeneratedImageResult
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.AiProviderDescriptor
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProductionMode
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.VisualMotif
import com.aistudio.aivideostudio.filmstyles.FilmStylePresetMapper
import com.example.viewmodel.ImageGenUiState

@Composable
fun AiVideoGeneratorScreen(
    videoProviders: List<AiProviderDescriptor>,
    activeStyle: FilmStyleDefinition?,
    imageGenState: ImageGenUiState,
    onGenerateKeyframe: (prompt: String, aspectRatio: AspectRatioPreset) -> Unit,
    onAddImageToTimeline: (result: GeneratedImageResult, label: String) -> Unit,
    onAddSceneToTimeline: (
        headline: String,
        subtitle: String,
        durationSec: Int,
        mode: ProductionMode,
        backgroundMode: ProceduralBackgroundMode,
        textAnimation: TextAnimationType,
        visualMotif: VisualMotif,
        particleDensity: Float,
        anamorphicFlare: Boolean
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStyleName = activeStyle?.name ?: "Amber Anamorphic"
    var mode by remember { mutableStateOf(ProductionMode.CODE_BASED_FILM) }
    var headline by remember { mutableStateOf("Kejayaan Maritim Majapahit") }
    var prompt by remember { mutableStateOf("Sweeping golden sunlight over ancient wooden ships sailing calm tropical waters, animated motion typography.") }
    var durationSec by remember { mutableFloatStateOf(6f) }
    var selectedAspect by remember { mutableStateOf(AspectRatioPreset.LANDSCAPE_16_9) }
    var selectedProviderId by remember {
        mutableStateOf(videoProviders.firstOrNull { !it.requiresNetwork }?.id ?: videoProviders.firstOrNull()?.id.orEmpty())
    }

    var selectedBackground by remember(activeStyle?.id) {
        mutableStateOf(FilmStylePresetMapper.resolveBackgroundMode(activeStyle))
    }
    var selectedTextAnim by remember(activeStyle?.id) {
        mutableStateOf(FilmStylePresetMapper.resolveTextAnimation(activeStyle))
    }
    var selectedMotif by remember(activeStyle?.id) {
        mutableStateOf(FilmStylePresetMapper.resolveVisualMotif(activeStyle))
    }
    var particleDensity by remember { mutableFloatStateOf(0.55f) }
    var anamorphicFlare by remember(activeStyle?.id) {
        mutableStateOf(FilmStylePresetMapper.buildSceneSpecForStyle(activeStyle, "").anamorphicFlare)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Video & Keyframe Studio",
                subtitle = "Mode A (Lemo Code Film) • Gemini Nano Banana 2.1 • Mode B",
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
                    Text("Production Mode", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == ProductionMode.CODE_BASED_FILM,
                            onClick = { mode = ProductionMode.CODE_BASED_FILM },
                            label = { Text("Mode A: Code Film") }
                        )
                        FilterChip(
                            selected = mode == ProductionMode.GENERATIVE_AI_VIDEO,
                            onClick = { mode = ProductionMode.GENERATIVE_AI_VIDEO },
                            label = { Text("Mode B: Cloud Proxy") }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (mode == ProductionMode.CODE_BASED_FILM)
                            "Mode A renders frames deterministically on Android (Canvas/Media3) — 100% offline & zero API cost. Active style: $activeStyleName."
                        else
                            "Mode B external video APIs (Veo/Runway/Kling) require a user backend proxy URL. You can still synthesize real 1K keyframes below with Gemini Nano Banana 2.1.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioColors.TextSecondary
                    )
                }
            }

            item {
                StudioPanelCard {
                    Text("Scene Specification", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it },
                        label = { Text("Scene Title / Kinetic Headline") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_headline_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Visual & Motion Description") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Clip Duration: ${durationSec.toInt()}s", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = durationSec,
                        onValueChange = { durationSec = it },
                        valueRange = 3f..15f,
                        steps = 11
                    )
                }
            }

            item {
                StudioPanelCard(borderColor = StudioColors.ElectricCyan.copy(alpha = 0.4f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("LEMO-OPUSCAR ENGINE", StudioColors.ElectricCyan)
                        StudioBadge(activeStyleName.uppercase(), StudioColors.CinemaAmber)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Code-Based Visual Choreography", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))

                    Text("Background Generator", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProceduralBackgroundMode.entries.forEach { bg ->
                            FilterChip(
                                selected = selectedBackground == bg,
                                onClick = { selectedBackground = bg },
                                label = { Text(bg.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Kinetic Typography", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextAnimationType.entries.forEach { anim ->
                            FilterChip(
                                selected = selectedTextAnim == anim,
                                onClick = { selectedTextAnim = anim },
                                label = { Text(anim.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Framing Motif", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VisualMotif.entries.forEach { motif ->
                            FilterChip(
                                selected = selectedMotif == motif,
                                onClick = { selectedMotif = motif },
                                label = { Text(motif.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Particle Density: ${(particleDensity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = particleDensity,
                        onValueChange = { particleDensity = it },
                        valueRange = 0f..1f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Anamorphic Lens Flare", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = anamorphicFlare,
                            onCheckedChange = { anamorphicFlare = it }
                        )
                    }
                }
            }

            item {
                StudioPanelCard(borderColor = StudioColors.CinemaAmber.copy(alpha = 0.45f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("GEMINI NANO BANANA 2.1", StudioColors.CinemaAmber)
                        StudioBadge("FIREBASE BLAZE", StudioColors.ElectricCyan)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("AI Keyframe / Concept Art Synthesis", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AspectRatioPreset.entries.forEach { aspect ->
                            FilterChip(
                                selected = selectedAspect == aspect,
                                onClick = { selectedAspect = aspect },
                                label = { Text(aspect.label.substringBefore(' ')) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onGenerateKeyframe(prompt, selectedAspect) },
                        enabled = imageGenState !is ImageGenUiState.Loading && prompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_keyframe_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate 1K AI Keyframe")
                    }

                    when (imageGenState) {
                        ImageGenUiState.Idle -> Unit
                        ImageGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioLoadingBanner("Generating 1K keyframe with Gemini Nano Banana 2.1 (30–60s)...")
                        }
                        is ImageGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(imageGenState.message)
                        }
                        is ImageGenUiState.Success -> {
                            val result = imageGenState.result
                            val bitmap = remember(result.file.absolutePath) {
                                BitmapFactory.decodeFile(result.file.absolutePath)?.asImageBitmap()
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge("${result.width}x${result.height} PNG SAVED", StudioColors.EmeraldReady)
                            if (bitmap != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = "Generated AI Keyframe Preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(MaterialTheme.shapes.medium)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onAddImageToTimeline(result, headline) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("video_gen_add_image_clip_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StudioColors.EmeraldReady,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add AI Keyframe to Image Track")
                            }
                        }
                    }
                }
            }

            item {
                StudioPanelCard {
                    Text("Modular Video Engine Selection", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    videoProviders.forEach { provider ->
                        val selected = provider.id == selectedProviderId
                        FilterChip(
                            selected = selected,
                            onClick = { selectedProviderId = provider.id },
                            label = { Text("${provider.displayName} • ${provider.billingTier.label}") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selected) {
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudioBadge(
                                    text = provider.costHint,
                                    color = if (provider.requiresNetwork) StudioColors.CinemaAmber else StudioColors.EmeraldReady
                                )
                            }
                            Text(
                                text = provider.notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onAddSceneToTimeline(
                                headline,
                                prompt,
                                durationSec.toInt(),
                                mode,
                                selectedBackground,
                                selectedTextAnim,
                                selectedMotif,
                                particleDensity,
                                anamorphicFlare
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_add_timeline_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.ElectricCyan,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Filled.AddToQueue, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Procedural Scene to Native Timeline")
                    }
                }
            }
        }
    }
}
