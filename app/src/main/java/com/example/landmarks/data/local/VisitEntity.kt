// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/VisitEntity.kt
package com.example.landmarks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Lifecycle state of a landmark visit stored in Room.
 */
enum class VisitStatus {
    QUEUED,
    SUBMITTED,
    DONE,
    FAILED
}

/**
 * Serves as BOTH the durable offline visit queue and the live Activity history log.
 * Persisting every transition in Room guarantees pending visits survive process death and reboot.
 */
@Entity(tableName = "visits")
data class VisitEntity(
    @PrimaryKey(autoGenerate = true)
    val localId: Long = 0L,
    val landmarkId: Int,
    val landmarkTitle: String,
    val userLat: Double,
    val userLon: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val status: VisitStatus = VisitStatus.QUEUED,
    val jobId: Long? = null,
    val distance: Double? = null,
    val errorMessage: String? = null,
    val attempts: Int = 0
)
