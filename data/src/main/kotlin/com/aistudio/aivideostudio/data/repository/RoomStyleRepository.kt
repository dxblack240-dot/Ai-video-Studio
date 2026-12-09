package com.aistudio.aivideostudio.data.repository

import com.aistudio.aivideostudio.data.local.FilmStyleDao
import com.aistudio.aivideostudio.data.local.FilmStyleEntity
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.repository.StyleRepository
import com.aistudio.aivideostudio.filmstyles.BuiltInFilmStyleCatalog
import com.aistudio.aivideostudio.filmstyles.FilmStyleJsonCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomStyleRepository(
    private val filmStyleDao: FilmStyleDao
) : StyleRepository {

    override fun observeStyles(): Flow<List<FilmStyleDefinition>> =
        filmStyleDao.observeCustomStyles().map { customEntities ->
            val customStyles = customEntities.mapNotNull { entity ->
                FilmStyleJsonCodec.decode(entity.definitionJson).getOrNull()?.copy(isBuiltIn = false)
            }
            customStyles + BuiltInFilmStyleCatalog.allStyles
        }

    override suspend fun getStyleById(styleId: String): FilmStyleDefinition? {
        val custom = filmStyleDao.getById(styleId)?.let {
            FilmStyleJsonCodec.decode(it.definitionJson).getOrNull()?.copy(isBuiltIn = false)
        }
        return custom ?: BuiltInFilmStyleCatalog.allStyles.firstOrNull { it.id == styleId }
    }

    override suspend fun saveCustomStyle(style: FilmStyleDefinition) {
        val customStyle = style.copy(isBuiltIn = false)
        filmStyleDao.upsertStyle(
            FilmStyleEntity(
                id = customStyle.id,
                slug = customStyle.slug,
                name = customStyle.name,
                category = customStyle.category.name,
                isBuiltIn = false,
                definitionJson = FilmStyleJsonCodec.encode(customStyle),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun deleteCustomStyle(styleId: String) {
        filmStyleDao.deleteCustomStyle(styleId)
    }

    override suspend fun exportStyleJson(style: FilmStyleDefinition): String =
        FilmStyleJsonCodec.encode(style)

    override suspend fun importStyleJson(json: String): Result<FilmStyleDefinition> =
        FilmStyleJsonCodec.decode(json).onSuccess { decoded ->
            saveCustomStyle(decoded)
        }
}
