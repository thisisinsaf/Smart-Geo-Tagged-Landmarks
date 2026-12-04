// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/work/PendingCreateUploadWorker.kt
package com.example.landmarks.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.PendingCreateStatus
import com.example.landmarks.data.remote.ApiResult
import java.io.File

/**
 * Uploads offline-created landmarks stored in `pending_creates` via multipart/form-data
 * once internet connectivity returns.
 */
class PendingCreateUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LandmarksApp
        val landmarkRepo = app.landmarkRepository

        // Recover any row left in UPLOADING if the OS terminated a previous worker mid-request.
        landmarkRepo.resetInterruptedPendingCreates()

        val queued = landmarkRepo.getQueuedPendingCreates()
        if (queued.isEmpty()) {
            return Result.success()
        }

        var needsRetry = false

        for (item in queued) {
            val imageFile = File(item.localImageUri)
            if (!imageFile.exists()) {
                landmarkRepo.updatePendingCreateStatus(
                    item.localId,
                    PendingCreateStatus.FAILED,
                    "Cached image file was removed before upload."
                )
                continue
            }

            landmarkRepo.updatePendingCreateStatus(item.localId, PendingCreateStatus.UPLOADING)

            when (val result = landmarkRepo.createLandmark(
                title = item.title,
                lat = item.lat,
                lon = item.lon,
                imageFile = imageFile
            )) {
                is ApiResult.Success -> {
                    landmarkRepo.deletePendingCreate(item.localId)
                    runCatching { imageFile.delete() }
                }
                is ApiResult.Error.InvalidKey -> {
                    landmarkRepo.updatePendingCreateStatus(
                        item.localId,
                        PendingCreateStatus.FAILED,
                        result.message
                    )
                    return Result.failure()
                }
                is ApiResult.Error.NetworkError,
                is ApiResult.Error.TimeoutError -> {
                    landmarkRepo.requeuePendingCreate(item.localId)
                    needsRetry = true
                }
                is ApiResult.Error.HttpError -> {
                    if (result.httpCode >= 500) {
                        landmarkRepo.requeuePendingCreate(item.localId)
                        needsRetry = true
                    } else {
                        landmarkRepo.updatePendingCreateStatus(
                            item.localId,
                            PendingCreateStatus.FAILED,
                            result.message
                        )
                    }
                }
                is ApiResult.Error -> {
                    landmarkRepo.updatePendingCreateStatus(
                        item.localId,
                        PendingCreateStatus.FAILED,
                        result.message
                    )
                }
            }
        }

        return if (needsRetry) Result.retry() else Result.success()
    }
}
