package com.aistudio.aivideostudio.renderingengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.TimelineClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed interface BakedProceduralResult {
    data class Mp4File(val file: File) : BakedProceduralResult
    data class StillPngFallback(val file: File) : BakedProceduralResult
}

/**
 * Bakes a Mode A ProceduralFilmClip into a real H.264 MP4 clip on disk using MediaCodec Surface + MediaMuxer
 * so that Media3 CompositionPlayer and Transformer treat it identically to hardware-decoded video clips.
 * Falls back cleanly to a rendered still PNG if the runtime environment lacks an AVC hardware/software Surface encoder (e.g. JVM Robolectric).
 */
class ProceduralClipMp4Encoder(
    private val renderer: ProceduralFrameCanvasRenderer = ProceduralFrameCanvasRenderer()
) {
    suspend fun bakeClip(
        clip: TimelineClip.ProceduralFilmClip,
        style: FilmStyleDefinition?,
        outputDir: File,
        width: Int = 960,
        height: Int = 540,
        fps: Int = 24
    ): BakedProceduralResult = withContext(Dispatchers.Default) {
        outputDir.mkdirs()
        val cacheKey = "${clip.id}_${clip.styleId}_${clip.sceneSpec.hashCode()}_${clip.durationUs}_${width}x${height}_${fps}"
        val mp4File = File(outputDir, "$cacheKey.mp4")
        if (mp4File.exists() && mp4File.length() > 1024L) {
            return@withContext BakedProceduralResult.Mp4File(mp4File)
        }

        val alignedW = (width and 1.inv()).coerceAtLeast(320)
        val alignedH = (height and 1.inv()).coerceAtLeast(240)
        val safeFps = fps.coerceIn(15, 30)

        val mp4Success = runCatching {
            encodeToMp4(mp4File, clip, style, alignedW, alignedH, safeFps)
        }.isSuccess && mp4File.exists() && mp4File.length() > 1024L

        if (mp4Success) {
            BakedProceduralResult.Mp4File(mp4File)
        } else {
            runCatching { mp4File.delete() }
            val pngFile = File(outputDir, "$cacheKey.png")
            if (!pngFile.exists() || pngFile.length() == 0L) {
                val bmp = Bitmap.createBitmap(alignedW, alignedH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                renderer.renderFrame(canvas, alignedW, alignedH, clip, style, clip.durationUs / 3L)
                FileOutputStream(pngFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
                }
                bmp.recycle()
            }
            BakedProceduralResult.StillPngFallback(pngFile)
        }
    }

    private fun encodeToMp4(
        outputFile: File,
        clip: TimelineClip.ProceduralFilmClip,
        style: FilmStyleDefinition?,
        width: Int,
        height: Int,
        fps: Int
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var surface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            val totalFrames = ((clip.durationUs * fps) / 1_000_000L).toInt().coerceAtLeast(fps)
            val frameStepUs = 1_000_000L / fps

            for (frameIdx in 0 until totalFrames) {
                val ptsUs = frameIdx * frameStepUs
                val canvas = surface.lockCanvas(null)
                try {
                    renderer.renderFrame(canvas, width, height, clip, style, ptsUs)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(codec, muxer, bufferInfo, endOfStream = false, trackIndexRef = { idx ->
                    if (idx >= 0) {
                        trackIndex = idx
                        muxerStarted = true
                    }
                }, isStarted = { muxerStarted }, currentTrack = { trackIndex })
            }

            codec.signalEndOfInputStream()
            drainEncoder(codec, muxer, bufferInfo, endOfStream = true, trackIndexRef = { idx ->
                if (idx >= 0) {
                    trackIndex = idx
                    muxerStarted = true
                }
            }, isStarted = { muxerStarted }, currentTrack = { trackIndex })
        } finally {
            runCatching { surface?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private inline fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexRef: (Int) -> Unit,
        isStarted: () -> Boolean,
        currentTrack: () -> Int
    ) {
        val timeoutUs = if (endOfStream) 10_000L else 1_000L
        while (true) {
            val status = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
            if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!isStarted()) {
                    val idx = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    trackIndexRef(idx)
                }
            } else if (status >= 0) {
                val encodedData = codec.getOutputBuffer(status)
                if (encodedData != null && bufferInfo.size > 0 && isStarted()) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(currentTrack(), encodedData, bufferInfo)
                    }
                }
                codec.releaseOutputBuffer(status, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break
                }
            }
        }
    }
}
