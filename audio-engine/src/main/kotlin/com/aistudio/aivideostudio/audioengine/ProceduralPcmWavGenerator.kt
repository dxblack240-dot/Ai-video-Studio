package com.aistudio.aivideostudio.audioengine

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class GeneratedAudioAsset(
    val file: File,
    val uriString: String,
    val durationUs: Long,
    val waveformPeaks: List<Float>
)

/**
 * Pure Kotlin 48kHz stereo 16-bit PCM RIFF/WAV synthesizer.
 * Ensures every Music, Voice-Over demo, Foley/SFX, and timeline gap spacer has a valid,
 * locally stored WAV audio stream ready for Media3 CompositionPlayer preview & Transformer export.
 */
object ProceduralPcmWavGenerator {
    const val DEFAULT_SAMPLE_RATE_HZ = 48_000
    const val CHANNELS = 2

    suspend fun generateSilenceWav(
        outputFile: File,
        durationUs: Long,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): GeneratedAudioAsset = withContext(Dispatchers.IO) {
        synthesizeToWav(outputFile, durationUs, sampleRateHz) { _, _, _ -> 0f }
    }

    suspend fun generateMusicScoreWav(
        outputFile: File,
        durationUs: Long,
        mood: String = "Dramatic",
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): GeneratedAudioAsset = withContext(Dispatchers.IO) {
        val baseFreq = when {
            mood.contains("Calm", ignoreCase = true) || mood.contains("Ambient", ignoreCase = true) -> 130.81f // C3
            mood.contains("Tense", ignoreCase = true) || mood.contains("Horror", ignoreCase = true) -> 110.0f // A2
            mood.contains("Sci-Fi", ignoreCase = true) -> 146.83f // D3
            else -> 123.47f // B2 cinematic dramatic root
        }
        synthesizeToWav(outputFile, durationUs, sampleRateHz) { tSec, totalSec, channel ->
            val fadeEnv = envelope(tSec, totalSec, 0.35f, 0.6f)
            val pulse = 0.72f + 0.28f * sin(2f * PI.toFloat() * 1.15f * tSec)
            val root = sin(2f * PI.toFloat() * baseFreq * tSec) * 0.32f
            val fifth = sin(2f * PI.toFloat() * (baseFreq * 1.498f) * tSec) * 0.22f
            val octave = sin(2f * PI.toFloat() * (baseFreq * 2.0f) * tSec + if (channel == 1) 0.35f else 0f) * 0.16f
            val shimmer = sin(2f * PI.toFloat() * (baseFreq * 3.0f) * tSec) * 0.08f
            (root + fifth + octave + shimmer) * pulse * fadeEnv * 0.55f
        }
    }

    suspend fun generateVoiceCadenceWav(
        outputFile: File,
        durationUs: Long,
        seed: Int = 7,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): GeneratedAudioAsset = withContext(Dispatchers.IO) {
        synthesizeToWav(outputFile, durationUs, sampleRateHz) { tSec, totalSec, _ ->
            val fadeEnv = envelope(tSec, totalSec, 0.12f, 0.22f)
            val phraseMod = ((sin(2f * PI.toFloat() * 2.4f * tSec + seed) + 1f) * 0.5f).coerceIn(0f, 1f)
            val syllableGate = if (phraseMod > 0.22f) phraseMod else 0.05f
            val f0 = 135f + 22f * sin(2f * PI.toFloat() * 0.7f * tSec)
            val formant1 = sin(2f * PI.toFloat() * f0 * tSec) * 0.35f
            val formant2 = sin(2f * PI.toFloat() * (f0 * 2.0f) * tSec) * 0.18f
            val formant3 = sin(2f * PI.toFloat() * (f0 * 3.0f) * tSec) * 0.08f
            (formant1 + formant2 + formant3) * syllableGate * fadeEnv * 0.55f
        }
    }

