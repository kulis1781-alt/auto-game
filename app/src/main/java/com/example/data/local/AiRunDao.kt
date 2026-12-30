package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AiRunDao {
    @Query("SELECT * FROM ai_runs ORDER BY timestamp DESC LIMIT 120")
    fun observeAllRuns(): Flow<List<AiRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: AiRunEntity)

    @Query("DELETE FROM ai_runs")
    suspend fun clearAllRuns()
}
