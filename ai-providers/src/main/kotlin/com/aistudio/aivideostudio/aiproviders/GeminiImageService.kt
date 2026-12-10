package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.aistudio.aivideostudio.domain.model.AiQualityPreset
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class GeneratedImageResult(
    val file: File,
    val uriString: String,
    val width: Int,
    val height: Int
)

/**
 * Runtime AI keyframe / image generator using Gemini Nano Banana 2.1 via Firebase AI Logic.
 * Online-only: validates network and Firebase initialization before making requests.
 */
class GeminiImageService(private val context: Context? = null) {

    private fun createModel(
        aspectRatio: AspectRatioPreset,
        quality: AiQualityPreset = AiQualityPreset.STANDARD
    ): GenerativeModel {
        val targetAspect = when (aspectRatio) {
            AspectRatioPreset.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioPreset.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        }
        val targetSize = when (quality) {
            AiQualityPreset.STANDARD -> ImageSize.SIZE_1K
            AiQualityPreset.HIGH -> ImageSize.SIZE_2K
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.Builder()
                    .setAspectRatio(targetAspect)
                    .setImageSize(targetSize)
                    .build()
                thinkingConfig = thinkingConfig {
                    // Nano Banana 2.1 rejects LOW; MINIMAL prioritizes fast runtime asset synthesis
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun generateKeyframeImage(
        prompt: String,
        aspectRatio: AspectRatioPreset,
        outputDir: File,
        quality: AiQualityPreset = AiQualityPreset.STANDARD
    ): GeneratedImageResult {
        context?.let { ctx ->
            OnlineAiUtils.requireOnline(ctx)
            check(FirebaseApp.getApps(ctx).isNotEmpty()) {
                "Firebase AI Logic belum terkonfigurasi (google-services.json belum dipasang)."
            }
        }

        val model = createModel(aspectRatio, quality)
        val bitmap = withTimeout(60_000L) {
            val response = model.generateContent(prompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: error("Gemini Nano Banana 2.1 tidak mengembalikan gambar.")
        }

        return withContext(Dispatchers.IO) {
            outputDir.mkdirs()
            val outFile = File(outputDir, "nano_${UUID.randomUUID().toString().take(8)}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            GeneratedImageResult(
                file = outFile,
                uriString = Uri.fromFile(outFile).toString(),
                width = bitmap.width,
                height = bitmap.height
            )
        }
    }
}
