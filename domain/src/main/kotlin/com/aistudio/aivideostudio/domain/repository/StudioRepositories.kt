package com.aistudio.aivideostudio.domain.repository

import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.AiProviderDescriptor
import com.aistudio.aivideostudio.domain.model.FilmStyleDefinition
import com.aistudio.aivideostudio.domain.model.FpsPreset
import com.aistudio.aivideostudio.domain.model.ProviderHealthResult
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.VideoProjectSummary
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeProjects(): Flow<List<VideoProjectSummary>>
    suspend fun getProjectTimeline(projectId: String): TimelineProject?
    suspend fun createProject(title: String, project: TimelineProject): VideoProjectSummary
    suspend fun saveTimelineSnapshot(project: TimelineProject, isAutosave: Boolean)
    suspend fun recoverLatestAutosave(projectId: String): TimelineProject?
    suspend fun deleteProject(projectId: String)
}

interface StyleRepository {
    fun observeStyles(): Flow<List<FilmStyleDefinition>>
    suspend fun getStyleById(styleId: String): FilmStyleDefinition?
    suspend fun saveCustomStyle(style: FilmStyleDefinition)
    suspend fun deleteCustomStyle(styleId: String)
    suspend fun exportStyleJson(style: FilmStyleDefinition): String
    suspend fun importStyleJson(json: String): Result<FilmStyleDefinition>
}

data class StudioSettings(
    val defaultResolution: ResolutionPreset = ResolutionPreset.HD_720P,
    val defaultFps: FpsPreset = FpsPreset.FPS_30,
    val autosaveIntervalSeconds: Int = 15,
    val autoDuckMusic: Boolean = true,
    val selectedProviders: Map<AiCapability, String> = emptyMap(),
    val proxyBaseUrl: String = "",
    val voiceboxBaseUrl: String = ""
)

interface PreferencesRepository {
    val settings: Flow<StudioSettings>
    suspend fun updateSettings(transform: (StudioSettings) -> StudioSettings)
}

interface AiProviderRegistry {
    fun getAllProviders(): List<AiProviderDescriptor>
    fun getProvidersFor(capability: AiCapability): List<AiProviderDescriptor>
    fun isNetworkOnline(): Boolean
    fun isProviderConfigured(providerId: String, proxyBaseUrl: String): Boolean
    suspend fun testProviderConnection(providerId: String, proxyBaseUrl: String = ""): ProviderHealthResult
}
