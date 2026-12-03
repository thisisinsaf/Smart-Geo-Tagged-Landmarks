// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/util/UrlUtils.kt
package com.example.landmarks.util

import com.example.landmarks.data.remote.ApiConstants

/**
 * Helper for resolving relative image paths returned by the backend into full HTTPS URLs.
 */
object UrlUtils {

    /**
     * Converts a server-provided image field (e.g. `uploads/123.jpg`, `/uploads/123.jpg`,
     * or an already-absolute URL) into a valid HTTPS URL, or returns null if empty.
     */
    fun resolveImageUrl(rawPath: String?): String? {
        val cleaned = rawPath?.trim()?.replace("\\/", "/") ?: return null
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) {
            return null
        }
        if (cleaned.startsWith("https://", ignoreCase = true)) {
            return cleaned
        }
        if (cleaned.startsWith("http://", ignoreCase = true)) {
            // Upgrade cleartext URLs to HTTPS to comply with usesCleartextTraffic="false".
            return "https://" + cleaned.removePrefix("http://")
        }
        val relative = cleaned.trimStart('/')
        return ApiConstants.BASE_URL + relative
    }
}
