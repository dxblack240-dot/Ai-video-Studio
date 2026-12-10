package com.aistudio.aivideostudio.aiproviders

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Network connectivity validation & audio metadata/waveform helpers for online-only AI workflows.
 */
object OnlineAiUtils {

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun requireOnline(context: Context) {
        if (!isInternetAvailable(context)) {
            throw IllegalStateException("Tidak ada koneksi internet aktif. Fitur AI memerlukan koneksi online.")
        }
    }

    fun extractAudioDurationAndPeaks(file: File, fallbackDurationSec: Int = 5): Pair<Long, List<Float>> {
        val durationUs = probeDurationUs(file, fallbackDurationSec)
        val peaks = if (file.extension.equals("wav", ignoreCase = true)) {
            extractWavPeaks(file)
        } else {
            // For compressed formats (MP3/M4A/AAC), derive deterministic visual envelope from file energy
            extractCompressedFileEnvelope(file)
        }
        return durationUs to peaks
    }

    private fun probeDurationUs(file: File, fallbackDurationSec: Int): Long {
        if (file.extension.equals("wav", ignoreCase = true) && file.length() > 44L) {
            val wavUs = estimateWavDurationUs(file)
            if (wavUs > 0L) return wavUs
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (ms != null && ms > 0L) ms * 1_000L else fallbackDurationSec * 1_000_000L
        } catch (_: Exception) {
            fallbackDurationSec * 1_000_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun estimateWavDurationUs(wavFile: File): Long {
        if (!wavFile.exists() || wavFile.length() <= 44L) return 1_000_000L
        return try {
            RandomAccessFile(wavFile, "r").use { raf ->
                val header = ByteArray(44)
                raf.readFully(header)
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val byteRate = bb.getInt(28).coerceAtLeast(1)
                val dataBytes = (wavFile.length() - 44L).coerceAtLeast(1L)
                ((dataBytes * 1_000_000L) / byteRate).coerceAtLeast(500_000L)
            }
        } catch (_: Exception) {
            1_000_000L
        }
    }

    fun extractWavPeaks(wavFile: File, buckets: Int = 36): List<Float> {
        if (!wavFile.exists() || wavFile.length() <= 44L) return List(buckets) { 0.35f }
        return try {
            val bytes = wavFile.readBytes()
            val sampleCount = (bytes.size - 44) / 2
            if (sampleCount <= 0) return List(buckets) { 0.35f }
            val bb = ByteBuffer.wrap(bytes, 44, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            val step = max(1, sampleCount / buckets)
            val peaks = ArrayList<Float>(buckets)
            for (b in 0 until buckets) {
                var maxAmp = 0
                val startIdx = b * step
                val endIdx = min(sampleCount, startIdx + step)
                for (i in startIdx until endIdx) {
                    val sample = abs(bb.getShort(44 + i * 2).toInt())
                    if (sample > maxAmp) maxAmp = sample
                }
                peaks.add((maxAmp / 32767f).coerceIn(0.08f, 1.0f))
            }
            peaks
        } catch (_: Exception) {
            List(buckets) { 0.35f }
        }
    }

    private fun extractCompressedFileEnvelope(file: File, buckets: Int = 36): List<Float> {
        if (!file.exists() || file.length() <= 128L) return List(buckets) { 0.4f }
        return try {
            val bytes = file.readBytes()
            val step = max(1, bytes.size / buckets)
            (0 until buckets).map { b ->
                val start = b * step
                val end = min(bytes.size, start + step)
                var acc = 0L
                for (i in start until end) {
                    acc += abs(bytes[i].toInt())
                }
                val avg = acc.toFloat() / max(1, end - start) / 128f
                avg.coerceIn(0.15f, 0.95f)
            }
        } catch (_: Exception) {
            List(buckets) { 0.4f }
        }
    }

    fun writeMonoPcmToWav(outFile: File, pcmBytes: ByteArray, sampleRate: Int) {
        val byteRate = sampleRate * 2
        val totalAudioLen = pcmBytes.size
        val totalDataLen = totalAudioLen + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalDataLen)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(totalAudioLen)
        }.array()

        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
            bos.write(header)
            bos.write(pcmBytes)
        }
    }
}
