// SmartGeoLandmarks/app/src/test/java/com/example/landmarks/data/local/VisitStatusTransitionTest.kt
package com.example.landmarks.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VisitStatusTransitionTest {

    private val converters = Converters()

    @Test
    fun converters_roundTripVisitAndPendingCreateStatuses() {
        for (status in VisitStatus.entries) {
            assertEquals(status, converters.toVisitStatus(converters.fromVisitStatus(status)))
        }
        assertEquals(VisitStatus.FAILED, converters.toVisitStatus("UNKNOWN_STATE"))

        for (status in PendingCreateStatus.entries) {
            assertEquals(
                status,
                converters.toPendingCreateStatus(converters.fromPendingCreateStatus(status))
            )
        }
        assertEquals(PendingCreateStatus.FAILED, converters.toPendingCreateStatus("CORRUPT"))
    }

    @Test
    fun visitLifecycle_queuedToSubmittedToDoneAndRetryReset() {
        val queued = VisitEntity(
            localId = 1L,
            landmarkId = 10,
            landmarkTitle = "Dhaka Gate",
            userLat = 23.78,
            userLon = 90.41
        )
        assertEquals(VisitStatus.QUEUED, queued.status)
        assertNull(queued.jobId)

        val submitted = queued.copy(status = VisitStatus.SUBMITTED, jobId = 42L)
        assertEquals(VisitStatus.SUBMITTED, submitted.status)
        assertEquals(42L, submitted.jobId)

        val done = submitted.copy(status = VisitStatus.DONE, distance = 85.25)
        assertEquals(VisitStatus.DONE, done.status)
        assertEquals(85.25, done.distance!!, 1e-4)

        val failed = submitted.copy(status = VisitStatus.FAILED, errorMessage = "job_not_found", attempts = 3)
        val retried = failed.copy(status = VisitStatus.QUEUED, jobId = null, errorMessage = null, attempts = 0)
        assertEquals(VisitStatus.QUEUED, retried.status)
        assertNull(retried.jobId)
        assertEquals(0, retried.attempts)
    }
}
