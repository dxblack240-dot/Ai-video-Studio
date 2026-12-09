package com.aistudio.aivideostudio.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val aspectRatio: String,
    val resolution: String,
    val fps: Int,
    val activeStyleId: String?,
    val durationUs: Long,
    val status: String,
    val clipCount: Int,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val lastAutosaveAtEpochMs: Long
)

@Entity(
    tableName = "timeline_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class TimelineSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val revision: Int,
    val timelineJson: String,
    val isAutosaveCheckpoint: Boolean,
    val createdAtEpochMs: Long
)

@Entity(tableName = "film_styles")
data class FilmStyleEntity(
    @PrimaryKey val id: String,
    val slug: String,
    val name: String,
    val category: String,
    val isBuiltIn: Boolean,
    val definitionJson: String,
    val updatedAtEpochMs: Long
)
