package com.aistudio.aivideostudio.audioengine

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Media3 AudioProcessor providing real-time PCM gain scaling, smooth fade-in / fade-out envelopes,
 * and automatic voice-over ducking across both CompositionPlayer preview and Transformer export.
 */
@OptIn(UnstableApi::class)
class GainFadeDuckingAudioProcessor(
    private val gain: Float = 1.0f,
    private val clipDurationUs: Long = 0L,
    private val clipTimelineStartUs: Long = 0L,
    private val fadeInUs: Long = 0L,
    private val fadeOutUs: Long = 0L,
    private val duckingWindowsUs: List<LongRange> = emptyList(),
    private val duckingGain: Float = 0.35f
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val bytesPerFrame = channels * 2
        val frameCount = remaining / bytesPerFrame

        for (frame in 0 until frameCount) {
            val localTimeUs = ((processedFrames + frame) * 1_000_000L) / sampleRate
            val timelineTimeUs = clipTimelineStartUs + localTimeUs
            val envelopeGain = computeGainAt(localTimeUs, timelineTimeUs)

            for (ch in 0 until channels) {
                val sample = inputBuffer.short.toFloat()
                val scaled = (sample * envelopeGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(scaled.toShort())
            }
        }
        processedFrames += frameCount
        outputBuffer.flip()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }

    private fun computeGainAt(localTimeUs: Long, timelineTimeUs: Long): Float {
        var factor = gain.coerceIn(0f, 2f)
        if (fadeInUs > 0L && localTimeUs < fadeInUs) {
            factor *= (localTimeUs.toFloat() / fadeInUs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutUs > 0L && clipDurationUs > 0L) {
            val remainingUs = (clipDurationUs - localTimeUs).coerceAtLeast(0L)
            if (remainingUs < fadeOutUs) {
                factor *= (remainingUs.toFloat() / fadeOutUs.toFloat()).coerceIn(0f, 1f)
            }
        }
        if (duckingWindowsUs.isNotEmpty()) {
            val isDucking = duckingWindowsUs.any { timelineTimeUs in it }
            if (isDucking) {
                factor *= duckingGain.coerceIn(0.1f, 1f)
            }
        }
        return factor
    }
}
