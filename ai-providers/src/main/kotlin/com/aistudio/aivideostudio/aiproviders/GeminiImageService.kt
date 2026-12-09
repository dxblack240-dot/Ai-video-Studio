package com.aistudio.aivideostudio.aiproviders

import android.graphics.Bitmap
import android.net.Uri
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.google.firebase.Firebase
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
 * Enforces realistic 60s timeout and strict mock ban (surfaces real exceptions on failure).
 */
class GeminiImageService {

    private fun createModel(aspectRatio: AspectRatioPreset): GenerativeModel {
        val targetAspect = when (aspectRatio) {
            AspectRatioPreset.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioPreset.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.Builder()
                    .setAspectRatio(targetAspect)
                    .setImageSize(ImageSize.SIZE_1K)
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
        outputDir: File
    ): GeneratedImageResult {
        val model = createModel(aspectRatio)
        val bitmap = withTimeout(60_000L) {
            val response = model.generateContent(prompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: error("No image was returned by Gemini Nano Banana 2.1.")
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
