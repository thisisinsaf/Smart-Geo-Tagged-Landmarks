// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/VisitDao.kt
package com.example.landmarks.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for the offline visit queue and Activity history.
 */
@Dao
interface VisitDao {

    @Query("SELECT * FROM visits ORDER BY createdAt DESC, localId DESC")
    fun observeAllVisits(): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visits WHERE landmarkId = :landmarkId ORDER BY createdAt DESC, localId DESC LIMIT 1")
    fun observeLatestVisitForLandmark(landmarkId: Int): Flow<VisitEntity?>

    @Query("SELECT COUNT(*) FROM visits WHERE status IN ('QUEUED', 'SUBMITTED')")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(visit: VisitEntity): Long

    @Query("SELECT * FROM visits WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): VisitEntity?

    @Query("SELECT * FROM visits WHERE status = :status ORDER BY createdAt ASC, localId ASC")
    suspend fun getVisitsByStatus(status: VisitStatus): List<VisitEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM visits WHERE status IN ('QUEUED', 'SUBMITTED'))")
    suspend fun hasPendingOrSubmittedVisits(): Boolean

    @Query("UPDATE visits SET status = 'SUBMITTED', jobId = :jobId, errorMessage = NULL WHERE localId = :localId")
    suspend fun markSubmitted(localId: Long, jobId: Long)

    @Query("UPDATE visits SET status = 'DONE', distance = :distance, errorMessage = NULL WHERE localId = :localId")
    suspend fun markDone(localId: Long, distance: Double)

    @Query("UPDATE visits SET status = 'FAILED', errorMessage = :errorMessage WHERE localId = :localId")
    suspend fun markFailed(localId: Long, errorMessage: String)

    @Query("UPDATE visits SET attempts = attempts + 1 WHERE localId = :localId")
    suspend fun incrementAttempts(localId: Long)

    /**
     * Explicit user-triggered retry for a failed visit from the Activity screen.
     * Resets attempts and clears any stale jobId so a fresh visit submission can run.
     */
    @Query("UPDATE visits SET status = 'QUEUED', jobId = NULL, errorMessage = NULL, attempts = 0 WHERE localId = :localId")
    suspend fun requeueForManualRetry(localId: Long)
}
