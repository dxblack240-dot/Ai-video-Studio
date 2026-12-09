package com.aistudio.aivideostudio.filmstyles

import com.aistudio.aivideostudio.domain.model.CameraMotionSpec
import com.aistudio.aivideostudio.domain.model.FilmStyleCategory
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.ProceduralBackgroundMode
import com.aistudio.aivideostudio.domain.model.ProceduralSceneSpec
import com.aistudio.aivideostudio.domain.model.TextAnimationType
import com.aistudio.aivideostudio.domain.model.VisualMotif

/**
 * Deterministically translates any of the 99+ Lemo-Opuscar Film Styles (and custom user styles)
 * into Mode A procedural shader/Canvas choreography defaults: background generator, kinetic
 * typography style, cinematic framing motif, flare, grain, and color palette.
 */
object FilmStylePresetMapper {

    fun resolveBackgroundMode(style: FilmStyleDefinition?): ProceduralBackgroundMode {
        if (style == null) return ProceduralBackgroundMode.GRADIENT_ORBS
        val key = "${style.slug} ${style.animationPattern} ${style.description}".lowercase()
        return when {
            key.containsAny("cyber", "synthwave", "hologram", "grid", "crt", "terminal", "radar", "lidar", "x-ray", "blueprint", "arcade", "datamosh", "vhs", "telemetry") ->
                ProceduralBackgroundMode.CYBER_GRID
            key.containsAny("starfield", "warp", "orbital", "singularity", "cosmic", "deep space", "constellation", "celestial") ->
                ProceduralBackgroundMode.STARFIELD_WARP
            key.containsAny("aurora", "ribbon", "liquid", "oceanic", "caustic", "mesh", "blob", "oscilloscope", "voronoi", "reaction", "breath", "prism") ->
                ProceduralBackgroundMode.AURORA_WAVES
            key.containsAny("ink", "watercolor", "scroll", "zen", "fresco", "parchment", "impasto", "chalk", "sketchnote", "paper", "map", "terrain", "woodcut", "riso") ->
                ProceduralBackgroundMode.INK_WASH_LAYERS
            key.containsAny("noir", "crimson", "asylum", "shadow", "corridor", "stalk", "silvery", "newsreel", "1920s", "monochrome", "thermal", "dossier") ->
                ProceduralBackgroundMode.NOIR_SPOTLIGHT
            key.containsAny("swiss", "keynote", "brutalist", "isometric", "countdown", "flowchart", "comparison", "flash card", "telestrator", "brick", "rubber", "milestone", "data") ->
                ProceduralBackgroundMode.GEOMETRIC_KINETICS
            key.containsAny("anamorphic", "golden", "sun", "desert", "ember", "forge", "campfire", "canopy", "perfume", "nusantara", "culinary", "sizzle", "laser", "sunset") ->
                ProceduralBackgroundMode.DUOTONE_RAYS
            else -> when (style.category) {
                FilmStyleCategory.CINEMATIC -> ProceduralBackgroundMode.DUOTONE_RAYS
                FilmStyleCategory.DOCUMENTARY -> ProceduralBackgroundMode.NOIR_SPOTLIGHT
                FilmStyleCategory.HISTORICAL -> ProceduralBackgroundMode.INK_WASH_LAYERS
                FilmStyleCategory.SCI_FI -> ProceduralBackgroundMode.CYBER_GRID
                FilmStyleCategory.FANTASY -> ProceduralBackgroundMode.STARFIELD_WARP
                FilmStyleCategory.HORROR -> ProceduralBackgroundMode.NOIR_SPOTLIGHT
                FilmStyleCategory.ANIME_INSPIRED -> ProceduralBackgroundMode.DUOTONE_RAYS
                FilmStyleCategory.MOTION_GRAPHICS -> ProceduralBackgroundMode.GEOMETRIC_KINETICS
                FilmStyleCategory.EDUCATIONAL -> ProceduralBackgroundMode.GEOMETRIC_KINETICS
                FilmStyleCategory.ADVERTISEMENT -> ProceduralBackgroundMode.AURORA_WAVES
                FilmStyleCategory.MUSIC_VIDEO -> ProceduralBackgroundMode.CYBER_GRID
                FilmStyleCategory.EXPLAINER -> ProceduralBackgroundMode.GEOMETRIC_KINETICS
                FilmStyleCategory.STORYTELLING -> ProceduralBackgroundMode.INK_WASH_LAYERS
                FilmStyleCategory.MINIMALIST -> ProceduralBackgroundMode.AURORA_WAVES
                FilmStyleCategory.EXPERIMENTAL -> ProceduralBackgroundMode.STARFIELD_WARP
            }
        }
    }

