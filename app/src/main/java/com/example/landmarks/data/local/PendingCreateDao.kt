// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/PendingCreateDao.kt
package com.example.landmarks.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for landmarks queued offline awaiting multipart upload.
 */
@Dao
interface PendingCreateDao {

    @Query("SELECT * FROM pending_creates ORDER BY createdAt DESC, localId DESC")
    fun observePendingCreates(): Flow<List<PendingCreateEntity>>

    @Query("SELECT * FROM pending_creates WHERE status = 'QUEUED' ORDER BY createdAt ASC, localId ASC")
    suspend fun getQueuedCreates(): List<PendingCreateEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM pending_creates WHERE status IN ('QUEUED', 'UPLOADING'))")
    suspend fun hasPendingCreates(): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PendingCreateEntity): Long

    @Query("UPDATE pending_creates SET status = :status, errorMessage = :errorMessage WHERE localId = :localId")
    suspend fun updateStatus(localId: Long, status: PendingCreateStatus, errorMessage: String? = null)

    @Query("UPDATE pending_creates SET status = 'QUEUED', errorMessage = NULL WHERE localId = :localId")
    suspend fun requeueForRetry(localId: Long)

    @Query("UPDATE pending_creates SET status = 'QUEUED' WHERE status = 'UPLOADING'")
    suspend fun resetInterruptedUploads()

    @Query("DELETE FROM pending_creates WHERE localId = :localId")
    suspend fun deleteByLocalId(localId: Long)
}