    suspend fun generateSfxWav(
        outputFile: File,
        durationUs: Long,
        sfxLabel: String,
        sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
    ): GeneratedAudioAsset = withContext(Dispatchers.IO) {
        val rng = Random(sfxLabel.hashCode())
        val lower = sfxLabel.lowercase()
        synthesizeToWav(outputFile, durationUs, sampleRateHz) { tSec, totalSec, channel ->
            val progress = (tSec / totalSec.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
            val noise = rng.nextFloat() * 2f - 1f
            when {
                "boom" in lower || "impact" in lower || "explosion" in lower -> {
                    val env = exp(-4.5f * tSec)
                    val freq = 95f * exp(-2.8f * tSec) + 34f
                    (sin(2f * PI.toFloat() * freq * tSec) * 0.78f + noise * 0.25f) * env
                }
                "whoosh" in lower || "transition" in lower -> {
                    val bell = sin(PI.toFloat() * progress)
                    val sweepFreq = 180f + 720f * bell
                    (noise * 0.45f + sin(2f * PI.toFloat() * sweepFreq * tSec) * 0.35f) * bell
                }
                "chirp" in lower || "sci-fi" in lower -> {
                    val env = envelope(tSec, totalSec, 0.02f, 0.15f)
                    val freq = 620f + 980f * progress
                    sin(2f * PI.toFloat() * freq * tSec + if (channel == 1) 0.25f else 0f) * 0.55f * env
                }
                "thunder" in lower -> {
                    val env = exp(-1.2f * tSec)
                    val sub = sin(2f * PI.toFloat() * 48f * tSec) * 0.5f
                    (sub + noise * 0.4f) * env
                }
                else -> {
                    // Ambient wind / general environmental texture
                    val env = envelope(tSec, totalSec, 0.2f, 0.3f)
                    val breeze = sin(2f * PI.toFloat() * 190f * tSec) * 0.15f
                    (noise * 0.22f + breeze) * env
                }
            }
        }
    }

    private inline fun synthesizeToWav(
        outputFile: File,
        durationUs: Long,
        sampleRateHz: Int,
        crossinline sampleFn: (tSec: Float, totalSec: Float, channel: Int) -> Float
    ): GeneratedAudioAsset {
        outputFile.parentFile?.mkdirs()
        val safeDurationUs = durationUs.coerceAtLeast(250_000L)
        val totalFrames = ((safeDurationUs * sampleRateHz) / 1_000_000L).toInt().coerceAtLeast(1)
        val totalSec = totalFrames.toFloat() / sampleRateHz.toFloat()
        val dataByteCount = totalFrames * CHANNELS * 2
        val peakBins = 36
        val framesPerBin = max(1, totalFrames / peakBins)
        val peaks = FloatArray(peakBins)

        BufferedOutputStream(FileOutputStream(outputFile), 16 * 1024).use { out ->
            writeWavHeader(out, sampleRateHz, CHANNELS, 16, dataByteCount)

            val chunkFrames = 2048
            val chunkBytes = ByteArray(chunkFrames * CHANNELS * 2)
            var frameIndex = 0

            while (frameIndex < totalFrames) {
                val count = min(chunkFrames, totalFrames - frameIndex)
                var byteOffset = 0
                for (i in 0 until count) {
                    val f = frameIndex + i
                    val tSec = f.toFloat() / sampleRateHz.toFloat()
                    val left = sampleFn(tSec, totalSec, 0).coerceIn(-1f, 1f)
                    val right = sampleFn(tSec, totalSec, 1).coerceIn(-1f, 1f)

                    val bin = min(peakBins - 1, f / framesPerBin)
                    val absPeak = max(abs(left), abs(right))
                    if (absPeak > peaks[bin]) peaks[bin] = absPeak

                    val sL = (left * 32767f).toInt().toShort()
                    val sR = (right * 32767f).toInt().toShort()

                    chunkBytes[byteOffset++] = (sL.toInt() and 0xFF).toByte()
                    chunkBytes[byteOffset++] = ((sL.toInt() shr 8) and 0xFF).toByte()
                    chunkBytes[byteOffset++] = (sR.toInt() and 0xFF).toByte()
                    chunkBytes[byteOffset++] = ((sR.toInt() shr 8) and 0xFF).toByte()
                }
                out.write(chunkBytes, 0, byteOffset)
                frameIndex += count
            }
        }

        val normalizedPeaks = peaks.map { it.coerceIn(0.06f, 1f) }
        return GeneratedAudioAsset(
            file = outputFile,
            uriString = Uri.fromFile(outputFile).toString(),
            durationUs = safeDurationUs,
            waveformPeaks = normalizedPeaks
        )
    }

    private fun envelope(tSec: Float, totalSec: Float, fadeInSec: Float, fadeOutSec: Float): Float {
        val inGain = if (fadeInSec > 0f) (tSec / fadeInSec).coerceIn(0f, 1f) else 1f
        val remaining = (totalSec - tSec).coerceAtLeast(0f)
        val outGain = if (fadeOutSec > 0f) (remaining / fadeOutSec).coerceIn(0f, 1f) else 1f
        return min(inGain, outGain)
    }

    private fun writeWavHeader(
        out: BufferedOutputStream,
        sampleRateHz: Int,
        channels: Int,
        bitsPerSample: Int,
        dataBytes: Int
    ) {
        val byteRate = sampleRateHz * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val riffChunkSize = 36 + dataBytes

        fun writeIntLE(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
            out.write((value shr 16) and 0xFF)
            out.write((value shr 24) and 0xFF)
        }

        fun writeShortLE(value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        }

        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(riffChunkSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(16) // PCM fmt chunk size
        writeShortLE(1) // PCM format = 1
        writeShortLE(channels)
        writeIntLE(sampleRateHz)
        writeIntLE(byteRate)
        writeShortLE(blockAlign)
        writeShortLE(bitsPerSample)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(dataBytes)
    }
}