    fun resolveVisualMotif(style: FilmStyleDefinition?): VisualMotif {
        if (style == null) return VisualMotif.CINEMATIC_BARS
        val key = "${style.slug} ${style.animationPattern}".lowercase()
        return when {
            key.containsAny("hud", "telemetry", "radar", "lidar", "reticle", "thermal", "crt", "dossier", "anatomy", "blueprint", "x-ray", "vhs") ->
                VisualMotif.HUD_RETICLE
            key.containsAny("neon", "laser", "cyber", "synthwave", "sticker", "hype", "rave", "prism", "glass", "shonen") ->
                VisualMotif.GLOW_FRAME
            key.containsAny("minimal", "editorial", "zen", "watercolor", "oral", "nature", "quote", "line art", "notebook") ->
                VisualMotif.MINIMAL_RULE
            else -> when (style.category) {
                FilmStyleCategory.SCI_FI -> VisualMotif.HUD_RETICLE
                FilmStyleCategory.MUSIC_VIDEO, FilmStyleCategory.ANIME_INSPIRED -> VisualMotif.GLOW_FRAME
                FilmStyleCategory.MINIMALIST, FilmStyleCategory.EDUCATIONAL -> VisualMotif.MINIMAL_RULE
                else -> VisualMotif.CINEMATIC_BARS
            }
        }
    }

    fun resolveTextAnimation(style: FilmStyleDefinition?): TextAnimationType {
        if (style == null) return TextAnimationType.FADE_UP
        val key = "${style.slug} ${style.typographyPreset} ${style.animationPattern}".lowercase()
        return when {
            key.containsAny("mono", "typewriter", "terminal", "vcr", "dossier", "telemetry", "countdown", "matrix", "radar") ->
                TextAnimationType.TYPEWRITER
            key.containsAny("pop", "brutalist", "hype", "strike", "trap", "shonen", "16-bit", "arcade", "rave", "rubber") ->
                TextAnimationType.KINETIC_POP
            key.containsAny("swiss", "slide", "isometric", "timeline", "comparison", "route", "flowchart", "blueprint") ->
                TextAnimationType.SLIDE_IN_LEFT
            key.containsAny("editorial", "quote", "storybook", "oral", "chalk", "poem", "minimal") ->
                TextAnimationType.WORD_REVEAL
            else -> when (style.category) {
                FilmStyleCategory.SCI_FI -> TextAnimationType.TYPEWRITER
                FilmStyleCategory.ANIME_INSPIRED, FilmStyleCategory.MUSIC_VIDEO, FilmStyleCategory.ADVERTISEMENT -> TextAnimationType.KINETIC_POP
                FilmStyleCategory.MOTION_GRAPHICS, FilmStyleCategory.EXPLAINER -> TextAnimationType.SLIDE_IN_LEFT
                FilmStyleCategory.MINIMALIST, FilmStyleCategory.DOCUMENTARY -> TextAnimationType.WORD_REVEAL
                else -> TextAnimationType.FADE_UP
            }
        }
    }

    fun buildSceneSpecForStyle(
        style: FilmStyleDefinition?,
        headline: String,
        subtitle: String = "",
        seed: Long = 42L,
        overrideBackgroundMode: ProceduralBackgroundMode? = null,
        overrideTextAnimation: TextAnimationType? = null,
        overrideMotif: VisualMotif? = null,
        particleDensity: Float = 0.55f
    ): ProceduralSceneSpec {
        val bgMode = overrideBackgroundMode ?: resolveBackgroundMode(style)
        val motif = overrideMotif ?: resolveVisualMotif(style)
        val textAnim = overrideTextAnimation ?: resolveTextAnimation(style)
        val palette = style?.paletteHexes.orEmpty()
        val key = "${style?.slug.orEmpty()} ${style?.animationPattern.orEmpty()}".lowercase()
        val hasFlare = key.containsAny("anamorphic", "flare", "neon", "laser", "sunset", "sun", "horizon", "cyber") ||
            style?.category == FilmStyleCategory.CINEMATIC ||
            style?.category == FilmStyleCategory.SCI_FI

        return ProceduralSceneSpec(
            headline = headline,
            subtitle = subtitle,
            backgroundMode = bgMode.id,
            particleDensity = particleDensity.coerceIn(0f, 1f),
            cameraMotion = CameraMotionSpec(
                type = style?.cameraMovement ?: CameraMotionSpec().type,
                intensity = 0.45f
            ),
            backgroundColorHex = palette.getOrElse(0) { 0xFF0A0B0F },
            primaryColorHex = palette.getOrElse(1) { 0xFFF59E0B },
            secondaryColorHex = palette.getOrElse(2) { 0xFF22D3EE },
            seed = seed,
            textAnimation = textAnim,
            visualMotif = motif.id,
            grainStrength = (style?.grainAmount ?: 0.08f).coerceIn(0f, 1f) * 2.5f,
            vignetteStrength = (style?.vignetteStrength ?: 0.35f).coerceIn(0f, 1f),
            anamorphicFlare = hasFlare
        )
    }

    private fun String.containsAny(vararg needles: String): Boolean =
        needles.any { this.contains(it) }
}
