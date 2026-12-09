package com.aistudio.aivideostudio.mediaimport

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts normalized waveform peak envelopes (0f..1f) from real audio/video files.
 * Fast-paths uncompressed 16-bit PCM WAV files directly and falls back to MediaExtractor + MediaCodec for compressed streams.
 */
object WaveformExtractor {

    suspend fun extractPeaks(file: File, targetBins: Int = 48): List<Float> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 44L) return@withContext defaultFlatPeaks(targetBins)

        if (file.extension.equals("wav", ignoreCase = true)) {
            extractFromWav(file, targetBins)?.let { return@withContext it }
        }

        extractViaMediaCodec(file, targetBins).ifEmpty { defaultFlatPeaks(targetBins) }
    }

    internal fun extractFromWav(file: File, targetBins: Int): List<Float>? {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(44)
                if (raf.read(header) < 44) return@use null
                if (String(header, 0, 4) != "RIFF" || String(header, 8, 4) != "WAVE") return@use null
                val dataBytes = (file.length() - 44L).coerceAtLeast(2L)
                val totalSamples = dataBytes / 2L
                val samplesPerBin = max(1L, totalSamples / targetBins)
                val stride = max(1L, samplesPerBin / 64L) // sample up to 64 points per bin for O(1) fast scan
                val peaks = FloatArray(targetBins)
                val buf = ByteArray(2)
                for (bin in 0 until targetBins) {
                    val binStartSample = bin * samplesPerBin
                    var maxAmp = 0
                    var s = 0L
                    while (s < samplesPerBin && (binStartSample + s) < totalSamples) {
                        val pos = 44L + (binStartSample + s) * 2L
                        if (pos + 2L <= file.length()) {
                            raf.seek(pos)
                            raf.readFully(buf)
                            val sample = ((buf[1].toInt() shl 8) or (buf[0].toInt() and 0xFF)).toShort().toInt()
                            val absVal = abs(sample)
                            if (absVal > maxAmp) maxAmp = absVal
                        }
                        s += stride
                    }
                    peaks[bin] = (maxAmp / 32768f).coerceIn(0.05f, 1f)
                }
                peaks.toList()
            }
        }.getOrNull()
    }

    private fun extractViaMediaCodec(file: File, targetBins: Int): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return runCatching {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return emptyList()

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val rawPeaks = mutableListOf<Float>()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedFrames = 0
            val maxSampleFramesToInspect = 1200

            while (!outputDone && decodedFrames < maxSampleFramesToInspect) {
                if (!inputDone) {
                    val inIdx = codec!!.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec!!.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                codec!!.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec!!.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec!!.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outIdx >= 0) {
                    val outBuf: ByteBuffer? = codec!!.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        var localMax = 0
                        val shorts = bufferInfo.size / 2
                        val step = max(1, shorts / 16)
                        var s = 0
                        while (s < shorts) {
                            val idx = bufferInfo.offset + s * 2
                            if (idx + 1 < outBuf.limit()) {
                                val sample = abs(outBuf.getShort(idx).toInt())
                                if (sample > localMax) localMax = sample
                            }
                            s += step
                        }
                        rawPeaks += (localMax / 32768f).coerceIn(0.05f, 1f)
                        decodedFrames++
                    }
                    codec!!.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            downsamplePeaks(rawPeaks, targetBins)
        }.getOrElse { emptyList() }.also {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun downsamplePeaks(source: List<Float>, bins: Int): List<Float> {
        if (source.isEmpty()) return emptyList()
        val result = MutableList(bins) { 0.1f }
        for (b in 0 until bins) {
            val start = (b * source.size) / bins
            val end = max(start + 1, min(source.size, ((b + 1) * source.size) / bins))
            var maxVal = 0.08f
            for (i in start until end) {
                if (source[i] > maxVal) maxVal = source[i]
            }
            result[b] = maxVal
        }
        return result
    }

    private fun defaultFlatPeaks(bins: Int): List<Float> =
        List(bins) { idx -> if (idx % 3 == 0) 0.35f else 0.18f }
}
