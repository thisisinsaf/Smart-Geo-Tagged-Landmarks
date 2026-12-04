// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/RetrofitProvider.kt
package com.example.landmarks.data.remote

import android.util.Log
import com.example.landmarks.BuildConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Provides the configured OkHttpClient, Gson parser, and Retrofit [ApiService] singleton.
 */
object RetrofitProvider {

    val gson: Gson by lazy {
        GsonBuilder()
            .setLenient()
            .create()
    }

    // Automatically append `?key=<API_KEY>` to every API request so callers cannot omit it.
    private val apiKeyInterceptor = Interceptor { chain ->
        val original = chain.request()
        val originalUrl = original.url
        val updatedUrl = if (originalUrl.queryParameter(ApiConstants.QUERY_KEY) == null) {
            originalUrl.newBuilder()
                .addQueryParameter(ApiConstants.QUERY_KEY, BuildConfig.API_KEY)
                .build()
        } else {
            originalUrl
        }
        val updatedRequest = original.newBuilder()
            .url(updatedUrl)
            .build()
        chain.proceed(updatedRequest)
    }

    private val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        // Add debug-only logging BEFORE apiKeyInterceptor and redact any key query param
        // so the student's API_KEY is never printed to Logcat even in debug builds.
        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor { rawMessage ->
                val sanitized = rawMessage.replace(
                    Regex("([?&]${ApiConstants.QUERY_KEY}=)[^&\\s]+"),
                    "$1REDACTED"
                )
                Log.d("OkHttp", sanitized)
            }.apply {
                level = HttpLoggingInterceptor.Level.BODY
            }
            builder.addInterceptor(logging)
        }

        builder.addInterceptor(apiKeyInterceptor)
        builder.build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConstants.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    val apiService: ApiService by lazy {
        retrofit.create(ApiService::class.java)
    }
}
