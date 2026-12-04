// SmartGeoLandmarks/app/src/test/java/com/example/landmarks/data/remote/RemoteDtosTest.kt
package com.example.landmarks.data.remote

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDtosTest {

    private val gson = Gson()

    @Test
    fun landmarkDto_toleratesStringNumbersAndNulls() {
        val json = """
            {
              "id": "17",
              "title": "Saint Martin's Island",
              "lat": "20.6237",
              "lon": "92.3234",
              "image": "uploads/sm.jpg",
              "is_active": "1",
              "visit_count": "8",
              "avg_distance": "1906453.4",
              "score": "-158775.12"
            }
        """.trimIndent()

        val dto = gson.fromJson(json, LandmarkDto::class.java)
        assertEquals(17, dto.safeId())
        assertEquals("Saint Martin's Island", dto.safeTitle())
        assertEquals(20.6237, dto.safeLat(), 1e-6)
        assertEquals(92.3234, dto.safeLon(), 1e-6)
        assertEquals("uploads/sm.jpg", dto.safeImagePath())
        assertTrue(dto.safeIsActive())
        assertEquals(8, dto.safeVisitCount())
        assertEquals(1906453.4, dto.safeAvgDistance(), 1e-3)
        assertEquals(-158775.12, dto.safeScore(), 1e-3)
    }

    @Test
    fun landmarkDto_nullAndEmptyFields_useSafeDefaults() {
        val json = """{"id": 5, "title": null, "score": "", "is_active": 0, "visit_count": null}"""
        val dto = gson.fromJson(json, LandmarkDto::class.java)

        assertEquals(5, dto.safeId())
        assertEquals("Untitled Landmark", dto.safeTitle())
        assertEquals(0.0, dto.safeScore(), 1e-6)
        assertFalse(dto.safeIsActive())
        assertEquals(0, dto.safeVisitCount())
    }

    @Test
    fun createAndJobStatusDtos_parseStringIdsAndStatuses() {
        val createDto = gson.fromJson("""{"id": "11"}""", CreateLandmarkResponseDto::class.java)
        assertEquals(11, createDto.safeId())
        assertNull(createDto.safeError())

        val doneJob = gson.fromJson(
            """{"job_id": "42", "status": "done", "distance": "123.45"}""",
            JobStatusDto::class.java
        )
        assertEquals(42L, doneJob.safeJobId())
        assertEquals("done", doneJob.safeStatus())
        assertEquals(123.45, doneJob.safeDistanceOrNull()!!, 1e-4)

        val failedJob = gson.fromJson(
            """{"job_id": 42, "status": "failed", "error": "landmark_not_found"}""",
            JobStatusDto::class.java
        )
        assertEquals("failed", failedJob.safeStatus())
        assertEquals("landmark_not_found", failedJob.safeError())
    }
}
