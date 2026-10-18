package com.otakon.notifier.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local Room database for task storage.
 * Single table: tasks (version 1).
 */
@Database(entities = [TaskEntity::class], version = 1, exportSchema = false)
abstract class OtakonDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var INSTANCE: OtakonDatabase? = null

        fun getInstance(context: Context): OtakonDatabase =
            INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    OtakonDatabase::class.java,
                    "otakon_db"
                )
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
    }
}
