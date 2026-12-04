// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/work/VisitSubmitWorker.kt
package com.example.landmarks.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.remote.ApiResult

/**
 * Drains the Room `QUEUED` visit queue when internet is available.
 * Idempotent: skips POSTing any row that already has a `jobId`, and hands off
 * `SUBMITTED` rows to [JobPollWorker].
 */
class VisitSubmitWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LandmarksApp
        val visitRepo = app.visitRepository

        val queuedVisits = visitRepo.getQueuedVisits()
        if (queuedVisits.isEmpty()) {
            if (visitRepo.getSubmittedVisits().isNotEmpty()) {
                WorkScheduler.enqueueJobPoll(applicationContext, delaySeconds = 5L)
            }
            return Result.success()
        }

        var submittedAny = false
        var needsRetry = false

        for (visit in queuedVisits) {
            when (val result = visitRepo.submitQueuedVisit(visit)) {
                is ApiResult.Success -> {
                    submittedAny = true
                }
                is ApiResult.Error.InvalidKey -> {
                    // Key is rejected by the server; stop retrying until the user fixes local.properties.
                    if (submittedAny || visitRepo.getSubmittedVisits().isNotEmpty()) {
                        WorkScheduler.enqueueJobPoll(applicationContext, delaySeconds = 5L)
                    }
                    return Result.failure()
                }
                is ApiResult.Error.NetworkError,
                is ApiResult.Error.TimeoutError -> {
                    needsRetry = true
                }
                is ApiResult.Error.HttpError -> {
                    if (result.httpCode >= 500) {
                        needsRetry = true
                    }
                    // 4xx permanent errors were already marked FAILED in VisitRepository.
                }
                is ApiResult.Error -> {
                    // Other terminal errors were already marked FAILED in VisitRepository.
                }
            }
        }

        if (submittedAny || visitRepo.getSubmittedVisits().isNotEmpty()) {
            WorkScheduler.enqueueJobPoll(applicationContext, delaySeconds = 5L)
        }

        return if (needsRetry) Result.retry() else Result.success()
    }
}
