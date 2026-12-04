// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/AppDatabase.kt
package com.example.landmarks.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Single Room database for the application, acting as the single source of truth
 * shared across UI ViewModels, Repositories, and background WorkManager workers.
 */
@Database(
    entities = [
        LandmarkEntity::class,
        VisitEntity::class,
        PendingCreateEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun landmarkDao(): LandmarkDao
    abstract fun visitDao(): VisitDao
    abstract fun pendingCreateDao(): PendingCreateDao

    companion object {
        private const val DATABASE_NAME = "smart_geo_landmarks.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
