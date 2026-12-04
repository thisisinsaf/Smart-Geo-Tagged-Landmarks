// SmartGeoLandmarks/app/src/test/java/com/example/landmarks/util/ColorUtilsTest.kt
package com.example.landmarks.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ColorUtilsTest {

    @Test
    fun normalizeScore_positiveRange_mapsEndpointsAndMidpoint() {
        assertEquals(0f, ColorUtils.normalizeScore(10.0, 10.0, 50.0), 1e-5f)
        assertEquals(0.5f, ColorUtils.normalizeScore(30.0, 10.0, 50.0), 1e-5f)
        assertEquals(1f, ColorUtils.normalizeScore(50.0, 10.0, 50.0), 1e-5f)
    }

    @Test
    fun normalizeScore_negativeRange_mapsCorrectly() {
        val min = -1_000_000.0
        val max = 0.0
        assertEquals(0f, ColorUtils.normalizeScore(min, min, max), 1e-5f)
        assertEquals(0.5f, ColorUtils.normalizeScore(-500_000.0, min, max), 1e-5f)
        assertEquals(1f, ColorUtils.normalizeScore(0.0, min, max), 1e-5f)
    }

    @Test
    fun normalizeScore_minEqualsMax_returnsMidpointWithoutDivideByZero() {
        assertEquals(0.5f, ColorUtils.normalizeScore(42.0, 42.0, 42.0), 1e-5f)
        assertEquals(0.5f, ColorUtils.normalizeScore(0.0, 0.0, 0.0), 1e-5f)
    }

    @Test
    fun normalizeScore_outOfBoundsAndNaN_clampedSafely() {
        assertEquals(0f, ColorUtils.normalizeScore(-10.0, 0.0, 100.0), 1e-5f)
        assertEquals(1f, ColorUtils.normalizeScore(250.0, 0.0, 100.0), 1e-5f)
        assertEquals(0.5f, ColorUtils.normalizeScore(10.0, Double.NaN, 100.0), 1e-5f)
    }
}
