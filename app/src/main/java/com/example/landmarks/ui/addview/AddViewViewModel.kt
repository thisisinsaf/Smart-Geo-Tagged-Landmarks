// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/addview/AddViewViewModel.kt
package com.example.landmarks.ui.addview

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.landmarks.LandmarksApp
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.data.local.PendingCreateEntity
import com.example.landmarks.data.remote.ApiResult
import com.example.landmarks.util.ConnectivityObserver
import com.example.landmarks.util.ImageUtils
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * One-shot UI events for the Add/View tab.
 */
sealed class AddViewEvent {
    data class PrefillLocation(val lat: Double, val lon: Double) : AddViewEvent()
    data class Snackbar(val message: String) : AddViewEvent()
    data object ClearForm : AddViewEvent()
    data class InvalidKey(val message: String) : AddViewEvent()
    data class ErrorDialog(val title: String, val message: String) : AddViewEvent()
    data object GpsDisabled : AddViewEvent()
    data class LocationUnavailable(val message: String) : AddViewEvent()
}

/**
 * ViewModel for the Add/View tab:
 * - Compresses picked images under 2 MB
 * - Auto-fetches GPS coordinates
 * - Submits multipart `create_landmark` online, or queues in `PendingCreateEntity` offline
 * - Manages soft-delete and restore actions over Room
 */
class AddViewViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LandmarksApp
    private val landmarkRepo = app.landmarkRepository
    private val locationHelper = LocationHelper(application)
    private val connectivityObserver = ConnectivityObserver(application)

    val activeLandmarks: StateFlow<List<LandmarkEntity>> = landmarkRepo.observeActiveLandmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deletedLandmarks: StateFlow<List<LandmarkEntity>> = landmarkRepo.observeDeletedLandmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingCreates: StateFlow<List<PendingCreateEntity>> = landmarkRepo.observePendingCreates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedImagePath = MutableStateFlow<String?>(null)
    val selectedImagePath: StateFlow<String?> = _selectedImagePath.asStateFlow()

    private val _isProcessingImage = MutableStateFlow(false)
    val isProcessingImage: StateFlow<Boolean> = _isProcessingImage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _isFetchingGps = MutableStateFlow(false)
    val isFetchingGps: StateFlow<Boolean> = _isFetchingGps.asStateFlow()

    private val _events = MutableSharedFlow<AddViewEvent>()
    val events: SharedFlow<AddViewEvent> = _events.asSharedFlow()

    var hasPromptedAutoGps = false

    fun onImagePicked(uri: Uri) {
        viewModelScope.launch {
            _isProcessingImage.value = true
            try {
                val compressedFile = ImageUtils.compressUriToInternalFile(app, uri)
                if (compressedFile != null && compressedFile.exists()) {
                    // Clean up previous unsubmitted draft file if user picks another image.
                    deleteDraftFileIfUnused(_selectedImagePath.value)
                    _selectedImagePath.value = compressedFile.absolutePath
                } else {
                    _events.emit(
                        AddViewEvent.ErrorDialog(
                            "Image Error",
                            "Could not read or compress the selected image."
                        )
                    )
                }
            } finally {
                _isProcessingImage.value = false
            }
        }
    }

    fun fetchCurrentGps(silentOnFailure: Boolean = false) {
        if (_isFetchingGps.value) return
        viewModelScope.launch {
            _isFetchingGps.value = true
            try {
                when (val result = locationHelper.fetchCurrentLocation()) {
                    is LocationResult.Success -> {
                        _events.emit(AddViewEvent.PrefillLocation(result.lat, result.lon))
                    }
                    is LocationResult.GpsDisabled -> {
                        if (!silentOnFailure) _events.emit(AddViewEvent.GpsDisabled)
                    }
                    is LocationResult.Unavailable -> {
                        if (!silentOnFailure) {
                            _events.emit(AddViewEvent.LocationUnavailable(result.message))
                        }
                    }
                    is LocationResult.PermissionDenied -> Unit
                }
            } finally {
                _isFetchingGps.value = false
            }
        }
    }

    fun submitLandmark(title: String, lat: Double, lon: Double) {
        val imagePath = _selectedImagePath.value
        if (imagePath.isNullOrBlank() || !File(imagePath).exists()) {
            viewModelScope.launch {
                _events.emit(AddViewEvent.ErrorDialog("Missing Image", "Please pick an image first."))
            }
            return
        }

        if (_isSubmitting.value) return

        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                val file = File(imagePath)
                if (!connectivityObserver.isCurrentlyOnline()) {
                    queueOfflineLandmark(title, lat, lon, file.absolutePath)
                    return@launch
                }

                when (val result = landmarkRepo.createLandmark(title, lat, lon, file)) {
                    is ApiResult.Success -> {
                        runCatching { file.delete() }
                        _selectedImagePath.value = null
                        _events.emit(AddViewEvent.ClearForm)
                        _events.emit(AddViewEvent.Snackbar("Created \"$title\""))
                    }
                    is ApiResult.Error.NetworkError,
                    is ApiResult.Error.TimeoutError -> {
                        // Fall back to offline queue seamlessly if connection drops mid-submit.
                        queueOfflineLandmark(title, lat, lon, file.absolutePath)
                    }
                    is ApiResult.Error.InvalidKey -> {
                        _events.emit(AddViewEvent.InvalidKey(result.message))
                    }
                    is ApiResult.Error -> {
                        _events.emit(AddViewEvent.ErrorDialog("Upload Failed", result.message))
                    }
                }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    private suspend fun queueOfflineLandmark(
        title: String,
        lat: Double,
        lon: Double,
        imagePath: String
    ) {
        landmarkRepo.queuePendingCreate(title, lat, lon, imagePath)
        WorkScheduler.enqueuePendingCreates(app)
        _selectedImagePath.value = null
        _events.emit(AddViewEvent.ClearForm)
        _events.emit(AddViewEvent.Snackbar("Offline — \"$title\" queued for upload when online."))
    }

    fun retryPendingCreate(item: PendingCreateEntity) {
        viewModelScope.launch {
            landmarkRepo.requeuePendingCreate(item.localId)
            WorkScheduler.enqueuePendingCreates(app)
            _events.emit(AddViewEvent.Snackbar("Retrying upload for \"${item.title}\"…"))
        }
    }

    fun deleteLandmark(landmark: LandmarkEntity) {
        viewModelScope.launch {
            when (val result = landmarkRepo.deleteLandmark(landmark.id)) {
                is ApiResult.Success -> {
                    _events.emit(AddViewEvent.Snackbar("Deleted \"${landmark.title}\""))
                }
                is ApiResult.Error.InvalidKey -> {
                    _events.emit(AddViewEvent.InvalidKey(result.message))
                }
                is ApiResult.Error -> {
                    _events.emit(AddViewEvent.ErrorDialog("Delete Failed", result.message))
                }
            }
        }
    }

    fun restoreLandmark(landmark: LandmarkEntity) {
        viewModelScope.launch {
            when (val result = landmarkRepo.restoreLandmark(landmark.id)) {
                is ApiResult.Success -> {
                    _events.emit(AddViewEvent.Snackbar("Restored \"${landmark.title}\""))
                }
                is ApiResult.Error.InvalidKey -> {
                    _events.emit(AddViewEvent.InvalidKey(result.message))
                }
                is ApiResult.Error -> {
                    _events.emit(AddViewEvent.ErrorDialog("Restore Failed", result.message))
                }
            }
        }
    }

    private fun deleteDraftFileIfUnused(path: String?) {
        if (path.isNullOrBlank()) return
        val queuedPaths = pendingCreates.value.mapTo(HashSet()) { it.localImageUri }
        if (path !in queuedPaths) {
            runCatching { File(path).delete() }
        }
    }

    override fun onCleared() {
        deleteDraftFileIfUnused(_selectedImagePath.value)
        super.onCleared()
    }
}
