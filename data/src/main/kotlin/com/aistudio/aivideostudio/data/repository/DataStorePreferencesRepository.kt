package com.aistudio.aivideostudio.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.repository.PreferencesRepository
import com.aistudio.aivideostudio.domain.repository.StudioSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "studio_settings")

class DataStorePreferencesRepository(
    private val context: Context
) : PreferencesRepository {

    private object Keys {
        val DEFAULT_RES = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = stringPreferencesKey("default_fps")
        val AUTOSAVE_SEC = intPreferencesKey("autosave_interval_sec")
        val AUTO_DUCK = booleanPreferencesKey("auto_duck_music")
        val PROXY_URL = stringPreferencesKey("proxy_base_url")
        val VOICEBOX_URL = stringPreferencesKey("voicebox_base_url")
        fun providerKey(cap: AiCapability) = stringPreferencesKey("provider_${cap.name}")
    }

    override val settings: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        val selected = AiCapability.entries.mapNotNull { cap ->
            prefs[Keys.providerKey(cap)]?.let { cap to it }
        }.toMap()

        StudioSettings(
            defaultResolution = prefs[Keys.DEFAULT_RES]
                ?.let { runCatching { ResolutionPreset.valueOf(it) }.getOrNull() }
                ?: ResolutionPreset.HD_720P,
            defaultFps = prefs[Keys.DEFAULT_FPS]
                ?.let { runCatching { FpsPreset.valueOf(it) }.getOrNull() }
                ?: FpsPreset.FPS_30,
            autosaveIntervalSeconds = prefs[Keys.AUTOSAVE_SEC] ?: 15,
            autoDuckMusic = prefs[Keys.AUTO_DUCK] ?: true,
            selectedProviders = selected,
            proxyBaseUrl = prefs[Keys.PROXY_URL].orEmpty(),
            voiceboxBaseUrl = prefs[Keys.VOICEBOX_URL].orEmpty()
        )
    }

    override suspend fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        val current = settings.first()
        val updated = transform(current)
        context.studioDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_RES] = updated.defaultResolution.name
            prefs[Keys.DEFAULT_FPS] = updated.defaultFps.name
            prefs[Keys.AUTOSAVE_SEC] = updated.autosaveIntervalSeconds
            prefs[Keys.AUTO_DUCK] = updated.autoDuckMusic
            prefs[Keys.PROXY_URL] = updated.proxyBaseUrl
            prefs[Keys.VOICEBOX_URL] = updated.voiceboxBaseUrl
            updated.selectedProviders.forEach { (cap, id) ->
                prefs[Keys.providerKey(cap)] = id
            }
        }
    }
}
