package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class GeneratedSpeechResult(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val waveformPeaks: List<Float>,
    val engineUsed: String
)

/**
 * Dual-mode AI Voice Generator:
 * 1) Cloud: Gemini 3.1 Flash TTS (gemini-3.1-flash-tts-preview) via Firebase AI Logic + App Check
 * 2) Offline: Native Android TextToSpeech.synthesizeToFile() producing real spoken WAV on-device
 */
class GeminiVoiceAndOfflineTtsService(
    private val context: Context
) {

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeGeminiTts(
        scriptText: String,
        languageCode: String,
        voiceGender: String,
        characterStyle: String,
        outputDir: File
    ): GeneratedSpeechResult {
        val voiceName = when {
            voiceGender.contains("Female", ignoreCase = true) -> "Kore"
            else -> "Charon"
        }
        val bcp47 = if (languageCode.contains("Indonesia", ignoreCase = true) || languageCode == "id") "id-ID" else "en-US"
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(Voice(voiceName), bcp47)
            }
        )

        val prompt = "Read this narration in $bcp47 with a $characterStyle delivery: $scriptText"
        val audioPart = withTimeout(35_000L) {
            val response = model.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()
                ?: error("Gemini TTS returned no audio data.")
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
                writeMonoPcmToWav(outFile, bytes, sampleRate)
            }

            val durationUs = estimateWavDurationUs(outFile)
            val peaks = extractWavPeaks(outFile)
            GeneratedSpeechResult(
                file = outFile,
                uriString = Uri.fromFile(outFile).toString(),
                durationUs = durationUs,
                waveformPeaks = peaks,
                engineUsed = "Gemini 3.1 Flash TTS ($voiceName)"
            )
        }
    }

    suspend fun synthesizeOfflineAndroidTts(
        scriptText: String,
        languageCode: String,
        speed: Float,
        pitch: Float,
        outputDir: File
    ): GeneratedSpeechResult {
        outputDir.mkdirs()
        val outFile = File(outputDir, "offline_vo_${UUID.randomUUID().toString().take(8)}.wav")
        val locale = if (languageCode.contains("Indonesia", ignoreCase = true) || languageCode == "id") {
            Locale("id", "ID")
        } else {
            Locale.US
        }

        val initDeferred = CompletableDeferred<Int>()
        var tts: TextToSpeech? = null
        return try {
            withContext(Dispatchers.Main) {
                tts = TextToSpeech(context) { status ->
                    initDeferred.complete(status)
                }
            }
            val status = withTimeout(10_000L) { initDeferred.await() }
            require(status == TextToSpeech.SUCCESS) { "Android offline TextToSpeech engine unavailable (code $status)." }

            val doneDeferred = CompletableDeferred<Result<Unit>>()
            val utteranceId = "utt_${UUID.randomUUID().toString().take(8)}"

            withContext(Dispatchers.Main) {
                val engine = tts!!
                val langRes = engine.setLanguage(locale)
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.US)
                }
                engine.setSpeechRate(speed.coerceIn(0.6f, 1.5f))
                engine.setPitch(pitch.coerceIn(0.6f, 1.4f))
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) doneDeferred.complete(Result.success(Unit))
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) doneDeferred.complete(Result.failure(IllegalStateException("Offline TTS synthesis error.")))
                    }
                })
                val res = engine.synthesizeToFile(scriptText, Bundle(), outFile, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    doneDeferred.complete(Result.failure(IllegalStateException("TextToSpeech.synthesizeToFile failed ($res).")))
                }
            }

            withTimeout(25_000L) { doneDeferred.await() }.getOrThrow()
            require(outFile.exists() && outFile.length() > 44L) { "Offline TTS produced empty audio file." }

            val durationUs = estimateWavDurationUs(outFile)
            val peaks = extractWavPeaks(outFile)
            GeneratedSpeechResult(
                file = outFile,
                uriString = Uri.fromFile(outFile).toString(),
                durationUs = durationUs,
                waveformPeaks = peaks,
                engineUsed = "Android System TTS (Offline)"
            )
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    tts?.stop()
                    tts?.shutdown()
                }
            }
        }
    }

    private fun writeMonoPcmToWav(outputFile: File, pcmBytes: ByteArray, sampleRateHz: Int) {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRateHz * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val dataSize = pcmBytes.size
        val riffSize = 36 + dataSize

        BufferedOutputStream(FileOutputStream(outputFile)).use { out ->
            fun writeIntLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
                out.write((v shr 16) and 0xFF)
                out.write((v shr 24) and 0xFF)
            }
            fun writeShortLE(v: Int) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            }
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLE(riffSize)
            out.write("WAVE".toByteArray(Charsets.US_ASCII))
            out.write("fmt ".toByteArray(Charsets.US_ASCII))
            writeIntLE(16)
            writeShortLE(1)
            writeShortLE(channels)
            writeIntLE(sampleRateHz)
            writeIntLE(byteRate)
            writeShortLE(blockAlign)
            writeShortLE(bitsPerSample)
            out.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLE(dataSize)
            out.write(pcmBytes)
        }
    }

    private fun estimateWavDurationUs(file: File): Long {
        if (!file.exists() || file.length() <= 44L) return 3_000_000L
        val bytes = file.readBytes()
        if (bytes.size < 44) return 3_000_000L
        val byteRate = ((bytes[28].toInt() and 0xFF) or
            ((bytes[29].toInt() and 0xFF) shl 8) or
            ((bytes[30].toInt() and 0xFF) shl 16) or
            ((bytes[31].toInt() and 0xFF) shl 24)).coerceAtLeast(16_000)
        val dataBytes = (file.length() - 44L).coerceAtLeast(1L)
        return ((dataBytes * 1_000_000L) / byteRate).coerceAtLeast(1_000_000L)
    }

    private fun extractWavPeaks(file: File, bins: Int = 32): List<Float> {
        if (!file.exists() || file.length() <= 44L) return List(bins) { 0.35f }
        val bytes = file.readBytes()
        val totalSamples = ((bytes.size - 44) / 2).coerceAtLeast(1)
        val perBin = max(1, totalSamples / bins)
        return List(bins) { b ->
            val start = b * perBin
            val end = min(totalSamples, start + perBin)
            var peak = 0
            val step = max(1, (end - start) / 24)
            var s = start
            while (s < end) {
                val idx = 44 + s * 2
                if (idx + 1 < bytes.size) {
                    val sample = abs(((bytes[idx + 1].toInt() shl 8) or (bytes[idx].toInt() and 0xFF)).toShort().toInt())
                    if (sample > peak) peak = sample
                }
                s += step
            }
            (peak / 32768f).coerceIn(0.08f, 1f)
        }
    }
}
