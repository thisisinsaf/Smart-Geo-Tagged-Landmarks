// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/PendingCreateEntity.kt
package com.example.landmarks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Upload status for landmarks created while the device is offline.
 */
enum class PendingCreateStatus {
    QUEUED,
    UPLOADING,
    FAILED
}

/**
 * Holds offline-created landmark submissions until WorkManager uploads them via multipart/form-data.
 * [localImageUri] points to a compressed image file copied into app-internal storage so URI permissions
 * never expire across process death or device reboot.
 */
@Entity(tableName = "pending_creates")
data class PendingCreateEntity(
    @PrimaryKey(autoGenerate = true)
    val localId: Long = 0L,
    val title: String,
    val lat: Double,
    val lon: Double,
    val localImageUri: String,
    val status: PendingCreateStatus = PendingCreateStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
