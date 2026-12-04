// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/LandmarkEntity.kt
package com.example.landmarks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local Room representation of a geo-tagged landmark.
 * Acts as the single source of truth for Map, Landmarks list, and Add/View tabs.
 * Soft-deleted rows are kept with [isDeleted] = true instead of hard-deleted so users can restore them.
 */
@Entity(tableName = "landmarks")
data class LandmarkEntity(
    @PrimaryKey
    val id: Int,
    val title: String,
    val lat: Double,
    val lon: Double,
    val imageUrl: String?,
    val score: Double,
    val visitCount: Int,
    val avgDistance: Double,
    val isDeleted: Boolean = false,
    val lastUpdated: Long = System.currentTimeMillis()
)
