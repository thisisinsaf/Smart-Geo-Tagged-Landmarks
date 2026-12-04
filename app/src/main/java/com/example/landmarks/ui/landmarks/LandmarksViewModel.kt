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

/**
 * UI state for the Landmarks tab combining Room data with user sort/filter controls.
 */
data class LandmarksUiState(
    val items: List<LandmarkEntity> = emptyList(),
    val totalActiveCount: Int = 0,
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
    private val minScore = MutableStateFlow(0f)
    private val isRefreshing = MutableStateFlow(false)

    private val _events = MutableSharedFlow<LandmarksEvent>()
    val events: SharedFlow<LandmarksEvent> = _events.asSharedFlow()

    val uiState: StateFlow<LandmarksUiState> = combine(
        landmarkRepo.observeActiveLandmarks(),
        sortDescending,
        minScore,
        isRefreshing
    ) { landmarks, descending, minFilter, refreshing ->
        val maxScore = landmarks.maxOfOrNull { it.score }?.toFloat()?.coerceAtLeast(0f) ?: 0f
        val effectiveMin = if (maxScore > 0f) minFilter.coerceIn(0f, maxScore) else 0f

        val filtered = landmarks.filter { it.score >= effectiveMin.toDouble() }
        val sorted = if (descending) {
            filtered.sortedByDescending { it.score }
        } else {
            filtered.sortedBy { it.score }
        }

        LandmarksUiState(
            items = sorted,
            totalActiveCount = landmarks.size,
            maxScoreInData = maxScore,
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
        minScore.value = value.coerceAtLeast(0f)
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
