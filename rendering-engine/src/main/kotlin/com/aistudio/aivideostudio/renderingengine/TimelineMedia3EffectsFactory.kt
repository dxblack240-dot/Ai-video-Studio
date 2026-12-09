package com.aistudio.aivideostudio.renderingengine

import android.graphics.Color
import android.graphics.Matrix
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay
import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.ColorAdjustment
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.VideoTransform
import kotlin.math.abs

/**
 * Translates SSOT TimelineClip edits (scale/rotate/crop, color grading, Ken Burns motion, speed,
 * and active subtitle/text cues) into Media3 hardware OpenGL Effect pipelines shared by both
 * CompositionPlayer preview and Transformer MP4 export.
 */
@OptIn(UnstableApi::class)
object TimelineMedia3EffectsFactory {

    fun buildVisualEffectsForClip(
        clip: TimelineClip,
        overlappingTextClips: List<TimelineClip.TextOverlayClip>
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        when (clip) {
            is TimelineClip.VideoClip -> {
                appendTransformEffects(effects, clip.transform)
                appendColorEffects(effects, clip.colorAdjustment)
                if (abs(clip.speed - 1.0f) > 0.02f) {
                    effects += SpeedChangeEffect(clip.speed.coerceIn(0.25f, 3.0f))
                }
            }
            is TimelineClip.ImageClip -> {
                appendTransformEffects(effects, clip.transform)
                appendKenBurnsEffect(effects, clip.kenBurnsMotion, clip.durationUs)
                appendColorEffects(effects, clip.colorAdjustment)
            }
            is TimelineClip.ProceduralFilmClip -> Unit // Already baked by ProceduralFrameCanvasRenderer
            else -> Unit
        }

        if (overlappingTextClips.isNotEmpty()) {
            val combinedText = overlappingTextClips.joinToString("\n") { it.text }
            val style = overlappingTextClips.first().style
            val spannable = SpannableString(combinedText).apply {
                setSpan(
                    ForegroundColorSpan(style.colorHex.toInt()),
                    0,
                    length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                setSpan(
                    BackgroundColorSpan(Color.argb(170, 10, 11, 15)),
                    0,
                    length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                setSpan(
                    RelativeSizeSpan(1.05f),
                    0,
                    length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            val ndcY = (1f - style.positionYNormalized.coerceIn(0.15f, 0.90f) * 2f).coerceIn(-0.85f, 0.80f)
            val overlaySettings = StaticOverlaySettings.Builder()
                .setOverlayFrameAnchor(0f, ndcY)
                .setBackgroundFrameAnchor(0f, ndcY)
                .build()
            val textOverlay = TextOverlay.createStaticTextOverlay(spannable, overlaySettings)
            effects += OverlayEffect(listOf(textOverlay))
        }

        return effects
    }

    private fun appendTransformEffects(effects: MutableList<Effect>, transform: VideoTransform) {
        val hasCrop = transform.cropLeft > 0.01f || transform.cropTop > 0.01f ||
            transform.cropRight < 0.99f || transform.cropBottom < 0.99f
        if (hasCrop) {
            val leftNdc = (transform.cropLeft * 2f - 1f).coerceIn(-1f, 0.8f)
            val rightNdc = (transform.cropRight * 2f - 1f).coerceIn(leftNdc + 0.1f, 1f)
            val bottomNdc = (1f - transform.cropBottom * 2f).coerceIn(-1f, 0.8f)
            val topNdc = (1f - transform.cropTop * 2f).coerceIn(bottomNdc + 0.1f, 1f)
            effects += Crop(leftNdc, rightNdc, bottomNdc, topNdc)
        }

        if (abs(transform.scale - 1.0f) > 0.01f || abs(transform.rotationDegrees) > 0.5f) {
            effects += ScaleAndRotateTransformation.Builder()
                .setScale(transform.scale.coerceIn(0.25f, 3.0f), transform.scale.coerceIn(0.25f, 3.0f))
                .setRotationDegrees(transform.rotationDegrees)
                .build()
        }
    }

    private fun appendColorEffects(effects: MutableList<Effect>, color: ColorAdjustment) {
        if (abs(color.brightness) > 0.02f) {
            effects += Brightness(color.brightness.coerceIn(-0.8f, 0.8f))
        }
        if (abs(color.contrast - 1.0f) > 0.02f) {
            effects += Contrast((color.contrast - 1.0f).coerceIn(-0.8f, 0.8f))
        }
        if (abs(color.saturation - 1.0f) > 0.02f || abs(color.warmth) > 0.02f) {
            effects += HslAdjustment.Builder()
                .adjustSaturation(((color.saturation - 1.0f) * 100f).coerceIn(-100f, 100f))
                .adjustHue((color.warmth * 25f).coerceIn(-45f, 45f))
                .build()
        }
    }

    private fun appendKenBurnsEffect(effects: MutableList<Effect>, motion: CameraMotionSpec, durationUs: Long) {
        if (motion.type == CameraMotionType.STATIC) return
        val total = durationUs.coerceAtLeast(1_000_000L).toFloat()
        val strength = motion.intensity.coerceIn(0.05f, 1.0f)
        effects += MatrixTransformation { ptsUs ->
            val p = (ptsUs.toFloat() / total).coerceIn(0f, 1f)
            val matrix = Matrix()
            when (motion.type) {
                CameraMotionType.SLOW_PUSH_IN, CameraMotionType.ZOOM_IN -> {
                    val s = 1f + p * 0.18f * strength
                    matrix.postScale(s, s)
                }
                CameraMotionType.PULL_OUT -> {
                    val s = 1f + (1f - p) * 0.18f * strength
                    matrix.postScale(s, s)
                }
                CameraMotionType.PAN_LEFT -> {
                    matrix.postScale(1.1f, 1.1f)
                    matrix.postTranslate(-0.06f * p * strength, 0f)
                }
                CameraMotionType.PAN_RIGHT -> {
                    matrix.postScale(1.1f, 1.1f)
                    matrix.postTranslate(0.06f * p * strength, 0f)
                }
                else -> {
                    val s = 1f + p * 0.12f * strength
                    matrix.postScale(s, s)
                }
            }
            matrix
        }
    }
}
