package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DubbingDao {
    @Query("SELECT * FROM dubbing_projects ORDER BY createdAtMillis DESC")
    fun observeAllProjects(): Flow<List<DubbingProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: DubbingProjectEntity): Long

    @Query("UPDATE dubbing_projects SET dubbedAudioPath = :dubbedAudioPath WHERE id = :id")
    suspend fun updateDubbedAudioPath(id: Long, dubbedAudioPath: String)

    @Query("UPDATE dubbing_projects SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM dubbing_projects WHERE id = :id")
    suspend fun deleteProjectById(id: Long)
}
