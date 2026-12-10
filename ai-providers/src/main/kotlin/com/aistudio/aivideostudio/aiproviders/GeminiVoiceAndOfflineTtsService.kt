package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.UUID

data class GeneratedSpeechResult(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val waveformPeaks: List<Float>,
    val engineUsed: String
)

/**
 * Online-only AI Voice Generator:
 * 1) Cloud Direct: Gemini Flash TTS via Firebase AI Logic + App Check
 * 2) Cloud Proxy: ElevenLabs v4 via user-configured Backend Proxy
 * (All offline Android System TTS fallbacks removed in v2.1)
 */
class GeminiVoiceAndOfflineTtsService(
    private val context: Context,
    private val proxyClient: CloudAiProxyClient = CloudAiProxyClient(context)
) {

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeGeminiTts(
        scriptText: String,
        languageCode: String,
        voiceGender: String,
        characterStyle: String,
        outputDir: File,
        speed: Float = 1.0f
    ): GeneratedSpeechResult {
        OnlineAiUtils.requireOnline(context)
        check(FirebaseApp.getApps(context).isNotEmpty()) {
            "Firebase AI Logic belum terkonfigurasi (google-services.json belum dipasang)."
        }

        val voiceName = when {
            voiceGender.contains("Female", ignoreCase = true) -> "Kore"
            else -> "Charon"
        }
        val bcp47 = if (languageCode.contains("Indonesia", ignoreCase = true) || languageCode == "id") "id-ID" else "en-US"
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash-tts",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(Voice(voiceName), bcp47)
            }
        )

        val paceHint = when {
            speed < 0.88f -> "slow, deliberate pace"
            speed > 1.12f -> "brisk, energetic pace"
            else -> "natural pace"
        }
        val prompt = "Read this narration in $bcp47 at a $paceHint with a $characterStyle delivery: $scriptText"
        val audioPart = withTimeout(35_000L) {
            val response = model.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()
                ?: error("Gemini TTS tidak mengembalikan data audio.")
        }

        return withContext(Dispatchers.IO) {
            outputDir.mkdirs()
            val outFile = File(outputDir, "gemini_vo_${UUID.randomUUID().toString().take(8)}.wav")
            val mime = audioPart.mimeType.lowercase()
            val bytes = audioPart.inlineData

            if (mime.contains("wav")) {
                outFile.writeBytes(bytes)
            } else {
                val sampleRate = Regex("rate=(\\d+)").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000
                OnlineAiUtils.writeMonoPcmToWav(outFile, bytes, sampleRate)
            }

            val (durationUs, peaks) = OnlineAiUtils.extractAudioDurationAndPeaks(outFile, 4)

            GeneratedSpeechResult(
                file = outFile,
                uriString = Uri.fromFile(outFile).toString(),
                durationUs = durationUs,
                waveformPeaks = peaks,
                engineUsed = "Gemini 3.8 Flash TTS"
            )
        }
    }

    suspend fun synthesizeElevenLabsTts(
        proxyBaseUrl: String,
        scriptText: String,
        languageCode: String,
        voiceGender: String,
        characterStyle: String,
        speed: Float,
        outputDir: File
    ): GeneratedSpeechResult = proxyClient.generateElevenLabsTts(
        proxyBaseUrl = proxyBaseUrl,
        scriptText = scriptText,
        languageCode = languageCode,
        voiceGender = voiceGender,
        characterStyle = characterStyle,
        speed = speed,
        outputDir = outputDir
    )
}
