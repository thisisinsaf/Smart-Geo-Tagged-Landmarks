// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/RemoteDtos.kt
package com.example.landmarks.data.remote

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

/**
 * Error payload returned by PHP endpoints on 400 / 403 / 404 responses, e.g.
 * `{"error": "invalid_or_expired_key"}` or `{"error": "job_not_found"}`.
 */
data class ApiErrorDto(
    @SerializedName(ApiConstants.FIELD_ERROR) val error: String? = null
)

/**
 * Raw DTO for an item returned by `?action=get_landmarks`.
 * Uses [JsonElement] for fields that PHP backends may emit as either numbers, strings, or null
 * so Gson deserialization never crashes on `"score": ""` or `"id": "3"`.
 */
data class LandmarkDto(
    @SerializedName(ApiConstants.FIELD_ID) val id: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_TITLE) val title: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_LAT) val lat: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_LON) val lon: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_IMAGE) val image: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_IS_ACTIVE) val isActive: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_SCORE) val score: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_VISIT_COUNT) val visitCount: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_AVG_DISTANCE) val avgDistance: JsonElement? = null
) {
    fun safeId(): Int? = id.asSafeIntOrNull()
    fun safeTitle(): String = title.asSafeString("Untitled Landmark")
    fun safeLat(): Double = lat.asSafeDouble(0.0)
    fun safeLon(): Double = lon.asSafeDouble(0.0)
    fun safeImagePath(): String = image.asSafeString("")
    fun safeIsActive(): Boolean = isActive.asSafeBoolean(default = true)
    fun safeScore(): Double = score.asSafeDouble(0.0)
    fun safeVisitCount(): Int = visitCount.asSafeInt(0)
    fun safeAvgDistance(): Double = avgDistance.asSafeDouble(0.0)
}

/**
 * JSON request body for `POST ?action=visit_landmark`.
 */
data class VisitRequestDto(
    @SerializedName(ApiConstants.FIELD_LANDMARK_ID) val landmarkId: Int,
    @SerializedName(ApiConstants.FIELD_USER_LAT) val userLat: Double,
    @SerializedName(ApiConstants.FIELD_USER_LON) val userLon: Double
)

/**
 * Immediate response from `POST ?action=visit_landmark`: `{"job_id": 42, "status": "pending"}`.
 */
data class VisitResponseDto(
    @SerializedName(ApiConstants.FIELD_JOB_ID) val jobId: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_STATUS) val status: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_ERROR) val error: JsonElement? = null
) {
    fun safeJobId(): Long? = jobId.asSafeLongOrNull()
    fun safeStatus(): String = status.asSafeString("")
    fun safeError(): String? = error.asSafeStringOrNull()
}

/**
 * Polling response from `GET ?action=get_job_status&job_id=...`.
 * Supports `"pending"`, `"done"` (with distance), and `"failed"` (with error).
 */
data class JobStatusDto(
    @SerializedName(ApiConstants.FIELD_JOB_ID) val jobId: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_STATUS) val status: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_DISTANCE) val distance: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_ERROR) val error: JsonElement? = null
) {
    fun safeJobId(): Long? = jobId.asSafeLongOrNull()
    fun safeStatus(): String = status.asSafeString("").lowercase()
    fun safeDistanceOrNull(): Double? = distance.asSafeDoubleOrNull()
    fun safeError(): String? = error.asSafeStringOrNull()
}

/**
 * Response from `POST ?action=create_landmark`: `{"id": "11"}`.
 */
data class CreateLandmarkResponseDto(
    @SerializedName(ApiConstants.FIELD_ID) val id: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_ERROR) val error: JsonElement? = null
) {
    fun safeId(): Int? = id.asSafeIntOrNull()
    fun safeError(): String? = error.asSafeStringOrNull()
}

/**
 * Generic status response for `delete_landmark` (`{"status":"deleted"}`)
 * and `restore_landmark` (`{"status":"restored"}`).
 */
data class StatusResponseDto(
    @SerializedName(ApiConstants.FIELD_STATUS) val status: JsonElement? = null,
    @SerializedName(ApiConstants.FIELD_ERROR) val error: JsonElement? = null
) {
    fun safeStatus(): String = status.asSafeString("").lowercase()
    fun safeError(): String? = error.asSafeStringOrNull()
}

// --- Defensive JsonElement extraction helpers (tolerate numbers, strings, booleans, or null) ---

private fun JsonElement?.asSafeStringOrNull(): String? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    return asJsonPrimitive.asString?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
}

private fun JsonElement?.asSafeString(default: String): String = asSafeStringOrNull() ?: default

private fun JsonElement?.asSafeIntOrNull(): Int? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val prim = asJsonPrimitive
    return if (prim.isNumber) prim.asInt else prim.asString?.trim()?.toDoubleOrNull()?.toInt()
}

private fun JsonElement?.asSafeInt(default: Int): Int = asSafeIntOrNull() ?: default

private fun JsonElement?.asSafeLongOrNull(): Long? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val prim = asJsonPrimitive
    return if (prim.isNumber) prim.asLong else prim.asString?.trim()?.toDoubleOrNull()?.toLong()
}

private fun JsonElement?.asSafeDoubleOrNull(): Double? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val prim = asJsonPrimitive
    return if (prim.isNumber) prim.asDouble else prim.asString?.trim()?.toDoubleOrNull()
}

private fun JsonElement?.asSafeDouble(default: Double): Double = asSafeDoubleOrNull() ?: default

private fun JsonElement?.asSafeBoolean(default: Boolean): Boolean {
    if (this == null || isJsonNull || !isJsonPrimitive) return default
    val prim = asJsonPrimitive
    return when {
        prim.isBoolean -> prim.asBoolean
        prim.isNumber -> prim.asInt != 0
        prim.isString -> when (prim.asString.trim().lowercase()) {
            "1", "true", "yes" -> true
            "0", "false", "no" -> false
            else -> default
        }
        else -> default
    }
}
