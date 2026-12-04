// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/activity/ActivityViewModel.kt
package com.example.landmarks.ui.activity

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.VisitEntity
import com.example.landmarks.work.WorkScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for the Activity tab.
 * Observes Room's visits table live (newest first) and supports retrying failed visits.
 */
class ActivityViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LandmarksApp
    private val visitRepo = app.visitRepository

    val visits: StateFlow<List<VisitEntity>> = visitRepo.observeAllVisits()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun retryVisit(visit: VisitEntity) {
        viewModelScope.launch {
            visitRepo.requeueFailedVisit(visit.localId)
            WorkScheduler.enqueueVisitSubmit(app)
        }
    }
}
