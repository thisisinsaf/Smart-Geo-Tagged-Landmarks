// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/ApiResult.kt
package com.example.landmarks.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Sealed wrapper around every remote API response so raw Retrofit/OkHttp/JSON exceptions
 * never leak into repositories, workers, or UI layers.
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()

    sealed class Error(
        open val message: String,
        open val errorCode: String? = null,
        open val httpCode: Int? = null
    ) : ApiResult<Nothing>() {

        data class InvalidKey(
            override val message: String = "Invalid or expired API key (HTTP 403). Update API_KEY in local.properties.",
            override val errorCode: String? = ApiConstants.ERROR_INVALID_OR_EXPIRED_KEY
        ) : Error(message, errorCode, 403)

        data class NotFound(
            override val message: String,
            override val errorCode: String? = null
        ) : Error(message, errorCode, 404)

        data class HttpError(
            override val httpCode: Int,
            override val message: String,
            override val errorCode: String? = null
        ) : Error(message, errorCode, httpCode)

        data class NetworkError(
            override val message: String = "No internet connection or server unreachable."
        ) : Error(message)

        data class TimeoutError(
            override val message: String = "Connection timed out. Please try again."
        ) : Error(message)

        data class ParseError(
            override val message: String = "Unexpected response format from server."
        ) : Error(message)

        data class UnknownError(
            override val message: String = "An unexpected error occurred."
        ) : Error(message)
    }
}

/**
 * Executes a Retrofit suspend call safely, mapping HTTP error bodies and network/JSON
 * exceptions into typed [ApiResult.Error] values.
 */
suspend inline fun <T> safeApiCall(
    gson: Gson = RetrofitProvider.gson,
    crossinline call: suspend () -> Response<T>
): ApiResult<T> {
    return try {
        val response = call()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                ApiResult.Success(body)
            } else {
                ApiResult.Error.ParseError("Server returned an empty response body.")
            }
        } else {
            val rawError = response.errorBody()?.string()
            val errorCode = parseErrorCode(rawError, gson)
            val httpCode = response.code()

            when {
                httpCode == 403 || errorCode == ApiConstants.ERROR_INVALID_OR_EXPIRED_KEY -> {
                    ApiResult.Error.InvalidKey(
                        errorCode = errorCode ?: ApiConstants.ERROR_INVALID_OR_EXPIRED_KEY
                    )
                }
                httpCode == 404 -> {
                    ApiResult.Error.NotFound(
                        message = errorCode ?: "Requested resource was not found (HTTP 404).",
                        errorCode = errorCode
                    )
                }
                httpCode in 500..599 -> {
                    ApiResult.Error.HttpError(
                        httpCode = httpCode,
                        message = "Server error ($httpCode). Please try again later.",
                        errorCode = errorCode
                    )
                }
                else -> {
                    ApiResult.Error.HttpError(
                        httpCode = httpCode,
                        message = errorCode ?: "Request failed with HTTP $httpCode.",
                        errorCode = errorCode
                    )
                }
            }
        }
    } catch (ce: CancellationException) {
        // Always rethrow coroutine cancellation so structured concurrency is preserved.
        throw ce
    } catch (_: SocketTimeoutException) {
        ApiResult.Error.TimeoutError()
    } catch (_: IOException) {
        ApiResult.Error.NetworkError()
    } catch (_: JsonParseException) {
        ApiResult.Error.ParseError()
    } catch (_: MalformedJsonException) {
        ApiResult.Error.ParseError()
    } catch (e: Exception) {
        ApiResult.Error.UnknownError(e.localizedMessage ?: "An unexpected error occurred.")
    }
}

/**
 * Best-effort extraction of `{"error": "..."}` from non-2xx responses without throwing.
 */
@PublishedApi
internal fun parseErrorCode(rawError: String?, gson: Gson): String? {
    if (rawError.isNullOrBlank()) return null
    return try {
        gson.fromJson(rawError, ApiErrorDto::class.java)?.error?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}
