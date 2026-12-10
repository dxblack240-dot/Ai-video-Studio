package com.example.navigation

import kotlinx.serialization.Serializable

sealed interface StudioRoute {
    @Serializable data object Home : StudioRoute
    @Serializable data object AiVideoGenerator : StudioRoute
    @Serializable data object AiDirector : StudioRoute
    @Serializable data object FilmStyles : StudioRoute
    @Serializable data object VideoEditor : StudioRoute
    @Serializable data object VoiceStudio : StudioRoute
    @Serializable data object VoiceboxStudio : StudioRoute
    @Serializable data object MusicStudio : StudioRoute
    @Serializable data object SoundEffects : StudioRoute
    @Serializable data object ProjectLibrary : StudioRoute
    @Serializable data object Export : StudioRoute
    @Serializable data object Settings : StudioRoute
}
