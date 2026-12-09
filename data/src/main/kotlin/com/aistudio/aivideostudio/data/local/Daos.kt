package com.aistudio.aivideostudio.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: TimelineSnapshotEntity)

    @Query("SELECT * FROM timeline_snapshots WHERE projectId = :projectId ORDER BY id DESC LIMIT 1")
    suspend fun getLatestSnapshot(projectId: String): TimelineSnapshotEntity?

    @Query("SELECT * FROM timeline_snapshots WHERE projectId = :projectId AND isAutosaveCheckpoint = 1 ORDER BY id DESC LIMIT 1")
    suspend fun getLatestAutosaveSnapshot(projectId: String): TimelineSnapshotEntity?

    @Query("SELECT COALESCE(MAX(revision), 0) FROM timeline_snapshots WHERE projectId = :projectId")
    suspend fun getMaxRevision(projectId: String): Int

    @Query(
        "DELETE FROM timeline_snapshots WHERE projectId = :projectId AND id NOT IN " +
            "(SELECT id FROM timeline_snapshots WHERE projectId = :projectId ORDER BY id DESC LIMIT 20)"
    )
    suspend fun pruneOldSnapshots(projectId: String)
}

@Dao
interface FilmStyleDao {
    @Query("SELECT * FROM film_styles ORDER BY updatedAtEpochMs DESC")
    fun observeCustomStyles(): Flow<List<FilmStyleEntity>>

    @Query("SELECT * FROM film_styles WHERE id = :styleId LIMIT 1")
    suspend fun getById(styleId: String): FilmStyleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStyle(entity: FilmStyleEntity)

    @Query("DELETE FROM film_styles WHERE id = :styleId AND isBuiltIn = 0")
    suspend fun deleteCustomStyle(styleId: String)
}
