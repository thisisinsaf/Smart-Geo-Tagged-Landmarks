// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/work/WorkScheduler.kt
package com.example.landmarks.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.landmarks.LandmarksApp
import java.util.concurrent.TimeUnit

/**
 * Single entry point for scheduling constrained, unique WorkManager jobs for:
 * 1) Draining offline/queued visits (`VisitSubmitWorker`)
 * 2) Polling async server job status (`JobPollWorker`)
 * 3) Uploading offline-created landmarks (`PendingCreateUploadWorker`)
 */
object WorkScheduler {

    private const val WORK_VISIT_SUBMIT = "visit_submit_work"
    private const val WORK_JOB_POLL = "job_poll_work"
    private const val WORK_PENDING_CREATE = "pending_create_upload_work"

    private val connectedConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Enqueues [VisitSubmitWorker] with NetworkType.CONNECTED + exponential backoff.
     * Uses APPEND_OR_REPLACE when triggered by a new user visit so a currently finishing worker
     * never causes the newly inserted Room row to be missed, and KEEP for startup checks.
     */
    fun enqueueVisitSubmit(context: Context, appendIfRunning: Boolean = true) {
        val request = OneTimeWorkRequestBuilder<VisitSubmitWorker>()
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        val policy = if (appendIfRunning) {
            ExistingWorkPolicy.APPEND_OR_REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_VISIT_SUBMIT, policy, request)
    }

    /**
     * Enqueues [JobPollWorker] with an initial delay (default 5s).
     * When [fromSelfReschedule] is true, uses APPEND_OR_REPLACE because the current JobPollWorker
     * is still RUNNING when it schedules the next poll cycle (KEEP would drop the next run).
     */
    fun enqueueJobPoll(
        context: Context,
        delaySeconds: Long = 5L,
        fromSelfReschedule: Boolean = false
    ) {
        val builder = OneTimeWorkRequestBuilder<JobPollWorker>()
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)

        if (delaySeconds > 0L) {
            builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
        }

        val policy = if (fromSelfReschedule) {
            ExistingWorkPolicy.APPEND_OR_REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_JOB_POLL, policy, builder.build())
    }

    /**
     * Enqueues [PendingCreateUploadWorker] for offline-created landmarks waiting for upload.
     */
    fun enqueuePendingCreates(context: Context, appendIfRunning: Boolean = true) {
        val request = OneTimeWorkRequestBuilder<PendingCreateUploadWorker>()
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        val policy = if (appendIfRunning) {
            ExistingWorkPolicy.APPEND_OR_REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_PENDING_CREATE, policy, request)
    }

    /**
     * Inspects Room for unfinished work and schedules any required workers.
     * Called on app startup and when connectivity returns so interrupted work resumes reliably.
     */
    suspend fun resumePendingWorkIfNeeded(context: Context) {
        val app = context.applicationContext as LandmarksApp
        val visitRepo = app.visitRepository
        val landmarkRepo = app.landmarkRepository

        if (visitRepo.getQueuedVisits().isNotEmpty()) {
            enqueueVisitSubmit(app, appendIfRunning = false)
        }
        if (visitRepo.getSubmittedVisits().isNotEmpty()) {
            enqueueJobPoll(app, delaySeconds = 1L, fromSelfReschedule = false)
        }
        landmarkRepo.resetInterruptedPendingCreates()
        if (landmarkRepo.hasPendingCreates()) {
            enqueuePendingCreates(app, appendIfRunning = false)
        }
    }
}
