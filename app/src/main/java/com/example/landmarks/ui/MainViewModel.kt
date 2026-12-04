// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/MainViewModel.kt
package com.example.landmarks.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.BuildConfig
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.remote.ApiResult
import com.example.landmarks.util.ConnectivityObserver
import com.example.landmarks.work.WorkScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One-shot UI events emitted by [MainViewModel] so dialogs are not re-triggered on rotation.
 */
sealed class MainUiEvent {
    data class InvalidKey(val message: String) : MainUiEvent()
    data class ErrorMessage(val title: String, val message: String) : MainUiEvent()
}

/**
 * Activity-scoped ViewModel holding live connectivity state, pending background visit count,
 * and coordinating initial/reconnect landmark refreshes across rotation.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LandmarksApp
    private val connectivityObserver = ConnectivityObserver(application)

    val isOnline: StateFlow<Boolean> = connectivityObserver.observeIsOnline()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = connectivityObserver.isCurrentlyOnline()
        )

    val pendingVisitCount: StateFlow<Int> = app.visitRepository.observePendingCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    private val _events = MutableSharedFlow<MainUiEvent>()
    val events: SharedFlow<MainUiEvent> = _events.asSharedFlow()

    private var wasOffline = !connectivityObserver.isCurrentlyOnline()

    init {
        // Surface an immediate warning if the project was built without a real API_KEY in local.properties.
        if (BuildConfig.API_KEY.isBlank() || BuildConfig.API_KEY == "YOUR_API_KEY_HERE") {
            viewModelScope.launch {
                _events.emit(
                    MainUiEvent.InvalidKey(
                        "API_KEY is missing or still set to the placeholder in local.properties."
                    )
                )
            }
        } else {
            // Fetch fresh landmarks once when the ViewModel is created (survives rotation).
            refreshLandmarks(silentOffline = true)
        }

        // Automatically refresh landmarks and resume pending WorkManager jobs when connectivity returns.
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online && wasOffline) {
                    refreshLandmarks(silentOffline = true)
                    WorkScheduler.resumePendingWorkIfNeeded(app)
                }
                wasOffline = !online
            }
        }
    }

    fun refreshLandmarks(silentOffline: Boolean = false) {
        viewModelScope.launch {
            when (val result = app.landmarkRepository.refreshLandmarks()) {
                is ApiResult.Success -> Unit
                is ApiResult.Error.InvalidKey -> {
                    _events.emit(MainUiEvent.InvalidKey(result.message))
                }
                is ApiResult.Error.NetworkError,
                is ApiResult.Error.TimeoutError -> {
                    if (!silentOffline) {
                        _events.emit(MainUiEvent.ErrorMessage("Sync Failed", result.message))
                    }
                }
                is ApiResult.Error -> {
                    _events.emit(MainUiEvent.ErrorMessage("API Error", result.message))
                }
            }
        }
    }
}
