package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [AiRunEntity::class], version = 1, exportSchema = false)
abstract class ArcadeDatabase : RoomDatabase() {
    abstract fun aiRunDao(): AiRunDao

    companion object {
        @Volatile
        private var instance: ArcadeDatabase? = null

        fun getInstance(context: Context): ArcadeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArcadeDatabase::class.java,
                    "neuro_arcade.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
