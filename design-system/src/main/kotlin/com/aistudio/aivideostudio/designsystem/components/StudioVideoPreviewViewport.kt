package com.aistudio.aivideostudio.designsystem.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.designsystem.theme.StudioMonoTextStyle
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.renderingengine.ProceduralFrameCanvasRenderer
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time procedural & timeline preview viewport rendered natively on Compose Canvas.
 * Mode A clips and animated TextOverlayClip cues share the exact ProceduralFrameCanvasRenderer
 * used by ProceduralClipMp4Encoder + Media3 Transformer so scrub preview and exported MP4 match frame-for-frame.
 */
@Composable
fun StudioVideoPreviewViewport(
    project: TimelineProject,
    playheadUs: Long,
    activeStyle: FilmStyleDefinition?,
    timecodeText: String,
    modifier: Modifier = Modifier
) {
    val activeClips = project.tracks
        .filterNot { it.isMuted }
        .flatMap { it.clips }
        .filter { playheadUs in it.startTimeUs..(it.startTimeUs + it.durationUs) }

    val primaryVisual = activeClips.firstOrNull {
        it is TimelineClip.ImageClip || it is TimelineClip.ProceduralFilmClip || it is TimelineClip.VideoClip
    }
    val activeTexts = activeClips.filterIsInstance<TimelineClip.TextOverlayClip>()
    val renderer = remember { ProceduralFrameCanvasRenderer() }

    val ratio = (project.config.width.toFloat() / project.config.height.toFloat()).coerceIn(0.5f, 2.2f)
    val palette = activeStyle?.paletteHexes?.map { Color(it) }
        ?: listOf(StudioColors.ObsidianBg, StudioColors.CinemaAmber, StudioColors.ElectricCyan)
    val bgColor = palette.firstOrNull() ?: StudioColors.ObsidianBg
    val primaryAccent = palette.getOrElse(1) { StudioColors.CinemaAmber }
    val secondaryAccent = palette.getOrElse(2) { StudioColors.ElectricCyan }

    val imageClipBitmap: Bitmap? = remember((primaryVisual as? TimelineClip.ImageClip)?.localUri) {
        val img = primaryVisual as? TimelineClip.ImageClip ?: return@remember null
        decodeSafePreviewBitmap(img.localUri)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, StudioColors.StudioBorder, RoundedCornerShape(14.dp))
    ) {
        val tSec = playheadUs / 1_000_000f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val wPx = size.width.toInt().coerceAtLeast(64)
            val hPx = size.height.toInt().coerceAtLeast(64)

            when (primaryVisual) {
                is TimelineClip.ProceduralFilmClip -> {
                    val clipStyle = BuiltInFilmStyleCatalog.allStyles.firstOrNull { it.id == primaryVisual.styleId }
                        ?: activeStyle
                    val localUs = (playheadUs - primaryVisual.startTimeUs).coerceIn(0L, primaryVisual.durationUs)
                    drawIntoCanvas { canvas ->
                        renderer.renderFrame(
                            canvas = canvas.nativeCanvas,
                            width = wPx,
                            height = hPx,
                            clip = primaryVisual,
                            style = clipStyle,
                            localTimeUs = localUs
                        )
                        renderer.renderTextOverlays(
                            canvas = canvas.nativeCanvas,
                            width = wPx,
                            height = hPx,
                            activeTextClips = activeTexts,
                            playheadUs = playheadUs
                        )
                    }
                }
                is TimelineClip.ImageClip -> {
                    if (imageClipBitmap != null) {
                        val localProgress = ((playheadUs - primaryVisual.startTimeUs).toFloat() /
                            primaryVisual.durationUs.coerceAtLeast(500_000L).toFloat()).coerceIn(0f, 1f)
                        val kbScale = 1f + localProgress * 0.12f * primaryVisual.kenBurnsMotion.intensity
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            nc.save()
                            nc.scale(
                                kbScale * primaryVisual.transform.scale,
                                kbScale * primaryVisual.transform.scale,
                                size.width * 0.5f,
                                size.height * 0.5f
                            )
                            nc.rotate(primaryVisual.transform.rotationDegrees, size.width * 0.5f, size.height * 0.5f)
                            nc.drawBitmap(
                                imageClipBitmap,
                                Rect(0, 0, imageClipBitmap.width, imageClipBitmap.height),
                                RectF(0f, 0f, size.width, size.height),
                                null
                            )
                            nc.restore()
                            renderer.renderTextOverlays(nc, wPx, hPx, activeTexts, playheadUs)
                        }
                    } else {
                        drawAtmosphericFallback(primaryAccent, secondaryAccent, bgColor, tSec)
                        drawIntoCanvas { canvas ->
                            renderer.renderTextOverlays(canvas.nativeCanvas, wPx, hPx, activeTexts, playheadUs)
                        }
                    }
                }
                else -> {
                    val fallbackClip = TimelineClip.ProceduralFilmClip(
                        id = "viewport_slate",
                        label = project.title,
                        styleId = activeStyle?.id ?: "style_01_amber_anamorphic",
                        sceneSpec = ProceduralSceneSpec(
                            headline = (primaryVisual as? TimelineClip.VideoClip)?.label ?: project.title,
                            subtitle = if (primaryVisual is TimelineClip.VideoClip) "Hardware Video Track • Toggle HW Preview" else "Timeline Canvas",
                            backgroundMode = ProceduralBackgroundMode.GRADIENT_ORBS.id,
                            particleDensity = 0.25f
                        ),
                        startTimeUs = 0L,
                        durationUs = project.totalDurationUs.coerceAtLeast(6_000_000L)
                    )
                    drawIntoCanvas { canvas ->
                        renderer.renderFrame(
                            canvas = canvas.nativeCanvas,
                            width = wPx,
                            height = hPx,
                            clip = fallbackClip,
                            style = activeStyle,
                            localTimeUs = playheadUs
                        )
                        renderer.renderTextOverlays(canvas.nativeCanvas, wPx, hPx, activeTexts, playheadUs)
                    }
                }
            }
        }

        if (primaryVisual is TimelineClip.VideoClip || (primaryVisual is TimelineClip.ImageClip && imageClipBitmap == null)) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (primaryVisual) {
                    is TimelineClip.VideoClip ->
                        StudioBadge(text = "VIDEO CLIP: ${primaryVisual.label}", color = primaryAccent)
                    is TimelineClip.ImageClip ->
                        StudioBadge(text = "IMAGE: ${primaryVisual.label}", color = secondaryAccent)
                    else -> Unit
                }
            }
        }

        // Top HUD: Resolution + Mode A badge + Timecode
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${project.config.width}x${project.config.height} • ${project.config.fps}fps",
                    style = StudioMonoTextStyle,
                    color = StudioColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (primaryVisual is TimelineClip.ProceduralFilmClip) {
                val bgLabel = ProceduralBackgroundMode.fromId(primaryVisual.sceneSpec.backgroundMode).label
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$bgLabel • ${primaryVisual.sceneSpec.textAnimation.label}",
                        style = StudioMonoTextStyle,
                        color = StudioColors.ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Text(
                text = timecodeText,
                style = StudioMonoTextStyle,
                color = StudioColors.CinemaAmber,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAtmosphericFallback(
    primaryAccent: Color,
    secondaryAccent: Color,
    bgColor: Color,
    tSec: Float
) {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(primaryAccent.copy(alpha = 0.28f), secondaryAccent.copy(alpha = 0.14f), bgColor),
            center = Offset(
                x = size.width * (0.5f + 0.18f * cos(tSec * 0.7f)),
                y = size.height * (0.45f + 0.15f * sin(tSec * 0.5f))
            ),
            radius = size.maxDimension * 0.85f
        )
    )
}

private fun decodeSafePreviewBitmap(uriString: String): Bitmap? {
    val path = when {
        uriString.startsWith("file://") -> Uri.parse(uriString).path
        uriString.startsWith("/") -> uriString
        else -> null
    } ?: return null
    val file = File(path)
    if (!file.exists() || file.length() == 0L) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 960 || bounds.outHeight / sample > 960) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
}
