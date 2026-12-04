// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/map/MapViewModel.kt
package com.example.landmarks.ui.map

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.LandmarkEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Immutable UI state for the Map tab.
 */
data class MapUiState(
    val landmarks: List<LandmarkEntity> = emptyList(),
    val minScore: Double = 0.0,
    val maxScore: Double = 0.0,
    val selectedLandmark: LandmarkEntity? = null
)

/**
 * ViewModel for the Map tab.
 * Observes active landmarks from Room and keeps selected marker ID and map viewport across rotation.
 */
class MapViewModel(application: Application) : AndroidViewModel(application) {

    private val landmarkRepo = (application as LandmarksApp).landmarkRepository

    private val selectedLandmarkId = MutableStateFlow<Int?>(null)

    // Preserve map camera across configuration changes; default centered on Bangladesh.
    var savedCenterLat: Double = DEFAULT_LAT
    var savedCenterLon: Double = DEFAULT_LON
    var savedZoom: Double = DEFAULT_ZOOM

    val uiState: StateFlow<MapUiState> = combine(
        landmarkRepo.observeActiveLandmarks(),
        selectedLandmarkId
    ) { landmarks, selectedId ->
        val minScore = landmarks.minOfOrNull { it.score } ?: 0.0
        val maxScore = landmarks.maxOfOrNull { it.score } ?: 0.0
        // Id-based lookup ensures deleted landmarks cleanly clear the detail card without crashing.
        val selected = selectedId?.let { id -> landmarks.firstOrNull { it.id == id } }

        MapUiState(
            landmarks = landmarks,
            minScore = minScore,
            maxScore = maxScore,
            selectedLandmark = selected
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MapUiState()
    )

    fun selectLandmark(id: Int?) {
        selectedLandmarkId.value = id
    }

    fun updateViewport(lat: Double, lon: Double, zoom: Double) {
        savedCenterLat = lat
        savedCenterLon = lon
        savedZoom = zoom
    }

    companion object {
        const val DEFAULT_LAT = 23.685
        const val DEFAULT_LON = 90.356
        const val DEFAULT_ZOOM = 7.0
    }
}
