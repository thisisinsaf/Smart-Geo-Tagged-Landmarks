// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/ApiService.kt
package com.example.landmarks.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

/**
 * Retrofit interface covering all 6 faculty REST API endpoints.
 * The `key` query parameter is injected automatically on every request by [RetrofitProvider].
 */
interface ApiService {

    @GET(ApiConstants.API_PHP)
    suspend fun getLandmarks(
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_GET_LANDMARKS
    ): Response<List<LandmarkDto>>

    @POST(ApiConstants.API_PHP)
    suspend fun visitLandmark(
        @Body request: VisitRequestDto,
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_VISIT_LANDMARK
    ): Response<VisitResponseDto>

    @GET(ApiConstants.API_PHP)
    suspend fun getJobStatus(
        @Query(ApiConstants.QUERY_JOB_ID) jobId: Long,
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_GET_JOB_STATUS
    ): Response<JobStatusDto>

    // Uses RequestBody instead of String for text parts because GsonConverterFactory wraps String @Parts in extra quotes.
    @Multipart
    @POST(ApiConstants.API_PHP)
    suspend fun createLandmark(
        @Part(ApiConstants.PART_TITLE) title: RequestBody,
        @Part(ApiConstants.PART_LAT) lat: RequestBody,
        @Part(ApiConstants.PART_LON) lon: RequestBody,
        @Part image: MultipartBody.Part?,
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_CREATE_LANDMARK
    ): Response<CreateLandmarkResponseDto>

    @FormUrlEncoded
    @POST(ApiConstants.API_PHP)
    suspend fun deleteLandmark(
        @Field(ApiConstants.FORM_ID) id: Int,
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_DELETE_LANDMARK
    ): Response<StatusResponseDto>

    @FormUrlEncoded
    @POST(ApiConstants.API_PHP)
    suspend fun restoreLandmark(
        @Field(ApiConstants.FORM_ID) id: Int,
        @Query(ApiConstants.QUERY_ACTION) action: String = ApiConstants.ACTION_RESTORE_LANDMARK
    ): Response<StatusResponseDto>
}
