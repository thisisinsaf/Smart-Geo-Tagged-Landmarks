// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/LandmarksApp.kt
package com.example.landmarks

import android.app.Application
import com.example.landmarks.data.local.AppDatabase
import com.example.landmarks.data.remote.RetrofitProvider
import com.example.landmarks.data.repository.LandmarkRepository
import com.example.landmarks.data.repository.VisitRepository
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Application class acting as the manual ServiceLocator (no Hilt) and one-time initializer
 * for osmdroid configuration.
 */
class LandmarksApp : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val landmarkRepository: LandmarkRepository by lazy {
        LandmarkRepository(
            apiService = RetrofitProvider.apiService,
            landmarkDao = database.landmarkDao(),
            pendingCreateDao = database.pendingCreateDao()
        )
    }

    val visitRepository: VisitRepository by lazy {
        VisitRepository(
            apiService = RetrofitProvider.apiService,
            visitDao = database.visitDao()
        )
    }

    override fun onCreate() {
        super.onCreate()

        // Configure osmdroid using app-private cache directories so no external storage permission is needed.
        // Setting a non-empty userAgentValue is required by OpenStreetMap tile servers to avoid HTTP 403 blocks.
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
    }
}
