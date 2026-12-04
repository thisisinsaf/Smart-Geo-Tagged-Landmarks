// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/repository/LandmarkRepository.kt
package com.example.landmarks.data.repository

import com.example.landmarks.data.local.LandmarkDao
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.data.local.PendingCreateDao
import com.example.landmarks.data.local.PendingCreateEntity
import com.example.landmarks.data.local.PendingCreateStatus
import com.example.landmarks.data.remote.ApiConstants
import com.example.landmarks.data.remote.ApiResult
import com.example.landmarks.data.remote.ApiService
import com.example.landmarks.data.remote.LandmarkDto
import com.example.landmarks.data.remote.safeApiCall
import com.example.landmarks.util.UrlUtils
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * Repository managing landmarks with Room as the single source of truth.
 * UI screens observe Room Flows; network responses reconcile into Room without hard-deleting rows.
 */
class LandmarkRepository(
    private val apiService: ApiService,
    private val landmarkDao: LandmarkDao,
    private val pendingCreateDao: PendingCreateDao
) {

    fun observeActiveLandmarks(): Flow<List<LandmarkEntity>> =
        landmarkDao.observeActiveLandmarks()

    fun observeDeletedLandmarks(): Flow<List<LandmarkEntity>> =
        landmarkDao.observeDeletedLandmarks()

    fun observeLandmarkById(id: Int): Flow<LandmarkEntity?> =
        landmarkDao.observeLandmarkById(id)

    fun observePendingCreates(): Flow<List<PendingCreateEntity>> =
        pendingCreateDao.observePendingCreates()

    /**
     * Fetches active landmarks from the server and reconciles them into Room.
     * Any cached landmark omitted by the server (or flagged inactive) is marked `isDeleted = true`
     * so soft-deleted landmarks remain visible in the Deleted section for restore.
     */
    suspend fun refreshLandmarks(): ApiResult<Unit> {
        return when (val result = safeApiCall { apiService.getLandmarks() }) {
            is ApiResult.Success -> {
                val now = System.currentTimeMillis()
                val mapped = result.data.mapNotNull { dto -> dto.toEntityOrNull(now) }
                val activeFromServer = mapped.filter { !it.isDeleted }
                val inactiveFromServer = mapped.filter { it.isDeleted }

                landmarkDao.reconcileWithServer(activeFromServer, now)
                if (inactiveFromServer.isNotEmpty()) {
                    landmarkDao.upsertAll(inactiveFromServer)
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> result
        }
    }

    /**
     * Uploads a new landmark using `multipart/form-data` and refreshes the local cache on success.
     */
    suspend fun createLandmark(
        title: String,
        lat: Double,
        lon: Double,
        imageFile: File?
    ): ApiResult<Int> {
        val textPlain = "text/plain".toMediaType()
        val titlePart = title.toRequestBody(textPlain)
        val latPart = lat.toString().toRequestBody(textPlain)
        val lonPart = lon.toString().toRequestBody(textPlain)

        val imagePart = imageFile?.let { file ->
            val mimeType = guessImageMimeType(file.name)
            val body = file.asRequestBody(mimeType.toMediaType())
            MultipartBody.Part.createFormData(ApiConstants.PART_IMAGE, file.name, body)
        }

        return when (val result = safeApiCall {
            apiService.createLandmark(
                title = titlePart,
                lat = latPart,
                lon = lonPart,
                image = imagePart
            )
        }) {
            is ApiResult.Success -> {
                val err = result.data.safeError()
                if (err != null) {
                    return ApiResult.Error.HttpError(200, err, err)
                }
                val newId = result.data.safeId()
                    ?: return ApiResult.Error.ParseError("Server did not return a valid landmark id.")

                // Best-effort refresh so server-assigned image path and initial score appear immediately.
                refreshLandmarks()
                ApiResult.Success(newId)
            }
            is ApiResult.Error -> result
        }
    }

    /**
     * Soft-deletes a landmark on the server and marks it `isDeleted = true` in Room so
     * Map/Landmarks hide it immediately while keeping it available to restore.
     */
    suspend fun deleteLandmark(id: Int): ApiResult<Unit> {
        return when (val result = safeApiCall { apiService.deleteLandmark(id) }) {
            is ApiResult.Success -> {
                val err = result.data.safeError()
                if (err != null) {
                    return ApiResult.Error.HttpError(200, err, err)
                }
                landmarkDao.markDeleted(id)
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> result
        }
    }

    /**
     * Restores a soft-deleted landmark on the server, marks it active locally, and refreshes.
     */
    suspend fun restoreLandmark(id: Int): ApiResult<Unit> {
        return when (val result = safeApiCall { apiService.restoreLandmark(id) }) {
            is ApiResult.Success -> {
                val err = result.data.safeError()
                if (err != null) {
                    return ApiResult.Error.HttpError(200, err, err)
                }
                landmarkDao.markRestored(id)
                refreshLandmarks()
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> result
        }
    }

    // --- Offline PendingCreate queue helpers ---

    suspend fun queuePendingCreate(
        title: String,
        lat: Double,
        lon: Double,
        localImagePath: String
    ): Long {
        return pendingCreateDao.insert(
            PendingCreateEntity(
                title = title,
                lat = lat,
                lon = lon,
                localImageUri = localImagePath,
                status = PendingCreateStatus.QUEUED
            )
        )
    }

    suspend fun getQueuedPendingCreates(): List<PendingCreateEntity> =
        pendingCreateDao.getQueuedCreates()

    suspend fun hasPendingCreates(): Boolean =
        pendingCreateDao.hasPendingCreates()

    suspend fun updatePendingCreateStatus(
        localId: Long,
        status: PendingCreateStatus,
        errorMessage: String? = null
    ) {
        pendingCreateDao.updateStatus(localId, status, errorMessage)
    }

    suspend fun requeuePendingCreate(localId: Long) {
        pendingCreateDao.requeueForRetry(localId)
    }

    suspend fun resetInterruptedPendingCreates() {
        pendingCreateDao.resetInterruptedUploads()
    }

    suspend fun deletePendingCreate(localId: Long) {
        pendingCreateDao.deleteByLocalId(localId)
    }

    private fun LandmarkDto.toEntityOrNull(now: Long): LandmarkEntity? {
        val parsedId = safeId() ?: return null
        return LandmarkEntity(
            id = parsedId,
            title = safeTitle(),
            lat = safeLat(),
            lon = safeLon(),
            imageUrl = UrlUtils.resolveImageUrl(safeImagePath()),
            score = safeScore(),
            visitCount = safeVisitCount(),
            avgDistance = safeAvgDistance(),
            isDeleted = !safeIsActive(),
            lastUpdated = now
        )
    }

    private fun guessImageMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }
}
