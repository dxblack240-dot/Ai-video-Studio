package com.aistudio.aivideostudio.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class FilmStyleCategory(val displayName: String) {
    CINEMATIC("Cinematic"),
    DOCUMENTARY("Documentary"),
    HISTORICAL("Historical"),
    SCI_FI("Sci-Fi"),
    FANTASY("Fantasy"),
    HORROR("Horror"),
    ANIME_INSPIRED("Anime-Inspired"),
    MOTION_GRAPHICS("Motion Graphics"),
    EDUCATIONAL("Educational"),
    ADVERTISEMENT("Advertisement"),
    MUSIC_VIDEO("Music Video"),
    EXPLAINER("Explainer"),
    STORYTELLING("Storytelling"),
    MINIMALIST("Minimalist"),
    EXPERIMENTAL("Experimental")
}

@Serializable
data class FilmStyleDefinition(
    val id: String,
    val slug: String,
    val name: String,
    val category: FilmStyleCategory,
    val description: String,
    val visualExampleNote: String,
    val paletteHexes: List<Long>,
    val colorGradingNote: String,
    val typographyPreset: String,
    val cameraMovement: CameraMotionType,
    val animationPattern: String,
    val transitionType: TransitionType,
    val audioDirection: String,
    val renderingInstructions: String,
    val contrastBoost: Float = 1.08f,
    val saturationBoost: Float = 1.0f,
    val warmthShift: Float = 0f,
    val vignetteStrength: Float = 0.25f,
    val grainAmount: Float = 0.08f,
    val isBuiltIn: Boolean = true
)
