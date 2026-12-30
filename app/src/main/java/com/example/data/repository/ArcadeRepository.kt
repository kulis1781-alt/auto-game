package com.example.data.repository

import com.example.data.local.AiRunDao
import com.example.data.local.AiRunEntity
import kotlinx.coroutines.flow.Flow

class ArcadeRepository(private val aiRunDao: AiRunDao) {
    val allRuns: Flow<List<AiRunEntity>> = aiRunDao.observeAllRuns()

    suspend fun recordRun(
        gameId: String,
        brainId: String,
        score: Int,
        steps: Int,
        won: Boolean,
        summary: String
    ) {
        aiRunDao.insertRun(
            AiRunEntity(
                gameId = gameId,
                brainId = brainId,
                score = score,
                steps = steps,
                won = won,
                summary = summary
            )
        )
    }

    suspend fun clearHistory() {
        aiRunDao.clearAllRuns()
    }
}
