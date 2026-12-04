// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/common/VisitFlowCoordinator.kt
package com.example.landmarks.ui.common

import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.util.LocationHelper

/**
 * Reusable Fragment helper that handles the runtime location permission prompt before
 * delegating visit queueing to [VisitActionViewModel]. Avoids duplicating permission boilerplate
 * across MapFragment and LandmarksFragment.
 */
class VisitFlowCoordinator(
    private val fragment: Fragment,
    private val visitViewModel: VisitActionViewModel
) {

    private val locationHelper = LocationHelper(fragment.requireContext())
    private var pendingLandmark: LandmarkEntity? = null

    private val permissionLauncher = fragment.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        val landmark = pendingLandmark
        pendingLandmark = null

        if (granted && landmark != null) {
            visitViewModel.requestVisit(landmark)
        } else if (!granted) {
            UiDialogs.showLocationPermissionDeniedDialog(fragment.requireContext())
        }
    }

    fun startVisit(landmark: LandmarkEntity) {
        if (locationHelper.hasLocationPermission()) {
            visitViewModel.requestVisit(landmark)
        } else {
            pendingLandmark = landmark
            permissionLauncher.launch(LocationHelper.REQUIRED_PERMISSIONS)
        }
    }
}
