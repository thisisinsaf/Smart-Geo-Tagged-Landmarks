// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/LandmarksApp.kt
package com.example.landmarks

import android.app.Application
import com.example.landmarks.data.local.AppDatabase
import com.example.landmarks.data.remote.RetrofitProvider
import com.example.landmarks.data.repository.LandmarkRepository
import com.example.landmarks.data.repository.VisitRepository
import com.example.landmarks.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Application class acting as the manual ServiceLocator (no Hilt), one-time osmdroid
 * initializer, and startup WorkManager resume trigger for unfinished Room jobs.
 */
class LandmarksApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

        val osmdroidPrefs = getSharedPreferences("osmdroid_prefs", MODE_PRIVATE)
        val osmUserAgent = "SmartGeoLandmarks/${BuildConfig.VERSION_NAME} (CSE489 lab)"
        val baseDir = File(cacheDir, "osmdroid")
        // Fresh folder name so tiles cached under older (blocked) agents are never read again.
        val tilesDir = File(baseDir, "tiles_v4")
        val legacyFilesDir = File(filesDir, "osmdroid")

        // Wipe every cached tile whenever the User-Agent changes: OSM's "403 Access blocked" PNG is
        // cached like a normal tile, so it keeps showing until the cache is deleted.
        if (osmdroidPrefs.getString("osm_cache_user_agent", null) != osmUserAgent) {
            baseDir.deleteRecursively()
            legacyFilesDir.deleteRecursively()
            osmdroidPrefs.edit().putString("osm_cache_user_agent", osmUserAgent).apply()
        }
        tilesDir.mkdirs()

        // Load osmdroid defaults first, then override with a unique non-generic User-Agent
        // and persist back to prefs so subsequent osmdroid loads never revert to com.example.landmarks.
        Configuration.getInstance().apply {
            load(this@LandmarksApp, osmdroidPrefs)
            // Unique, descriptive agent required by the OSM Tile Usage Policy (never com.example.*).
            userAgentValue = osmUserAgent
            osmdroidBasePath = baseDir
            osmdroidTileCache = tilesDir
            save(this@LandmarksApp, osmdroidPrefs)
        }

        // Re-schedule WorkManager if any QUEUED/SUBMITTED visits or offline creates survived process death/reboot.
        appScope.launch {
            WorkScheduler.resumePendingWorkIfNeeded(this@LandmarksApp)
        }
    }
}
