// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/util/ColorUtils.kt
package com.example.landmarks.util

import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils as AndroidColorUtils

/**
 * Computes score-based marker colors dynamically from the current dataset's min/max range
 * (never hardcoded because scoring formulas differ per student key).
 */
object ColorUtils {

    // Compile-time ARGB constants avoid calling android.graphics.Color.rgb in <clinit>
    // so normalizeScore can be unit-tested on a plain JVM without Robolectric.
    private const val COLOR_LOW = 0xFFD32F2F.toInt()   // Red (low score)
    private const val COLOR_MID = 0xFFFBC02D.toInt()   // Yellow/Amber (mid score)
    private const val COLOR_HIGH = 0xFF388E3C.toInt()  // Green (high score)

    /**
     * Normalizes [score] into [0f, 1f] using [minScore] and [maxScore].
     * Returns 0.5f when [maxScore] <= [minScore] to avoid division by zero.
     */
    fun normalizeScore(score: Double, minScore: Double, maxScore: Double): Float {
        val span = maxScore - minScore
        if (span <= 0.0 || span.isNaN()) {
            return 0.5f
        }
        return ((score - minScore) / span).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Interpolates Red -> Yellow -> Green for a landmark's [score] within [minScore]..[maxScore].
     */
    @ColorInt
    fun scoreToColor(score: Double, minScore: Double, maxScore: Double): Int {
        val t = normalizeScore(score, minScore, maxScore)
        return if (t < 0.5f) {
            AndroidColorUtils.blendARGB(COLOR_LOW, COLOR_MID, t * 2f)
        } else {
            AndroidColorUtils.blendARGB(COLOR_MID, COLOR_HIGH, (t - 0.5f) * 2f)
        }
    }
}
