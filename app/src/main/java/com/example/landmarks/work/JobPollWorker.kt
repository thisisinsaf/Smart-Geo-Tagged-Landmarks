// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/work/JobPollWorker.kt
package com.example.landmarks.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.repository.JobPollOutcome

/**
 * Polls `get_job_status` for all `SUBMITTED` visits in Room.
 * Uses WorkManager self-re-enqueue with a 5-second delay instead of a blocking loop,
 * and caps polling attempts so stuck jobs cleanly transition to FAILED.
 */
class JobPollWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LandmarksApp
        val visitRepo = app.visitRepository
        val landmarkRepo = app.landmarkRepository

        val submittedVisits = visitRepo.getSubmittedVisits()
        if (submittedVisits.isEmpty()) {
            return Result.success()
        }

        var completedAny = false
        var stillPending = false
        var transientFailure = false

        for (visit in submittedVisits) {
            if (visit.attempts >= MAX_POLL_ATTEMPTS) {
                visitRepo.markVisitFailed(
                    visit.localId,
                    "Visit status polling timed out after $MAX_POLL_ATTEMPTS attempts."
                )
                continue
            }

            when (visitRepo.pollVisitJobStatus(visit)) {
                is JobPollOutcome.Done -> {
                    completedAny = true
                }
                is JobPollOutcome.FailedTerminal -> {
                    // Already marked FAILED in Room by VisitRepository (covers server "failed", 404, 403).
                }
                JobPollOutcome.Pending -> {
                    if (visit.attempts + 1 >= MAX_POLL_ATTEMPTS) {
                        visitRepo.markVisitFailed(
                            visit.localId,
                            "Visit status polling timed out after $MAX_POLL_ATTEMPTS attempts."
                        )
                    } else {
                        stillPending = true
                    }
                }
                is JobPollOutcome.TransientError -> {
                    transientFailure = true
                }
            }
        }

        if (completedAny) {
            // Refresh landmarks so server-recomputed score, visit_count, and avg_distance update in UI.
            landmarkRepo.refreshLandmarks()
        }

        return when {
            stillPending -> {
                // Re-enqueue next 5s poll via APPEND_OR_REPLACE while this worker finishes cleanly.
                WorkScheduler.enqueueJobPoll(
                    applicationContext,
                    delaySeconds = POLL_DELAY_SECONDS,
                    fromSelfReschedule = true
                )
                Result.success()
            }
            transientFailure -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        private const val POLL_DELAY_SECONDS = 5L
        private const val MAX_POLL_ATTEMPTS = 30
    }
}
