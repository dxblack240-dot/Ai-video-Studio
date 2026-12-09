package com.aistudio.aivideostudio.filmstyles

import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object FilmStyleJsonCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun encode(style: FilmStyleDefinition): String = json.encodeToString(style)

    fun decode(rawJson: String): Result<FilmStyleDefinition> = runCatching {
        val parsed = json.decodeFromString<FilmStyleDefinition>(rawJson)
        require(parsed.name.isNotBlank()) { "Style name cannot be blank." }
        require(parsed.paletteHexes.isNotEmpty()) { "Style must define at least one palette color." }
        parsed.copy(isBuiltIn = false)
    }
}
