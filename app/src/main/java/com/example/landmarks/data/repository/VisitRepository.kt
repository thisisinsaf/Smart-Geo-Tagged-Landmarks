// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/repository/VisitRepository.kt
package com.example.landmarks.data.repository

import com.example.landmarks.data.local.VisitDao
import com.example.landmarks.data.local.VisitEntity
import com.example.landmarks.data.local.VisitStatus
import com.example.landmarks.data.remote.ApiConstants
import com.example.landmarks.data.remote.ApiResult
import com.example.landmarks.data.remote.ApiService
import com.example.landmarks.data.remote.VisitRequestDto
import com.example.landmarks.data.remote.safeApiCall
import kotlinx.coroutines.flow.Flow

/**
 * Outcome of a single `get_job_status` poll used by WorkManager to decide whether to
 * finalize, keep polling, retry with backoff, or mark terminal failure.
 */
sealed class JobPollOutcome {
    data class Done(val distance: Double) : JobPollOutcome()
    data object Pending : JobPollOutcome()
    data class TransientError(val reason: String) : JobPollOutcome()
    data class FailedTerminal(val reason: String, val isInvalidKey: Boolean = false) : JobPollOutcome()
}

/**
 * Repository managing the offline-capable visit queue and live Activity history via Room.
 */
class VisitRepository(
    private val apiService: ApiService,
    private val visitDao: VisitDao
) {

    fun observeAllVisits(): Flow<List<VisitEntity>> =
        visitDao.observeAllVisits()

    fun observeLatestVisitForLandmark(landmarkId: Int): Flow<VisitEntity?> =
        visitDao.observeLatestVisitForLandmark(landmarkId)

    fun observePendingCount(): Flow<Int> =
        visitDao.observePendingCount()

    /**
     * Inserts a visit immediately with [VisitStatus.QUEUED] so the UI updates right away
     * and the visit survives offline periods, process death, or reboot.
     */
    suspend fun enqueueVisit(
        landmarkId: Int,
        landmarkTitle: String,
        userLat: Double,
        userLon: Double
    ): Long {
        val entity = VisitEntity(
            landmarkId = landmarkId,
            landmarkTitle = landmarkTitle,
            userLat = userLat,
            userLon = userLon,
            createdAt = System.currentTimeMillis(),
            status = VisitStatus.QUEUED
        )
        return visitDao.insert(entity)
    }

    suspend fun getQueuedVisits(): List<VisitEntity> =
        visitDao.getVisitsByStatus(VisitStatus.QUEUED)

    suspend fun getSubmittedVisits(): List<VisitEntity> =
        visitDao.getVisitsByStatus(VisitStatus.SUBMITTED)

    suspend fun hasPendingOrSubmittedVisits(): Boolean =
        visitDao.hasPendingOrSubmittedVisits()

    /**
     * Submits a QUEUED visit to `visit_landmark`.
     * Idempotent: if [visit.jobId] is already present, it skips the network POST and transitions
     * straight to [VisitStatus.SUBMITTED] so duplicate server jobs are never created.
     */
    suspend fun submitQueuedVisit(visit: VisitEntity): ApiResult<Long> {
        visit.jobId?.let { existingJobId ->
            visitDao.markSubmitted(visit.localId, existingJobId)
            return ApiResult.Success(existingJobId)
        }

        val request = VisitRequestDto(
            landmarkId = visit.landmarkId,
            userLat = visit.userLat,
            userLon = visit.userLon
        )
        return when (val result = safeApiCall { apiService.visitLandmark(request) }) {
            is ApiResult.Success -> {
                val err = result.data.safeError()
                if (err != null) {
                    visitDao.markFailed(visit.localId, err)
                    return ApiResult.Error.HttpError(200, err, err)
                }
                val jobId = result.data.safeJobId()
                if (jobId == null) {
                    val parseErr = "Server did not return a valid job_id."
                    visitDao.markFailed(visit.localId, parseErr)
                    return ApiResult.Error.ParseError(parseErr)
                }
                visitDao.markSubmitted(visit.localId, jobId)
                ApiResult.Success(jobId)
            }
            is ApiResult.Error -> {
                // Terminal 4xx errors (missing fields, landmark not found, invalid key) should not retry forever.
                when (result) {
                    is ApiResult.Error.InvalidKey,
                    is ApiResult.Error.NotFound -> {
                        visitDao.markFailed(visit.localId, result.message)
                    }
                    is ApiResult.Error.HttpError -> {
                        if (result.httpCode in 400..499) {
                            visitDao.markFailed(visit.localId, result.message)
                        }
                    }
                    else -> {
                        // Network, timeout, and 5xx remain QUEUED so WorkManager retries with backoff.
                    }
                }
                result
            }
        }
    }

    /**
     * Polls `get_job_status` once for a SUBMITTED visit and updates Room on terminal states.
     */
    suspend fun pollVisitJobStatus(visit: VisitEntity): JobPollOutcome {
        val jobId = visit.jobId ?: run {
            val msg = "Missing job_id for submitted visit."
            visitDao.markFailed(visit.localId, msg)
            return JobPollOutcome.FailedTerminal(msg)
        }

        return when (val result = safeApiCall { apiService.getJobStatus(jobId) }) {
            is ApiResult.Success -> {
                val dto = result.data
                when (dto.safeStatus()) {
                    ApiConstants.STATUS_DONE -> {
                        val distance = dto.safeDistanceOrNull() ?: 0.0
                        visitDao.markDone(visit.localId, distance)
                        JobPollOutcome.Done(distance)
                    }
                    ApiConstants.STATUS_FAILED -> {
                        val msg = dto.safeError() ?: "Visit job failed on server."
                        visitDao.markFailed(visit.localId, msg)
                        JobPollOutcome.FailedTerminal(msg)
                    }
                    else -> {
                        // Treat "pending" (or unrecognized non-terminal status) as still processing.
                        visitDao.incrementAttempts(visit.localId)
                        JobPollOutcome.Pending
                    }
                }
            }
            is ApiResult.Error.InvalidKey -> {
                visitDao.markFailed(visit.localId, result.message)
                JobPollOutcome.FailedTerminal(result.message, isInvalidKey = true)
            }
            is ApiResult.Error.NotFound -> {
                // Spec: 404 job_not_found must be treated as failed.
                val msg = result.errorCode ?: result.message
                visitDao.markFailed(visit.localId, msg)
                JobPollOutcome.FailedTerminal(msg)
            }
            is ApiResult.Error.HttpError -> {
                if (result.httpCode in 400..499) {
                    visitDao.markFailed(visit.localId, result.message)
                    JobPollOutcome.FailedTerminal(result.message)
                } else {
                    JobPollOutcome.TransientError(result.message)
                }
            }
            is ApiResult.Error.NetworkError,
            is ApiResult.Error.TimeoutError -> JobPollOutcome.TransientError(result.message)
            is ApiResult.Error.ParseError,
            is ApiResult.Error.UnknownError -> {
                visitDao.incrementAttempts(visit.localId)
                JobPollOutcome.TransientError(result.message)
            }
        }
    }

    suspend fun markVisitFailed(localId: Long, reason: String) {
        visitDao.markFailed(localId, reason)
    }

    suspend fun requeueFailedVisit(localId: Long) {
        visitDao.requeueForManualRetry(localId)
    }
}
