// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/util/MapTileSources.kt
package com.example.landmarks.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.MapTileIndex
import java.net.HttpURLConnection
import java.net.URL

/**
 * Selects a working HTTPS map tile source for osmdroid by probing two distinct tile
 * coordinates with the exact [HttpURLConnection] stack and User-Agent used by osmdroid.
 * Comparing two distinct locations catches servers that return HTTP 200 with a static
 * "403 Access blocked" placeholder image.
 */
object MapTileSources {

    private const val TAG = "MapTileSources"
    private const val PREFS_NAME = "osmdroid_prefs"
    private const val KEY_LAST_WORKING_SOURCE = "last_working_tile_source"
    private const val PROBE_TIMEOUT_MS = 3_000

    // OSM's standard style served from the main host only. osmdroid's built-in MAPNIK uses the
    // deprecated a/b/c.tile.openstreetmap.org subdomains, which OSM answers with the "403 Access
    // blocked" tile. A new source name also gives a fresh cache key, so old blocked tiles are ignored.
    private val osmStandardTileSource: ITileSource by lazy {
        XYTileSource(
            "OSMStandard",
            0,
            19,
            256,
            ".png",
            arrayOf("https://tile.openstreetmap.org/"),
            "© OpenStreetMap contributors"
        )
    }

    private val osmFranceTileSource: ITileSource by lazy {
        XYTileSource(
            "OSMFrance",
            0,
            19,
            256,
            ".png",
            arrayOf(
                "https://a.tile.openstreetmap.fr/osmfr/",
                "https://b.tile.openstreetmap.fr/osmfr/",
                "https://c.tile.openstreetmap.fr/osmfr/"
            ),
            "© OpenStreetMap France | © OpenStreetMap contributors"
        )
    }

    private val osmDeTileSource: ITileSource by lazy {
        XYTileSource(
            "OSMDE",
            0,
            19,
            256,
            ".png",
            arrayOf("https://tile.openstreetmap.de/"),
            "© OpenStreetMap contributors"
        )
    }

    // ArcGIS World Street Map uses Z/Y/X tile ordering instead of Z/X/Y.
    private val arcGisStreetTileSource: ITileSource by lazy {
        object : OnlineTileSourceBase(
            "ArcGISWorldStreet",
            0,
            19,
            256,
            "",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
            "© Esri, OpenStreetMap contributors"
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                return buildString {
                    append(baseUrl)
                    append(MapTileIndex.getZoom(pMapTileIndex))
                    append('/')
                    append(MapTileIndex.getY(pMapTileIndex))
                    append('/')
                    append(MapTileIndex.getX(pMapTileIndex))
                }
            }
        }
    }

    @Volatile
    private var cachedWorkingSource: ITileSource? = null

    private data class Candidate(
        val tileSource: ITileSource,
        val probeUrlA: String,
        val probeUrlB: String
    )

    // Probe two distinct regions (Dhaka 7/96/55 and Europe 7/64/42) to reject static block PNGs.
    private val candidates: List<Candidate> by lazy {
        listOf(
            Candidate(
                tileSource = osmStandardTileSource,
                probeUrlA = "https://tile.openstreetmap.org/7/96/55.png",
                probeUrlB = "https://tile.openstreetmap.org/7/64/42.png"
            ),
            Candidate(
                tileSource = osmFranceTileSource,
                probeUrlA = "https://a.tile.openstreetmap.fr/osmfr/7/96/55.png",
                probeUrlB = "https://a.tile.openstreetmap.fr/osmfr/7/64/42.png"
            ),
            Candidate(
                tileSource = osmDeTileSource,
                probeUrlA = "https://tile.openstreetmap.de/7/96/55.png",
                probeUrlB = "https://tile.openstreetmap.de/7/64/42.png"
            ),
            Candidate(
                tileSource = arcGisStreetTileSource,
                probeUrlA = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/7/55/96",
                probeUrlB = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/7/42/64"
            ),
            Candidate(
                tileSource = TileSourceFactory.OpenTopo,
                probeUrlA = "https://a.tile.opentopomap.org/7/96/55.png",
                probeUrlB = "https://a.tile.opentopomap.org/7/64/42.png"
            )
        )
    }

    data class ResolutionResult(
        val tileSource: ITileSource,
        val verifiedOnline: Boolean
    )

    /**
     * Returns the already-verified session tile source, or probes candidates in order on IO.
     * When offline, returns the last verified source from SharedPreferences (or ArcGIS street map)
     * so cached tiles remain visible.
     */
    suspend fun resolveWorkingTileSource(context: Context): ResolutionResult {
        cachedWorkingSource?.let {
            return ResolutionResult(tileSource = it, verifiedOnline = true)
        }

        val appContext = context.applicationContext
        val userAgent = Configuration.getInstance().userAgentValue ?: appContext.packageName

        return withContext(Dispatchers.IO) {
            for (candidate in candidates) {
                if (probeCandidate(candidate, userAgent)) {
                    cachedWorkingSource = candidate.tileSource
                    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_WORKING_SOURCE, candidate.tileSource.name())
                        .apply()
                    Log.i(TAG, "Verified tile source: ${candidate.tileSource.name()}")
                    return@withContext ResolutionResult(
                        tileSource = candidate.tileSource,
                        verifiedOnline = true
                    )
                }
            }

            val savedName = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_WORKING_SOURCE, null)
            val fallback = candidates.firstOrNull { it.tileSource.name() == savedName }?.tileSource
                ?: arcGisStreetTileSource
            Log.w(TAG, "All tile probes failed (likely offline); using ${fallback.name()}")
            ResolutionResult(tileSource = fallback, verifiedOnline = false)
        }
    }

    private fun probeCandidate(candidate: Candidate, userAgent: String): Boolean {
        // Probe the exact URLs osmdroid will request for this source (host/subdomain included),
        // so a host that is blocked only for osmdroid's URLs cannot slip through.
        val source = candidate.tileSource as? OnlineTileSourceBase
        val urlA = source?.getTileURLString(MapTileIndex.getTileIndex(7, 96, 55)) ?: candidate.probeUrlA
        val urlB = source?.getTileURLString(MapTileIndex.getTileIndex(7, 64, 42)) ?: candidate.probeUrlB
        val bytesA = fetchTileBytes(urlA, userAgent) ?: return false
        val bytesB = fetchTileBytes(urlB, userAgent) ?: return false
        if (bytesA.contentEquals(bytesB)) {
            Log.w(TAG, "Rejected ${candidate.tileSource.name()}: identical placeholder tile returned for distinct coordinates")
            return false
        }
        return true
    }

    private fun fetchTileBytes(urlString: String, userAgent: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
            }
            val code = conn.responseCode
            val contentType = conn.contentType.orEmpty()
            if (code != HttpURLConnection.HTTP_OK || !contentType.startsWith("image/")) {
                Log.w(TAG, "Probe rejected for $urlString -> HTTP $code ($contentType)")
                return null
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) null else bytes
        } catch (e: Exception) {
            Log.w(TAG, "Probe failed for $urlString: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }
}
