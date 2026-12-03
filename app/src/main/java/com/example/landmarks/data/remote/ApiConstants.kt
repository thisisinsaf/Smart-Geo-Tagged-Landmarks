// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/ApiConstants.kt
package com.example.landmarks.data.remote

/**
 * Single source of truth for all REST API endpoints, query parameters, JSON keys,
 * multipart field names, form-urlencoded field names, status values, and error codes.
 * Keeping them in one file allows instant adjustments after verifying against Postman.
 */
object ApiConstants {
    // Base directory URL (must end with '/') so Retrofit resolves relative endpoints and image paths cleanly.
    const val BASE_URL = "https://labs.anontech.info/cse489/exm3/"
    const val API_PHP = "api.php"

    // Common query parameter keys
    const val QUERY_ACTION = "action"
    const val QUERY_KEY = "key"
    const val QUERY_JOB_ID = "job_id"

    // API action values
    const val ACTION_GET_LANDMARKS = "get_landmarks"
    const val ACTION_VISIT_LANDMARK = "visit_landmark"
    const val ACTION_GET_JOB_STATUS = "get_job_status"
    const val ACTION_CREATE_LANDMARK = "create_landmark"
    const val ACTION_DELETE_LANDMARK = "delete_landmark"
    const val ACTION_RESTORE_LANDMARK = "restore_landmark"

    // Landmark JSON field names (GET get_landmarks)
    const val FIELD_ID = "id"
    const val FIELD_TITLE = "title"
    const val FIELD_LAT = "lat"
    const val FIELD_LON = "lon"
    const val FIELD_IMAGE = "image"
    const val FIELD_IS_ACTIVE = "is_active"
    const val FIELD_SCORE = "score"
    const val FIELD_VISIT_COUNT = "visit_count"
    const val FIELD_AVG_DISTANCE = "avg_distance"

    // Visit / Job Status JSON field names
    const val FIELD_LANDMARK_ID = "landmark_id"
    const val FIELD_USER_LAT = "user_lat"
    const val FIELD_USER_LON = "user_lon"
    const val FIELD_JOB_ID = "job_id"
    const val FIELD_STATUS = "status"
    const val FIELD_DISTANCE = "distance"
    const val FIELD_ERROR = "error"

    // Multipart form-data part names (POST create_landmark)
    const val PART_TITLE = "title"
    const val PART_LAT = "lat"
    const val PART_LON = "lon"
    const val PART_IMAGE = "image"

    // Form-urlencoded field names (POST delete_landmark / restore_landmark)
    const val FORM_ID = "id"

    // Known server status strings
    const val STATUS_PENDING = "pending"
    const val STATUS_DONE = "done"
    const val STATUS_FAILED = "failed"
    const val STATUS_DELETED = "deleted"
    const val STATUS_RESTORED = "restored"

    // Known server error codes
    const val ERROR_INVALID_OR_EXPIRED_KEY = "invalid_or_expired_key"
    const val ERROR_JOB_NOT_FOUND = "job_not_found"

    // Server upload limit: 2 MB max for create_landmark image file
    const val MAX_IMAGE_UPLOAD_BYTES = 2 * 1024 * 1024L
}
