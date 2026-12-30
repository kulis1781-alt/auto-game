package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ai_runs")
data class AiRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    val brainId: String,
    val score: Int,
    val steps: Int,
    val won: Boolean,
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
)
