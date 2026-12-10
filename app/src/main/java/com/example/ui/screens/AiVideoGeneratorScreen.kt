package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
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
import com.aistudio.aivideostudio.aiproviders.GeneratedVideoResult
import com.aistudio.aivideostudio.core.time.TimeFormatter
import com.aistudio.aivideostudio.designsystem.components.StudioBadge
import com.aistudio.aivideostudio.designsystem.components.StudioErrorBanner
import com.aistudio.aivideostudio.designsystem.components.StudioLoadingBanner
import com.aistudio.aivideostudio.designsystem.components.StudioPanelCard
import com.aistudio.aivideostudio.designsystem.components.StudioTopBar
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.AiProviderDescriptor
import com.aistudio.aivideostudio.domain.model.AiQualityPreset
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.example.viewmodel.ImageGenUiState
import com.example.viewmodel.VideoGenUiState
import java.io.File

@Composable
fun AiVideoGeneratorScreen(
    videoProviders: List<AiProviderDescriptor>,
    activeStyle: FilmStyleDefinition?,
    imageGenState: ImageGenUiState,
    videoGenState: VideoGenUiState,
    onGenerateKeyframe: (prompt: String, aspectRatio: AspectRatioPreset, quality: AiQualityPreset) -> Unit,
    onAddImageToTimeline: (result: GeneratedImageResult, label: String) -> Unit,
    onGenerateVideo: (
        providerId: String,
        prompt: String,
        aspectRatio: AspectRatioPreset,
        durationSec: Int,
        referenceImageFile: File?
    ) -> Unit,
    onCancelVideoGeneration: () -> Unit,
    onAddVideoToTimeline: (result: GeneratedVideoResult, label: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStyleName = activeStyle?.name ?: "Amber Anamorphic"
    var headline by remember { mutableStateOf("Kejayaan Maritim Majapahit") }
    var prompt by remember { mutableStateOf("Sweeping golden sunlight over ancient wooden ships sailing calm tropical waters, cinematic drone shot.") }
    var durationSec by remember { mutableFloatStateOf(5f) }
    var selectedAspect by remember { mutableStateOf(AspectRatioPreset.LANDSCAPE_16_9) }
    var selectedQuality by remember { mutableStateOf(AiQualityPreset.STANDARD) }
    var useImageToVideo by remember { mutableStateOf(false) }
    var selectedProviderId by remember {
        mutableStateOf(videoProviders.firstOrNull()?.id ?: "gemini_omni_video_proxy")
    }

    val generatedImageFile = (imageGenState as? ImageGenUiState.Success)?.result?.file

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioColors.ObsidianBg,
        topBar = {
            StudioTopBar(
                title = "AI Video & Image Studio",
                subtitle = "Online-Only • Gemini Nano Banana 2.1 • Veo / Runway / Kling",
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("ONLINE AI ENGINE", StudioColors.ElectricCyan)
                        StudioBadge(activeStyleName.uppercase(), StudioColors.CinemaAmber)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Prompt & Spesifikasi Adegan", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it },
                        label = { Text("Label Klip") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_headline_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Prompt Visual & Gerakan Kamera") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_prompt_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Rasio Aspek", style = MaterialTheme.typography.labelLarge)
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Kualitas Gambar AI", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiQualityPreset.entries.forEach { q ->
                            FilterChip(
                                selected = selectedQuality == q,
                                onClick = { selectedQuality = q },
                                label = { Text(q.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Durasi Video: ${durationSec.toInt()} detik", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = durationSec,
                        onValueChange = { durationSec = it },
                        valueRange = 3f..15f,
                        steps = 11
                    )
                }
            }

            // AI Image Generation Card
            item {
                StudioPanelCard(borderColor = StudioColors.CinemaAmber.copy(alpha = 0.45f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadge("GEMINI NANO BANANA 2.1", StudioColors.CinemaAmber)
                        StudioBadge("FIREBASE AI", StudioColors.ElectricCyan)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("AI Image Generator (Keyframe / Referensi)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onGenerateKeyframe(prompt, selectedAspect, selectedQuality) },
                        enabled = imageGenState !is ImageGenUiState.Loading && prompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_keyframe_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate AI Image (${selectedQuality.name})")
                    }

                    when (imageGenState) {
                        ImageGenUiState.Idle -> Unit
                        ImageGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioLoadingBanner("Membuat gambar AI via Gemini Nano Banana 2.1...")
                        }
                        is ImageGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(imageGenState.message)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onGenerateKeyframe(prompt, selectedAspect, selectedQuality) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                        is ImageGenUiState.Success -> {
                            val result = imageGenState.result
                            val bitmap = remember(result.file.absolutePath) {
                                decodeSampledPreviewBitmap(result.file.absolutePath, maxEdgePx = 960)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge("${result.width}x${result.height} PNG READY", StudioColors.EmeraldReady)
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
                                Text("Tambahkan Gambar ke Image Track")
                            }
                        }
                    }
                }
            }

            // AI Video Generation Card
            item {
                StudioPanelCard(borderColor = StudioColors.ElectricCyan.copy(alpha = 0.45f)) {
                    Text("AI Video Generator (Text-to-Video & Image-to-Video)", style = MaterialTheme.typography.titleMedium)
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
                            Text(
                                text = "${provider.costHint} — ${provider.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode Image-to-Video", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (generatedImageFile != null) {
                                    "Gunakan keyframe AI di atas sebagai frame awal"
                                } else {
                                    "Buat AI Image di atas terlebih dahulu untuk Image-to-Video"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = useImageToVideo && generatedImageFile != null,
                            onCheckedChange = { useImageToVideo = it },
                            enabled = generatedImageFile != null
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val refFile = if (useImageToVideo) generatedImageFile else null
                            onGenerateVideo(
                                selectedProviderId,
                                prompt,
                                selectedAspect,
                                durationSec.toInt(),
                                refFile
                            )
                        },
                        enabled = videoGenState !is VideoGenUiState.Loading && prompt.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_gen_add_timeline_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.ElectricCyan,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (useImageToVideo && generatedImageFile != null) "Generate Image-to-Video (Cloud)"
                            else "Generate Text-to-Video (Cloud)"
                        )
                    }

                    when (videoGenState) {
                        VideoGenUiState.Idle -> Unit
                        is VideoGenUiState.Loading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (videoGenState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = StudioColors.ElectricCyan
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StudioLoadingBanner("${videoGenState.progressPercent}% • ${videoGenState.stage}")
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = onCancelVideoGeneration,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Batalkan Generasi")
                            }
                        }
                        is VideoGenUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioErrorBanner(videoGenState.message)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    val refFile = if (useImageToVideo) generatedImageFile else null
                                    onGenerateVideo(selectedProviderId, prompt, selectedAspect, durationSec.toInt(), refFile)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                        is VideoGenUiState.Success -> {
                            val result = videoGenState.result
                            Spacer(modifier = Modifier.height(10.dp))
                            StudioBadge(
                                "MP4 SIAP • ${TimeFormatter.formatDurationReadable(result.durationUs)}",
                                StudioColors.EmeraldReady
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onAddVideoToTimeline(result, headline) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StudioColors.EmeraldReady,
                                    contentColor = Color.Black
                                )
                            ) {
                                Icon(Icons.Filled.AddToQueue, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tambahkan Video AI ke Timeline")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun decodeSampledPreviewBitmap(path: String, maxEdgePx: Int): androidx.compose.ui.graphics.ImageBitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxEdgePx || bounds.outHeight / sampleSize > maxEdgePx) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
    }.getOrNull()
}
