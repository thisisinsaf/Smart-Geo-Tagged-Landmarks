// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/LandmarksApp.kt
package com.example.landmarks

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Application class serving as the app's lightweight ServiceLocator entry point
 * and one-time library initialization (osmdroid user-agent & internal tile cache).
 */
class LandmarksApp : Application() {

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
