// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/LandmarkDao.kt
package com.example.landmarks.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for landmarks. All UI tabs observe Flows from this DAO.
 */
@Dao
interface LandmarkDao {

    @Query("SELECT * FROM landmarks WHERE isDeleted = 0 ORDER BY id DESC")
    fun observeActiveLandmarks(): Flow<List<LandmarkEntity>>

    @Query("SELECT * FROM landmarks WHERE isDeleted = 1 ORDER BY lastUpdated DESC")
    fun observeDeletedLandmarks(): Flow<List<LandmarkEntity>>

    @Query("SELECT * FROM landmarks WHERE id = :id LIMIT 1")
    fun observeLandmarkById(id: Int): Flow<LandmarkEntity?>

    @Query("SELECT * FROM landmarks WHERE id = :id LIMIT 1")
    suspend fun getLandmarkById(id: Int): LandmarkEntity?

    @Query("SELECT * FROM landmarks")
    suspend fun getAllLandmarksSnapshot(): List<LandmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(landmarks: List<LandmarkEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(landmark: LandmarkEntity)

    @Query("UPDATE landmarks SET isDeleted = 1, lastUpdated = :timestamp WHERE id = :id")
    suspend fun markDeleted(id: Int, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE landmarks SET isDeleted = 0, lastUpdated = :timestamp WHERE id = :id")
    suspend fun markRestored(id: Int, timestamp: Long = System.currentTimeMillis())

    /**
     * Reconciles local cache with active landmarks returned by `get_landmarks`.
     * Never hard-deletes rows: any cached landmark absent from the server's active list
     * is flagged `isDeleted = true` so it remains available in the Deleted/Restore list.
     */
    @Transaction
    suspend fun reconcileWithServer(activeFromServer: List<LandmarkEntity>, now: Long = System.currentTimeMillis()) {
        val serverIds = activeFromServer.mapTo(HashSet()) { it.id }
        val existing = getAllLandmarksSnapshot()

        for (local in existing) {
            if (local.id !in serverIds && !local.isDeleted) {
                markDeleted(local.id, now)
            }
        }
        if (activeFromServer.isNotEmpty()) {
            upsertAll(activeFromServer)
        }
    }
}
