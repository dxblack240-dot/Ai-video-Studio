package com.aistudio.aivideostudio.renderingengine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.aistudio.aivideostudio.domain.model.CameraMotionType
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.TimelineClip
import com.aistudio.aivideostudio.domain.model.TransitionType
import com.aistudio.aivideostudio.domain.model.VisualMotif
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic native Android Canvas renderer for Mode A (Code-Based Film Generator).
 * Adapts Lemo-Opuscar code-driven cinematography onto Android Canvas & MediaCodec Surfaces:
 * - 8 distinct procedural background generators (Orbs, Aurora, Cyber Grid, Starfield, Duotone Rays, Ink Wash, Swiss Geometric, Noir Spotlight)
 * - Style-driven typography presets & 6 kinetic text animation modes (Typewriter, Kinetic Pop, Word Reveal, Slide Wipe, Fade Up, Static)
 * - 5 cinematic framing motifs (2.39:1 Letterbox, HUD Reticle, Neon Frame, Editorial Rule, Clean)
 * - Volumetric anamorphic flare, particle physics, deterministic camera motion, film grain, vignette, and scene transitions.
 */
class ProceduralFrameCanvasRenderer {
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grainPaint = Paint()
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val motifPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        setShadowLayer(12f, 0f, 4f, Color.argb(190, 0, 0, 0))
    }
    private val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        setShadowLayer(8f, 0f, 2f, Color.argb(170, 0, 0, 0))
    }
    private val overlayTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        setShadowLayer(6f, 0f, 2f, Color.argb(160, 0, 0, 0))
    }

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        clip: TimelineClip.ProceduralFilmClip,
        style: FilmStyleDefinition?,
        localTimeUs: Long
    ) {
        val w = width.toFloat().coerceAtLeast(64f)
        val h = height.toFloat().coerceAtLeast(64f)
        val totalUs = clip.durationUs.coerceAtLeast(1_000_000L)
        val progress = (localTimeUs.toFloat() / totalUs.toFloat()).coerceIn(0f, 1f)
        val tSec = localTimeUs / 1_000_000f

        val resolvedStyle = style ?: BuiltInFilmStyleCatalog.allStyles.firstOrNull { it.id == clip.styleId }
        val palette = resolvedStyle?.paletteHexes?.takeIf { it.isNotEmpty() }
            ?: listOf(clip.sceneSpec.backgroundColorHex, clip.sceneSpec.primaryColorHex, clip.sceneSpec.secondaryColorHex)
        val bgInt = palette.getOrElse(0) { 0xFF0A0B0F }.toInt()
        val primaryInt = palette.getOrElse(1) { 0xFFF59E0B }.toInt()
        val secondaryInt = palette.getOrElse(2) { 0xFF22D3EE }.toInt()

        // 1. Base atmospheric linear gradient
        bgPaint.shader = LinearGradient(
            0f, 0f, w, h,
            bgInt, blendColors(bgInt, secondaryInt, 0.22f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        bgPaint.shader = null

        canvas.save()
        applyCameraMotion(canvas, w, h, clip.sceneSpec.cameraMotion.type, clip.sceneSpec.cameraMotion.intensity, progress, tSec)

        // 2. Mode-specific procedural background art
        val bgMode = ProceduralBackgroundMode.fromId(clip.sceneSpec.backgroundMode)
        renderProceduralBackground(
            canvas = canvas,
            w = w,
            h = h,
            mode = bgMode,
            bgInt = bgInt,
            primaryInt = primaryInt,
            secondaryInt = secondaryInt,
            progress = progress,
            tSec = tSec,
            seed = clip.sceneSpec.seed
        )

        // 3. Deterministic procedural particles
        renderParticles(canvas, w, h, clip.sceneSpec, bgMode, primaryInt, secondaryInt, tSec)

        // 4. Optional anamorphic lens flare
        if (clip.sceneSpec.anamorphicFlare) {
            renderAnamorphicFlare(canvas, w, h, primaryInt, secondaryInt, tSec)
        }

        // 5. Kinetic typography (headline & subtitle)
        renderKineticSceneTypography(
            canvas = canvas,
            w = w,
            h = h,
            spec = clip.sceneSpec,
            style = resolvedStyle,
            primaryInt = primaryInt,
            progress = progress,
            tSec = tSec
        )

        canvas.restore()

        // 6. Vignette & deterministic film grain
        val vignetteAlpha = (clip.sceneSpec.vignetteStrength.coerceIn(0f, 1f) * 210f).toInt()
        if (vignetteAlpha > 5) {
            vignettePaint.shader = RadialGradient(
                w * 0.5f, h * 0.5f, maxOf(w, h) * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.argb(vignetteAlpha, 0, 0, 0)),
                floatArrayOf(0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, vignettePaint)
            vignettePaint.shader = null
        }

        val grainCount = (clip.sceneSpec.grainStrength.coerceIn(0f, 1f) * 110f).toInt()
        if (grainCount > 0) {
            grainPaint.color = Color.argb(22, 255, 255, 255)
            val grainStep = (localTimeUs / 33_333L).toInt()
            val grainRng = Random(grainStep * 31L + clip.sceneSpec.seed)
            for (g in 0 until grainCount) {
                val gx = grainRng.nextFloat() * w
                val gy = grainRng.nextFloat() * h
                canvas.drawRect(gx, gy, gx + 2f, gy + 2f, grainPaint)
            }
        }

        // 7. Cinematic framing motif (2.39:1 letterbox bars, HUD reticle, Neon frame, Editorial rules)
        renderVisualMotif(
            canvas = canvas,
            w = w,
            h = h,
            motif = VisualMotif.fromId(clip.sceneSpec.visualMotif),
            primaryInt = primaryInt,
            secondaryInt = secondaryInt,
            tSec = tSec
        )

        // 8. Entrance / exit transition envelope
        applyTransitionOverlay(canvas, w, h, clip, localTimeUs, totalUs)
    }

    /**
     * Renders timed TextOverlayClip subtitles & titles with matching kinetic animation onto the Canvas.
     */
    fun renderTextOverlays(
        canvas: Canvas,
        width: Int,
        height: Int,
        activeTextClips: List<TimelineClip.TextOverlayClip>,
        playheadUs: Long
    ) {
        if (activeTextClips.isEmpty()) return
        val w = width.toFloat().coerceAtLeast(64f)
        val h = height.toFloat().coerceAtLeast(64f)

        activeTextClips.forEachIndexed { index, textClip ->
            val localUs = (playheadUs - textClip.startTimeUs).coerceAtLeast(0L)
            val durUs = textClip.durationUs.coerceAtLeast(500_000L)
            val progress = (localUs.toFloat() / durUs.toFloat()).coerceIn(0f, 1f)
            val visibleText = computeAnimatedString(textClip.text, textClip.animation, progress)
            if (visibleText.isBlank()) return@forEachIndexed

            val enterAlpha = if (textClip.animation == TextAnimationType.NONE) 1f else (progress / 0.14f).coerceIn(0f, 1f)
            val exitAlpha = if (textClip.animation == TextAnimationType.NONE) 1f else ((1f - progress) / 0.10f).coerceIn(0f, 1f)
            val alphaFloat = min(enterAlpha, exitAlpha).coerceIn(0f, 1f)
            val alphaInt = (alphaFloat * 255).toInt()

            val fontSize = (h * (if (textClip.isSubtitle) 0.042f else 0.056f)).coerceIn(14f, 44f)
            overlayTextPaint.textSize = fontSize
            overlayTextPaint.typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (textClip.style.bold) Typeface.BOLD else Typeface.NORMAL
            )
            overlayTextPaint.color = withAlpha(textClip.style.colorHex.toInt(), alphaInt)

            val maxBoxWidth = (w * 0.84f).toInt().coerceAtLeast(80)
            val layout = StaticLayout.Builder
                .obtain(visibleText, 0, visibleText.length, overlayTextPaint, maxBoxWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(3)
                .build()

            val padX = w * 0.025f
            val padY = h * 0.015f
            val lineMaxW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 80f
            val boxW = (lineMaxW + padX * 2f).coerceAtMost(w * 0.9f)
            val boxH = layout.height + padY * 2f

            val baseY = h * textClip.style.positionYNormalized.coerceIn(0.15f, 0.90f) - (index * (boxH + 8f))
            val animShiftX = if (textClip.animation == TextAnimationType.SLIDE_IN_LEFT) -(1f - easeOutCubic(enterAlpha)) * w * 0.08f else 0f
            val animShiftY = if (textClip.animation == TextAnimationType.FADE_UP) (1f - easeOutCubic(enterAlpha)) * h * 0.03f else 0f
            val popScale = if (textClip.animation == TextAnimationType.KINETIC_POP) computeSpringPop(progress) else 1f

            val cx = w * textClip.style.positionXNormalized.coerceIn(0.15f, 0.85f) + animShiftX
            val cy = baseY + animShiftY

            canvas.save()
            canvas.scale(popScale, popScale, cx, cy)
            val bgAlpha = ((Color.alpha(textClip.style.backgroundColorHex.toInt())) * alphaFloat).toInt()
            textBoxPaint.color = withAlpha(textClip.style.backgroundColorHex.toInt(), bgAlpha)
            val rect = RectF(cx - boxW * 0.5f, cy - boxH * 0.5f, cx + boxW * 0.5f, cy + boxH * 0.5f)
            val corner = (h * 0.014f).coerceIn(4f, 12f)
            canvas.drawRoundRect(rect, corner, corner, textBoxPaint)

            canvas.translate(cx, rect.top + padY)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    fun renderGapSlateFrame(canvas: Canvas, width: Int, height: Int, title: String) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.rgb(10, 11, 15))
        subtitlePaint.textSize = (h * 0.04f).coerceIn(16f, 36f)
        subtitlePaint.color = Color.argb(140, 200, 205, 215)
        canvas.drawText(title, w * 0.5f, h * 0.5f, subtitlePaint)
    }

    private fun renderProceduralBackground(
        canvas: Canvas,
        w: Float,
        h: Float,
        mode: ProceduralBackgroundMode,
        bgInt: Int,
        primaryInt: Int,
        secondaryInt: Int,
        progress: Float,
        tSec: Float,
        seed: Long
    ) {
        when (mode) {
            ProceduralBackgroundMode.GRADIENT_ORBS -> {
                val cx1 = w * (0.38f + 0.18f * cos(tSec * 0.55f))
                val cy1 = h * (0.42f + 0.14f * sin(tSec * 0.42f))
                val r1 = maxOf(w, h) * 0.65f
                shapePaint.shader = RadialGradient(
                    cx1, cy1, r1,
                    intArrayOf(withAlpha(primaryInt, 120), withAlpha(primaryInt, 28), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx1, cy1, r1, shapePaint)

                val cx2 = w * (0.68f - 0.15f * sin(tSec * 0.48f))
                val cy2 = h * (0.62f - 0.12f * cos(tSec * 0.61f))
                val r2 = maxOf(w, h) * 0.55f
                shapePaint.shader = RadialGradient(
                    cx2, cy2, r2,
                    intArrayOf(withAlpha(secondaryInt, 95), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx2, cy2, r2, shapePaint)
                shapePaint.shader = null
            }

            ProceduralBackgroundMode.AURORA_WAVES -> {
                for (ribbon in 0 until 4) {
                    val baseY = h * (0.28f + ribbon * 0.14f)
                    val amp = h * (0.07f + ribbon * 0.018f)
                    val ribbonColor = if (ribbon % 2 == 0) primaryInt else secondaryInt
                    path.reset()
                    path.moveTo(0f, h)
                    path.lineTo(0f, baseY)
                    val steps = 16
                    for (s in 0..steps) {
                        val x = w * (s.toFloat() / steps)
                        val wave = sin(x / w * 4.5f + tSec * (0.7f + ribbon * 0.18f) + ribbon) * amp +
                            cos(x / w * 2.2f - tSec * 0.45f) * amp * 0.45f
                        path.lineTo(x, baseY + wave)
                    }
                    path.lineTo(w, h)
                    path.close()
                    shapePaint.shader = LinearGradient(
                        0f, baseY - amp, 0f, h,
                        withAlpha(ribbonColor, 76 - ribbon * 12), Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(path, shapePaint)
                    shapePaint.shader = null

                    strokePaint.color = withAlpha(ribbonColor, 140)
                    strokePaint.strokeWidth = (h * 0.005f).coerceAtLeast(2f)
                    path.reset()
                    for (s in 0..steps) {
                        val x = w * (s.toFloat() / steps)
                        val wave = sin(x / w * 4.5f + tSec * (0.7f + ribbon * 0.18f) + ribbon) * amp +
                            cos(x / w * 2.2f - tSec * 0.45f) * amp * 0.45f
                        if (s == 0) path.moveTo(x, baseY + wave) else path.lineTo(x, baseY + wave)
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }

            ProceduralBackgroundMode.CYBER_GRID -> {
                val horizonY = h * 0.52f
                // Glowing synthwave sun/halo behind horizon
                val sunR = min(w, h) * 0.24f
                shapePaint.shader = RadialGradient(
                    w * 0.5f, horizonY - sunR * 0.2f, sunR * 1.4f,
                    intArrayOf(withAlpha(primaryInt, 165), withAlpha(secondaryInt, 55), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(w * 0.5f, horizonY - sunR * 0.2f, sunR * 1.4f, shapePaint)
                shapePaint.shader = null

                // Perspective receding grid floor
                strokePaint.strokeWidth = (h * 0.003f).coerceAtLeast(1.5f)
                strokePaint.color = withAlpha(secondaryInt, 130)
                canvas.drawLine(0f, horizonY, w, horizonY, strokePaint)

                val gridCols = 14
                for (i in -gridCols..gridCols) {
                    val topX = w * 0.5f + i * (w * 0.04f)
                    val bottomX = w * 0.5f + i * (w * 0.24f)
                    strokePaint.color = withAlpha(secondaryInt, 90)
                    canvas.drawLine(topX, horizonY, bottomX, h, strokePaint)
                }

                // Scrolling horizontal depth bars
                val rows = 9
                val scroll = (tSec * 0.9f) % 1f
                for (r in 0 until rows) {
                    val depth = ((r + scroll) / rows).coerceIn(0f, 1f)
                    val y = horizonY + depth * depth * (h - horizonY)
                    strokePaint.color = withAlpha(primaryInt, (depth * 170).toInt())
                    canvas.drawLine(0f, y, w, y, strokePaint)
                }
            }

            ProceduralBackgroundMode.STARFIELD_WARP -> {
                val cx = w * 0.5f
                val cy = h * 0.48f
                val starRng = Random(seed + 101L)
                val starCount = 72
                strokePaint.strokeCap = Paint.Cap.ROUND
                for (i in 0 until starCount) {
                    val angle = starRng.nextFloat() * 2f * PI.toFloat()
                    val baseOffset = starRng.nextFloat()
                    val depth = (baseOffset + tSec * 0.42f) % 1f
                    val maxDist = maxOf(w, h) * 0.72f
                    val distPrev = (depth * depth) * maxDist
                    val distNow = ((depth + 0.055f) * (depth + 0.055f)) * maxDist
                    val x1 = cx + cos(angle) * distPrev
                    val y1 = cy + sin(angle) * distPrev
                    val x2 = cx + cos(angle) * distNow
                    val y2 = cy + sin(angle) * distNow
                    val starColor = if (i % 3 == 0) primaryInt else secondaryInt
                    strokePaint.color = withAlpha(starColor, (depth * 225).toInt().coerceIn(20, 240))
                    strokePaint.strokeWidth = (1.5f + depth * 3.2f) * (w / 1280f).coerceAtLeast(0.5f)
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }

            ProceduralBackgroundMode.DUOTONE_RAYS -> {
                val sourceX = w * (0.22f + 0.08f * sin(tSec * 0.4f))
                val sourceY = -h * 0.1f
                for (ray in 0 until 7) {
                    val spread = 0.08f + ray * 0.12f + sin(tSec * 0.35f + ray) * 0.02f
                    val rayWidth = w * (0.09f + (ray % 3) * 0.04f)
                    val endX1 = w * spread - rayWidth
                    val endX2 = w * spread + rayWidth
                    path.reset()
                    path.moveTo(sourceX, sourceY)
                    path.lineTo(endX2, h)
                    path.lineTo(endX1, h)
                    path.close()
                    val rayCol = if (ray % 2 == 0) primaryInt else secondaryInt
                    shapePaint.shader = LinearGradient(
                        sourceX, 0f, (endX1 + endX2) * 0.5f, h,
                        withAlpha(rayCol, 72), Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawPath(path, shapePaint)
                    shapePaint.shader = null
                }
            }

            ProceduralBackgroundMode.INK_WASH_LAYERS -> {
                val layers = 3
                for (layer in 0 until layers) {
                    val horizon = h * (0.48f + layer * 0.13f)
                    val shift = tSec * (14f + layer * 18f)
                    val layerCol = when (layer) {
                        0 -> blendColors(bgInt, secondaryInt, 0.32f)
                        1 -> blendColors(bgInt, primaryInt, 0.28f)
                        else -> blendColors(bgInt, Color.BLACK, 0.45f)
                    }
                    path.reset()
                    path.moveTo(0f, h)
                    val pts = 20
                    for (p in 0..pts) {
                        val x = w * (p.toFloat() / pts)
                        val noise = sin((x + shift) / w * (4f + layer * 2f) + seed) * h * 0.055f +
                            cos((x - shift * 0.5f) / w * 7f) * h * 0.025f
                        path.lineTo(x, horizon + noise)
                    }
                    path.lineTo(w, h)
                    path.close()
                    shapePaint.color = withAlpha(layerCol, 200)
                    canvas.drawPath(path, shapePaint)
                }
            }

            ProceduralBackgroundMode.GEOMETRIC_KINETICS -> {
                // Swiss editorial grid + rotating orbital arcs + dynamic accent blocks
                strokePaint.color = withAlpha(secondaryInt, 45)
                strokePaint.strokeWidth = 1.5f
                val stepX = w / 6f
                val stepY = h / 4f
                for (x in 1..5) canvas.drawLine(x * stepX, 0f, x * stepX, h, strokePaint)
                for (y in 1..3) canvas.drawLine(0f, y * stepY, w, y * stepY, strokePaint)

                // Rotating concentric orbital rings
                val cx = w * 0.5f
                val cy = h * 0.5f
                val ringRadius = min(w, h) * 0.34f
                strokePaint.strokeWidth = (h * 0.008f).coerceAtLeast(3f)
                strokePaint.color = withAlpha(primaryInt, 140)
                val rect1 = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
                canvas.drawArc(rect1, progress * 360f, 125f, false, strokePaint)

                val innerR = ringRadius * 0.72f
                strokePaint.color = withAlpha(secondaryInt, 140)
                val rect2 = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
                canvas.drawArc(rect2, -progress * 270f + 45f, 145f, false, strokePaint)

                // Animated geometric bar blocks
                shapePaint.color = withAlpha(primaryInt, 70)
                val blockSlide = easeOutCubic((progress * 1.8f).coerceIn(0f, 1f))
                canvas.drawRect(0f, h * 0.18f, w * 0.14f * blockSlide, h * 0.21f, shapePaint)
                shapePaint.color = withAlpha(secondaryInt, 70)
                canvas.drawRect(w * (1f - 0.14f * blockSlide), h * 0.78f, w, h * 0.81f, shapePaint)
            }

            ProceduralBackgroundMode.NOIR_SPOTLIGHT -> {
                val beamCenterX = w * (0.5f + 0.24f * sin(tSec * 0.65f))
                val tipX = w * 0.5f
                val tipY = -h * 0.08f
                val halfSpread = w * 0.34f
                path.reset()
                path.moveTo(tipX, tipY)
                path.lineTo(beamCenterX + halfSpread, h * 1.05f)
                path.lineTo(beamCenterX - halfSpread, h * 1.05f)
                path.close()
                shapePaint.shader = LinearGradient(
                    tipX, 0f, beamCenterX, h,
                    withAlpha(primaryInt, 115), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(path, shapePaint)
                shapePaint.shader = null

                // Animated noir rain streaks
                strokePaint.color = withAlpha(secondaryInt, 55)
                strokePaint.strokeWidth = 1.5f
                val rainRng = Random(seed + 77L)
                for (r in 0 until 28) {
                    val rx = (rainRng.nextFloat() * w + tSec * 45f) % w
                    val ry = (rainRng.nextFloat() * h + tSec * 480f) % h
                    canvas.drawLine(rx, ry, rx - w * 0.012f, ry + h * 0.055f, strokePaint)
                }
            }
        }
    }

    private fun renderParticles(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: ProceduralSceneSpec,
        mode: ProceduralBackgroundMode,
        primaryInt: Int,
        secondaryInt: Int,
        tSec: Float
    ) {
        if (spec.particleDensity <= 0.02f || mode == ProceduralBackgroundMode.STARFIELD_WARP) return
        val particleCount = (10 + (spec.particleDensity * 38).toInt()).coerceIn(6, 48)
        val rng = Random(spec.seed)
        for (i in 0 until particleCount) {
            val baseX = rng.nextFloat() * w
            val baseY = rng.nextFloat() * h
            val speed = 16f + rng.nextFloat() * 34f
            val px = (baseX + cos(tSec * 0.7f + i) * speed + w) % w
            val py = (baseY - (tSec * speed * 0.6f) % h + h) % h
            val radius = (2.0f + (i % 4) * 1.6f) * (w / 1280f).coerceAtLeast(0.5f)
            particlePaint.color = withAlpha(if (i % 2 == 0) primaryInt else secondaryInt, 110 + (i % 5) * 22)
            canvas.drawCircle(px, py, radius, particlePaint)
        }
    }

    private fun renderAnamorphicFlare(
        canvas: Canvas,
        w: Float,
        h: Float,
        primaryInt: Int,
        secondaryInt: Int,
        tSec: Float
    ) {
        val flareX = w * (0.5f + 0.25f * sin(tSec * 0.5f))
        val flareY = h * 0.30f
        val flareW = w * 0.75f
        val flareH = (h * 0.014f).coerceAtLeast(4f)
        shapePaint.shader = LinearGradient(
            flareX - flareW * 0.5f, flareY, flareX + flareW * 0.5f, flareY,
            intArrayOf(Color.TRANSPARENT, withAlpha(secondaryInt, 120), withAlpha(primaryInt, 200), withAlpha(secondaryInt, 120), Color.TRANSPARENT),
            floatArrayOf(0f, 0.3f, 0.5f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(flareX - flareW * 0.5f, flareY - flareH * 0.5f, flareX + flareW * 0.5f, flareY + flareH * 0.5f, shapePaint)
        shapePaint.shader = null
    }

    private fun renderKineticSceneTypography(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: ProceduralSceneSpec,
        style: FilmStyleDefinition?,
        primaryInt: Int,
        progress: Float,
        tSec: Float
    ) {
        val anim = spec.textAnimation
        val enterProgress = if (anim == TextAnimationType.NONE) 1f else (progress / 0.18f).coerceIn(0f, 1f)
        val exitProgress = if (anim == TextAnimationType.NONE) 1f else ((1f - progress) / 0.12f).coerceIn(0f, 1f)
        val alphaFloat = min(enterProgress, exitProgress).coerceIn(0f, 1f)
        val textAlpha = (alphaFloat * 255).toInt()

        val preset = style?.typographyPreset?.lowercase().orEmpty()
        val fontFamily = when {
            preset.contains("mono") || preset.contains("typewriter") || preset.contains("pixel") || preset.contains("osd") -> Typeface.MONOSPACE
            preset.contains("serif") || preset.contains("didone") || preset.contains("editorial") || preset.contains("roman") -> Typeface.SERIF
            else -> Typeface.SANS_SERIF
        }
        headlinePaint.typeface = Typeface.create(fontFamily, Typeface.BOLD)
        subtitlePaint.typeface = Typeface.create(fontFamily, Typeface.NORMAL)

        val displayHeadline = computeAnimatedString(spec.headline, anim, progress, showCursor = (tSec * 3f).toInt() % 2 == 0)
        headlinePaint.textSize = (h * 0.070f).coerceIn(20f, 82f)
        headlinePaint.alpha = textAlpha

        subtitlePaint.textSize = (h * 0.034f).coerceIn(13f, 38f)
        subtitlePaint.color = withAlpha(primaryInt, textAlpha)

        val slideX = if (anim == TextAnimationType.SLIDE_IN_LEFT) -(1f - easeOutCubic(enterProgress)) * w * 0.12f else 0f
        val slideY = if (anim == TextAnimationType.FADE_UP) (1f - easeOutCubic(enterProgress)) * h * 0.055f else 0f
        val popScale = if (anim == TextAnimationType.KINETIC_POP) computeSpringPop(progress) else 1f

        val textWidth = (w * 0.80f).toInt().coerceAtLeast(90)
        val headlineText = displayHeadline.ifEmpty { " " }
        val headlineLayout = StaticLayout.Builder
            .obtain(headlineText, 0, headlineText.length, headlinePaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()

        val centerY = h * 0.43f
        canvas.save()
        canvas.scale(popScale, popScale, w * 0.5f, centerY)
        canvas.translate(w * 0.5f + slideX, centerY - headlineLayout.height * 0.5f + slideY)
        headlineLayout.draw(canvas)

        if (spec.subtitle.isNotBlank()) {
            val subText = if (anim == TextAnimationType.TYPEWRITER) {
                computeAnimatedString(spec.subtitle, TextAnimationType.TYPEWRITER, (progress - 0.15f).coerceIn(0f, 1f))
            } else {
                spec.subtitle
            }
            if (subText.isNotEmpty()) {
                canvas.translate(0f, headlineLayout.height + h * 0.028f)
                val subLayout = StaticLayout.Builder
                    .obtain(subText, 0, subText.length, subtitlePaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(2)
                    .build()
                subLayout.draw(canvas)
            }
        }
        canvas.restore()
    }

    private fun renderVisualMotif(
        canvas: Canvas,
        w: Float,
        h: Float,
        motif: VisualMotif,
        primaryInt: Int,
        secondaryInt: Int,
        tSec: Float
    ) {
        when (motif) {
            VisualMotif.NONE -> Unit
            VisualMotif.CINEMATIC_BARS -> {
                val barH = h * 0.105f
                motifPaint.color = Color.BLACK
                canvas.drawRect(0f, 0f, w, barH, motifPaint)
                canvas.drawRect(0f, h - barH, w, h, motifPaint)
            }
            VisualMotif.HUD_RETICLE -> {
                val pad = min(w, h) * 0.055f
                val arm = min(w, h) * 0.065f
                strokePaint.color = withAlpha(secondaryInt, 170)
                strokePaint.strokeWidth = (h * 0.004f).coerceAtLeast(2f)
                // Top-left, Top-right, Bottom-left, Bottom-right brackets
                canvas.drawLine(pad, pad, pad + arm, pad, strokePaint)
                canvas.drawLine(pad, pad, pad, pad + arm, strokePaint)
                canvas.drawLine(w - pad, pad, w - pad - arm, pad, strokePaint)
                canvas.drawLine(w - pad, pad, w - pad, pad + arm, strokePaint)
                canvas.drawLine(pad, h - pad, pad + arm, h - pad, strokePaint)
                canvas.drawLine(pad, h - pad, pad, h - pad - arm, strokePaint)
                canvas.drawLine(w - pad, h - pad, w - pad - arm, h - pad, strokePaint)
                canvas.drawLine(w - pad, h - pad, w - pad, h - pad - arm, strokePaint)

                // Blinking telemetry pip
                val pipAlpha = if ((tSec * 2f).toInt() % 2 == 0) 210 else 65
                motifPaint.color = withAlpha(primaryInt, pipAlpha)
                canvas.drawCircle(pad + arm * 0.35f, pad + arm * 0.35f, (h * 0.01f).coerceAtLeast(3f), motifPaint)
            }
            VisualMotif.GLOW_FRAME -> {
                val pad = min(w, h) * 0.04f
                val corner = (h * 0.03f).coerceAtLeast(8f)
                strokePaint.color = withAlpha(primaryInt, 150)
                strokePaint.strokeWidth = (h * 0.006f).coerceAtLeast(2.5f)
                canvas.drawRoundRect(RectF(pad, pad, w - pad, h - pad), corner, corner, strokePaint)
            }
            VisualMotif.MINIMAL_RULE -> {
                val margin = w * 0.08f
                strokePaint.color = withAlpha(primaryInt, 115)
                strokePaint.strokeWidth = (h * 0.003f).coerceAtLeast(1.5f)
                canvas.drawLine(margin, h * 0.12f, w - margin, h * 0.12f, strokePaint)
                canvas.drawLine(margin, h * 0.88f, w - margin, h * 0.88f, strokePaint)
            }
        }
    }

    private fun computeAnimatedString(
        fullText: String,
        anim: TextAnimationType,
        progress: Float,
        showCursor: Boolean = false
    ): String {
        if (fullText.isEmpty()) return ""
        return when (anim) {
            TextAnimationType.TYPEWRITER -> {
                val p = (progress / 0.55f).coerceIn(0f, 1f)
                val chars = (fullText.length * p).toInt().coerceIn(0, fullText.length)
                val slice = fullText.take(chars)
                if (chars < fullText.length && showCursor) "${slice}_" else slice
            }
            TextAnimationType.WORD_REVEAL -> {
                val words = fullText.trim().split(Regex("\\s+"))
                if (words.isEmpty()) "" else {
                    val p = (progress / 0.50f).coerceIn(0f, 1f)
                    val visibleCount = (words.size * p).toInt().coerceIn(1, words.size)
                    words.take(visibleCount).joinToString(" ")
                }
            }
            else -> fullText
        }
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun computeSpringPop(progress: Float): Float {
        val t = (progress / 0.22f).coerceIn(0f, 1f)
        return if (t >= 1f) 1f else 0.72f + 0.28f * (1f + sin(t * PI.toFloat() * 1.4f) * (1f - t) * 0.45f)
    }

    private fun applyCameraMotion(
        canvas: Canvas,
        w: Float,
        h: Float,
        motion: CameraMotionType,
        intensity: Float,
        progress: Float,
        tSec: Float
    ) {
        val strength = intensity.coerceIn(0f, 1f)
        when (motion) {
            CameraMotionType.STATIC -> Unit
            CameraMotionType.SLOW_PUSH_IN, CameraMotionType.ZOOM_IN -> {
                val scale = 1f + progress * 0.16f * strength
                canvas.scale(scale, scale, w * 0.5f, h * 0.5f)
            }
            CameraMotionType.PULL_OUT -> {
                val scale = 1f + (1f - progress) * 0.16f * strength
                canvas.scale(scale, scale, w * 0.5f, h * 0.5f)
            }
            CameraMotionType.PAN_LEFT -> {
                canvas.scale(1.08f, 1.08f, w * 0.5f, h * 0.5f)
                canvas.translate(-w * 0.04f * progress * strength, 0f)
            }
            CameraMotionType.PAN_RIGHT -> {
                canvas.scale(1.08f, 1.08f, w * 0.5f, h * 0.5f)
                canvas.translate(w * 0.04f * progress * strength, 0f)
            }
            CameraMotionType.HANDHELD_DRIFT -> {
                val dx = sin(tSec * 2.3f) * w * 0.012f * strength
                val dy = cos(tSec * 1.9f) * h * 0.012f * strength
                canvas.scale(1.05f, 1.05f, w * 0.5f, h * 0.5f)
                canvas.translate(dx, dy)
            }
            CameraMotionType.ORBIT_SWEEP -> {
                val angle = sin(progress * PI.toFloat()) * 2.5f * strength
                canvas.scale(1.08f, 1.08f, w * 0.5f, h * 0.5f)
                canvas.rotate(angle, w * 0.5f, h * 0.5f)
            }
        }
    }

    private fun applyTransitionOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        clip: TimelineClip.ProceduralFilmClip,
        localTimeUs: Long,
        totalUs: Long
    ) {
        clip.transitionIn?.let { tr ->
            val dur = tr.durationUs.coerceAtLeast(100_000L)
            if (localTimeUs < dur) {
                val p = (localTimeUs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                drawTransitionMask(canvas, w, h, tr.type, 1f - p)
            }
        }
        clip.transitionOut?.let { tr ->
            val dur = tr.durationUs.coerceAtLeast(100_000L)
            val remaining = (totalUs - localTimeUs).coerceAtLeast(0L)
            if (remaining < dur) {
                val p = 1f - (remaining.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                drawTransitionMask(canvas, w, h, tr.type, p)
            }
        }
    }

    private fun drawTransitionMask(canvas: Canvas, w: Float, h: Float, type: TransitionType, darkness: Float) {
        val alpha = (darkness.coerceIn(0f, 1f) * 255).toInt()
        when (type) {
            TransitionType.NONE -> Unit
            TransitionType.CROSSFADE, TransitionType.DIP_TO_BLACK, TransitionType.ZOOM_IN -> {
                overlayPaint.color = Color.argb(alpha, 5, 6, 10)
                canvas.drawRect(0f, 0f, w, h, overlayPaint)
            }
            TransitionType.SLIDE_LEFT -> {
                overlayPaint.color = Color.argb(235, 8, 9, 14)
                canvas.drawRect(RectF(0f, 0f, w * darkness.coerceIn(0f, 1f), h), overlayPaint)
            }
            TransitionType.GLITCH_FLASH -> {
                overlayPaint.color = Color.argb((alpha * 0.85f).toInt(), 34, 211, 238)
                canvas.drawRect(0f, h * 0.35f, w, h * 0.42f, overlayPaint)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
