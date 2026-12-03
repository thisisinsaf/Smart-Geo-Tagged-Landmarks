// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/remote/RetrofitProvider.kt
package com.example.landmarks.data.remote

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
            .addInterceptor(apiKeyInterceptor)

        // Restrict HTTP body logging to debug builds so tokens/payloads never log in release builds.
        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
            }
            builder.addInterceptor(logging)
        }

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
