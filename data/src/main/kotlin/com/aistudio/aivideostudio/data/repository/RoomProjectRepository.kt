package com.aistudio.aivideostudio.data.repository

import com.aistudio.aivideostudio.data.local.ProjectDao
import com.aistudio.aivideostudio.data.local.ProjectEntity
import com.aistudio.aivideostudio.data.local.TimelineSnapshotEntity
import com.aistudio.aivideostudio.domain.model.AspectRatioPreset
import com.aistudio.aivideostudio.domain.model.ProjectStatus
import com.aistudio.aivideostudio.domain.model.ResolutionPreset
import com.aistudio.aivideostudio.domain.model.TimelineProject
import com.aistudio.aivideostudio.domain.model.VideoProjectSummary
import com.aistudio.aivideostudio.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomProjectRepository(
    private val projectDao: ProjectDao
) : ProjectRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun observeProjects(): Flow<List<VideoProjectSummary>> =
        projectDao.observeAllProjects().map { list ->
            list.map { it.toSummary() }
        }

    override suspend fun getProjectTimeline(projectId: String): TimelineProject? {
        val snapshot = projectDao.getLatestSnapshot(projectId) ?: return null
        return runCatching { json.decodeFromString<TimelineProject>(snapshot.timelineJson) }.getOrNull()
    }

    override suspend fun createProject(title: String, project: TimelineProject): VideoProjectSummary {
        val now = System.currentTimeMillis()
        val aspect = inferAspectRatio(project.config.width, project.config.height)
        val resolution = inferResolution(project.config.width, project.config.height)
        val entity = ProjectEntity(
            id = project.projectId,
            title = title,
            aspectRatio = aspect.name,
            resolution = resolution.name,
            fps = project.config.fps,
            activeStyleId = null,
            durationUs = project.totalDurationUs,
            status = ProjectStatus.DRAFT.name,
            clipCount = project.tracks.sumOf { it.clips.size },
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            lastAutosaveAtEpochMs = now
        )
        projectDao.upsertProject(entity)
        saveTimelineSnapshot(project, isAutosave = false)
        return entity.toSummary()
    }

    override suspend fun saveTimelineSnapshot(project: TimelineProject, isAutosave: Boolean) {
        val now = System.currentTimeMillis()
        val existing = projectDao.getProjectById(project.projectId)
        val nextRev = projectDao.getMaxRevision(project.projectId) + 1
        val encoded = json.encodeToString(project)

        val updatedEntity = (existing ?: ProjectEntity(
            id = project.projectId,
            title = project.title,
            aspectRatio = inferAspectRatio(project.config.width, project.config.height).name,
            resolution = inferResolution(project.config.width, project.config.height).name,
            fps = project.config.fps,
            activeStyleId = null,
            durationUs = project.totalDurationUs,
            status = ProjectStatus.READY.name,
            clipCount = project.tracks.sumOf { it.clips.size },
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            lastAutosaveAtEpochMs = now
        )).copy(
            title = project.title,
            fps = project.config.fps,
            durationUs = project.totalDurationUs,
            clipCount = project.tracks.sumOf { it.clips.size },
            updatedAtEpochMs = now,
            lastAutosaveAtEpochMs = if (isAutosave) now else (existing?.lastAutosaveAtEpochMs ?: now)
        )
        projectDao.upsertProject(updatedEntity)
        projectDao.insertSnapshot(
            TimelineSnapshotEntity(
                projectId = project.projectId,
                revision = nextRev,
                timelineJson = encoded,
                isAutosaveCheckpoint = isAutosave,
                createdAtEpochMs = now
            )
        )
        projectDao.pruneOldSnapshots(project.projectId)
    }

    override suspend fun recoverLatestAutosave(projectId: String): TimelineProject? {
        val snapshot = projectDao.getLatestAutosaveSnapshot(projectId) ?: return null
        return runCatching { json.decodeFromString<TimelineProject>(snapshot.timelineJson) }.getOrNull()
    }

    override suspend fun deleteProject(projectId: String) {
        projectDao.deleteProjectById(projectId)
    }

    private fun ProjectEntity.toSummary(): VideoProjectSummary = VideoProjectSummary(
        id = id,
        title = title,
        aspectRatio = runCatching { AspectRatioPreset.valueOf(aspectRatio) }
            .getOrDefault(AspectRatioPreset.LANDSCAPE_16_9),
        resolution = runCatching { ResolutionPreset.valueOf(resolution) }
            .getOrDefault(ResolutionPreset.HD_720P),
        fps = fps,
        activeStyleId = activeStyleId,
        durationUs = durationUs,
        status = runCatching { ProjectStatus.valueOf(status) }.getOrDefault(ProjectStatus.DRAFT),
        updatedAtEpochMs = updatedAtEpochMs,
        clipCount = clipCount
    )

    private fun inferAspectRatio(width: Int, height: Int): AspectRatioPreset = when {
        height > width -> AspectRatioPreset.PORTRAIT_9_16
        width == height -> AspectRatioPreset.SQUARE_1_1
        else -> AspectRatioPreset.LANDSCAPE_16_9
    }

    private fun inferResolution(width: Int, height: Int): ResolutionPreset {
        val shortEdge = minOf(width, height)
        return when {
            shortEdge >= 2160 -> ResolutionPreset.UHD_4K
            shortEdge >= 1080 -> ResolutionPreset.FHD_1080P
            shortEdge >= 720 -> ResolutionPreset.HD_720P
            else -> ResolutionPreset.SD_480P
        }
    }
}
