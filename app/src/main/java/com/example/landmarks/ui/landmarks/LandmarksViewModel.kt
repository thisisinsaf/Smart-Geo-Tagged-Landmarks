// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/landmarks/LandmarksViewModel.kt
package com.example.landmarks.ui.landmarks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.data.remote.ApiResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor

/**
 * UI state for the Landmarks tab combining Room data with user sort/filter controls.
 */
data class LandmarksUiState(
    val items: List<LandmarkEntity> = emptyList(),
    val totalActiveCount: Int = 0,
    val minScoreInData: Float = 0f,
    val maxScoreInData: Float = 0f,
    val sortDescending: Boolean = true,
    val minScore: Float = 0f,
    val isRefreshing: Boolean = false
)

/**
 * One-shot events emitted by [LandmarksViewModel] for Snackbar/Dialog feedback.
 */
sealed class LandmarksEvent {
    data class Snackbar(val message: String) : LandmarksEvent()
    data class InvalidKey(val message: String) : LandmarksEvent()
    data class ErrorDialog(val title: String, val message: String) : LandmarksEvent()
}

/**
 * ViewModel for the Landmarks list tab.
 * Observes Room as single source of truth and applies sorting and minimum-score filtering
 * reactively so both online and offline data stay consistent across rotations.
 */
class LandmarksViewModel(application: Application) : AndroidViewModel(application) {

    private val landmarkRepo = (application as LandmarksApp).landmarkRepository

    private val sortDescending = MutableStateFlow(true)
    // Null means unfiltered (shows all scores, including negative values, without clamping to 0).
    private val minScore = MutableStateFlow<Float?>(null)
    private val isRefreshing = MutableStateFlow(false)

    private val _events = MutableSharedFlow<LandmarksEvent>()
    val events: SharedFlow<LandmarksEvent> = _events.asSharedFlow()

    val uiState: StateFlow<LandmarksUiState> = combine(
        landmarkRepo.observeActiveLandmarks(),
        sortDescending,
        minScore,
        isRefreshing
    ) { landmarks, descending, rawFilter, refreshing ->
        val dataMin = if (landmarks.isEmpty()) 0f else floor(landmarks.minOf { it.score }).toFloat()
        val dataMax = if (landmarks.isEmpty()) 0f else ceil(landmarks.maxOf { it.score }).toFloat()

        val isUnfiltered = landmarks.isEmpty() ||
            rawFilter == null ||
            rawFilter <= dataMin ||
            dataMax <= dataMin

        val effectiveMin = if (isUnfiltered) dataMin else rawFilter!!.coerceIn(dataMin, dataMax)

        val filtered = if (isUnfiltered) {
            landmarks
        } else {
            landmarks.filter { it.score >= effectiveMin.toDouble() }
        }
        val sorted = if (descending) {
            filtered.sortedByDescending { it.score }
        } else {
            filtered.sortedBy { it.score }
        }

        LandmarksUiState(
            items = sorted,
            totalActiveCount = landmarks.size,
            minScoreInData = dataMin,
            maxScoreInData = dataMax,
            sortDescending = descending,
            minScore = effectiveMin,
            isRefreshing = refreshing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LandmarksUiState()
    )

    init {
        // Auto-refresh when the screen first opens without popping an error dialog if offline.
        refresh(silentOffline = true)
    }

    fun toggleSortOrder() {
        sortDescending.value = !sortDescending.value
    }

    fun setMinScore(value: Float) {
        val currentState = uiState.value
        minScore.value = if (currentState.totalActiveCount > 0 && value <= currentState.minScoreInData) {
            null
        } else {
            value
        }
    }

    fun refresh(silentOffline: Boolean = false) {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                when (val result = landmarkRepo.refreshLandmarks()) {
                    is ApiResult.Success -> Unit
                    is ApiResult.Error.InvalidKey -> {
                        _events.emit(LandmarksEvent.InvalidKey(result.message))
                    }
                    is ApiResult.Error.NetworkError,
                    is ApiResult.Error.TimeoutError -> {
                        if (!silentOffline) {
                            _events.emit(LandmarksEvent.Snackbar(result.message))
                        }
                    }
                    is ApiResult.Error -> {
                        _events.emit(LandmarksEvent.ErrorDialog("Refresh Failed", result.message))
                    }
                }
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun deleteLandmark(landmark: LandmarkEntity) {
        viewModelScope.launch {
            when (val result = landmarkRepo.deleteLandmark(landmark.id)) {
                is ApiResult.Success -> {
                    _events.emit(LandmarksEvent.Snackbar("Deleted \"${landmark.title}\""))
                }
                is ApiResult.Error.InvalidKey -> {
                    _events.emit(LandmarksEvent.InvalidKey(result.message))
                }
                is ApiResult.Error -> {
                    _events.emit(LandmarksEvent.ErrorDialog("Delete Failed", result.message))
                }
            }
        }
    }
}
