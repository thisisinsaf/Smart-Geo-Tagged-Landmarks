// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/common/VisitActionViewModel.kt
package com.example.landmarks.ui.common

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.data.local.VisitStatus
import com.example.landmarks.util.LocationHelper
import com.example.landmarks.util.LocationResult
import com.example.landmarks.work.WorkScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Activity-scoped events for the Visit workflow so dialogs and Snackbars are shown once
 * by MainActivity even if the user switches tabs while waiting for background completion.
 */
sealed class VisitUiEvent {
    data class Queued(val landmarkTitle: String) : VisitUiEvent()
    data class Completed(val landmarkTitle: String, val distanceMeters: Double) : VisitUiEvent()
    data class Failed(val landmarkTitle: String, val reason: String) : VisitUiEvent()
    data object GpsDisabled : VisitUiEvent()
    data class LocationUnavailable(val message: String) : VisitUiEvent()
}

/**
 * Shared Activity-scoped ViewModel coordinating GPS acquisition, immediate Room insertion
 * of [VisitStatus.QUEUED] visits, and live observation of visit completions/failures.
 */
class VisitActionViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LandmarksApp
    private val visitRepo = app.visitRepository
    private val locationHelper = LocationHelper(application)

    private val _locatingLandmarkId = MutableStateFlow<Int?>(null)
    val locatingLandmarkId: StateFlow<Int?> = _locatingLandmarkId.asStateFlow()

    // Landmark IDs currently waiting in QUEUED or SUBMITTED state so both Map and List show "Pending...".
    val pendingVisitLandmarkIds: StateFlow<Set<Int>> = visitRepo.observeAllVisits()
        .map { visits ->
            visits.filter { it.status == VisitStatus.QUEUED || it.status == VisitStatus.SUBMITTED }
                .mapTo(HashSet()) { it.landmarkId }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet()
        )

    private val _events = MutableSharedFlow<VisitUiEvent>()
    val events: SharedFlow<VisitUiEvent> = _events.asSharedFlow()

    // Track visit IDs already resolved before this session so old history does not re-trigger alerts.
    private var initializedTerminalIds = false
    private val notifiedTerminalIds = HashSet<Long>()

    init {
        viewModelScope.launch {
            visitRepo.observeAllVisits().collect { visits ->
                val terminalVisits = visits.filter {
                    it.status == VisitStatus.DONE || it.status == VisitStatus.FAILED
                }
                if (!initializedTerminalIds) {
                    terminalVisits.forEach { notifiedTerminalIds.add(it.localId) }
                    initializedTerminalIds = true
                    return@collect
                }

                // If the user manually retries a failed visit, clear its prior terminal mark
                // so the new DONE/FAILED result will trigger a Snackbar or dialog again.
                visits.filter {
                    it.status == VisitStatus.QUEUED || it.status == VisitStatus.SUBMITTED
                }.forEach { notifiedTerminalIds.remove(it.localId) }

                for (visit in terminalVisits) {
                    if (notifiedTerminalIds.add(visit.localId)) {
                        when (visit.status) {
                            VisitStatus.DONE -> {
                                _events.emit(
                                    VisitUiEvent.Completed(
                                        landmarkTitle = visit.landmarkTitle,
                                        distanceMeters = visit.distance ?: 0.0
                                    )
                                )
                            }
                            VisitStatus.FAILED -> {
                                _events.emit(
                                    VisitUiEvent.Failed(
                                        landmarkTitle = visit.landmarkTitle,
                                        reason = visit.errorMessage ?: "Visit failed."
                                    )
                                )
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    fun requestVisit(landmark: LandmarkEntity) {
        if (_locatingLandmarkId.value != null) return

        viewModelScope.launch {
            _locatingLandmarkId.value = landmark.id
            try {
                when (val loc = locationHelper.fetchCurrentLocation()) {
                    is LocationResult.Success -> {
                        visitRepo.enqueueVisit(
                            landmarkId = landmark.id,
                            landmarkTitle = landmark.title,
                            userLat = loc.lat,
                            userLon = loc.lon
                        )
                        WorkScheduler.enqueueVisitSubmit(app)
                        _events.emit(VisitUiEvent.Queued(landmark.title))
                    }
                    is LocationResult.PermissionDenied -> {
                        // Permission prompt is normally handled beforehand by VisitFlowCoordinator.
                        _events.emit(
                            VisitUiEvent.LocationUnavailable(
                                "Location permission is required to record a visit."
                            )
                        )
                    }
                    is LocationResult.GpsDisabled -> {
                        _events.emit(VisitUiEvent.GpsDisabled)
                    }
                    is LocationResult.Unavailable -> {
                        _events.emit(VisitUiEvent.LocationUnavailable(loc.message))
                    }
                }
            } finally {
                _locatingLandmarkId.value = null
            }
        }
    }
}
