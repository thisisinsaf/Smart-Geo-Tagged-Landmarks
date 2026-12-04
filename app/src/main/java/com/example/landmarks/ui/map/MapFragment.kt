// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/map/MapFragment.kt
package com.example.landmarks.ui.map

import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import com.example.landmarks.R
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.databinding.FragmentMapBinding
import com.example.landmarks.ui.common.VisitActionViewModel
import com.example.landmarks.ui.common.VisitFlowCoordinator
import com.example.landmarks.util.ColorUtils
import com.example.landmarks.util.ConnectivityObserver
import com.example.landmarks.util.MapTileSources
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

/**
 * Map tab displaying active landmarks on OpenStreetMap (osmdroid), centered on Bangladesh,
 * with dynamically score-colored markers, a score color legend, and a tap-to-inspect detail card
 * wired to the GPS Visit workflow.
 */
class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MapViewModel by viewModels()
    private val visitViewModel: VisitActionViewModel by activityViewModels()
    private lateinit var visitCoordinator: VisitFlowCoordinator

    private var tileSourceVerifiedOnline = false
    private var tileProbeJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visitCoordinator = VisitFlowCoordinator(this, visitViewModel)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupMap()
        setupDetailCard()
        observeViewModels()
        resolveAndApplyTileSource()
    }

    private fun setupMap() {
        binding.mapView.apply {
            // Pause tile network downloads until resolveAndApplyTileSource picks a non-403 server.
            setUseDataConnection(false)
            setMultiTouchControls(true)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            controller.setZoom(viewModel.savedZoom)
            controller.setCenter(GeoPoint(viewModel.savedCenterLat, viewModel.savedCenterLon))
        }
    }

    private fun resolveAndApplyTileSource() {
        if (tileSourceVerifiedOnline || tileProbeJob?.isActive == true) return
        tileProbeJob = viewLifecycleOwner.lifecycleScope.launch {
            val result = MapTileSources.resolveWorkingTileSource(requireContext())
            tileSourceVerifiedOnline = result.verifiedOnline
            val map = _binding?.mapView ?: return@launch
            map.setTileSource(result.tileSource)
            map.setUseDataConnection(true)
            map.invalidate()
        }
    }

    private fun setupDetailCard() {
        binding.btnCloseDetail.setOnClickListener {
            viewModel.selectLandmark(null)
        }
    }

    private fun observeViewModels() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderLegend(state)
                        renderMarkers(state)
                        renderSelectedCard(
                            landmark = state.selectedLandmark,
                            pendingIds = visitViewModel.pendingVisitLandmarkIds.value,
                            locatingId = visitViewModel.locatingLandmarkId.value
                        )
                    }
                }
                launch {
                    combine(
                        visitViewModel.pendingVisitLandmarkIds,
                        visitViewModel.locatingLandmarkId
                    ) { pendingIds, locatingId -> pendingIds to locatingId }
                        .collect { (pendingIds, locatingId) ->
                            renderSelectedCard(
                                landmark = viewModel.uiState.value.selectedLandmark,
                                pendingIds = pendingIds,
                                locatingId = locatingId
                            )
                        }
                }
                launch {
                    ConnectivityObserver(requireContext()).observeIsOnline().collect { isOnline ->
                        if (isOnline && !tileSourceVerifiedOnline) {
                            resolveAndApplyTileSource()
                        }
                    }
                }
            }
        }
    }

    private fun renderLegend(state: MapUiState) {
        if (state.landmarks.isEmpty()) {
            binding.tvLegendLow.text = getString(R.string.legend_low_default)
            binding.tvLegendHigh.text = getString(R.string.legend_high_default)
        } else {
            binding.tvLegendLow.text = getString(
                R.string.legend_low_value,
                String.format(Locale.US, "%.1f", state.minScore)
            )
            binding.tvLegendHigh.text = getString(
                R.string.legend_high_value,
                String.format(Locale.US, "%.1f", state.maxScore)
            )
        }
    }

    private fun renderMarkers(state: MapUiState) {
        val map = binding.mapView
        map.overlays.clear()

        // Tapping empty map space dismisses the detail card.
        val tapDismissOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                viewModel.selectLandmark(null)
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        map.overlays.add(tapDismissOverlay)

        for (landmark in state.landmarks) {
            if (landmark.lat !in -90.0..90.0 || landmark.lon !in -180.0..180.0) continue

            val markerColor = ColorUtils.scoreToColor(
                score = landmark.score,
                minScore = state.minScore,
                maxScore = state.maxScore
            )
            val marker = Marker(map).apply {
                position = GeoPoint(landmark.lat, landmark.lon)
                title = landmark.title
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = createTintedMarkerDrawable(markerColor)
                // Handle clicks via our detail card instead of osmdroid's default text bubble.
                setOnMarkerClickListener { clickedMarker, _ ->
                    viewModel.selectLandmark(landmark.id)
                    map.controller.animateTo(clickedMarker.position)
                    true
                }
            }
            map.overlays.add(marker)
        }

        map.invalidate()
    }

    private fun renderSelectedCard(
        landmark: LandmarkEntity?,
        pendingIds: Set<Int>,
        locatingId: Int?
    ) {
        if (landmark == null) {
            binding.cardDetail.visibility = View.GONE
            return
        }

        binding.cardDetail.visibility = View.VISIBLE
        binding.tvDetailTitle.text = landmark.title
        binding.tvDetailScore.text = getString(
            R.string.landmark_score_format,
            String.format(Locale.US, "%.2f", landmark.score)
        )
        binding.tvDetailStats.text = getString(
            R.string.map_detail_stats_format,
            landmark.visitCount,
            String.format(Locale.US, "%.1f", landmark.avgDistance)
        )

        binding.ivDetailImage.load(landmark.imageUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_landmark_placeholder)
            error(R.drawable.ic_landmark_error)
            fallback(R.drawable.ic_landmark_placeholder)
        }

        val isLocating = locatingId == landmark.id
        val isPending = landmark.id in pendingIds
        binding.btnDetailVisit.isEnabled = !isLocating && !isPending && locatingId == null
        binding.btnDetailVisit.text = when {
            isLocating -> getString(R.string.visit_btn_locating)
            isPending -> getString(R.string.visit_btn_pending)
            else -> getString(R.string.action_visit)
        }

        binding.btnDetailVisit.setOnClickListener {
            visitCoordinator.startVisit(landmark)
        }
    }

    private fun createTintedMarkerDrawable(color: Int): Drawable? {
        val base = ContextCompat.getDrawable(requireContext(), R.drawable.ic_map_marker) ?: return null
        // Mutate so tinting one marker never mutates shared Drawable state for other markers.
        val wrapped = DrawableCompat.wrap(base.mutate())
        DrawableCompat.setTint(wrapped, color)
        return wrapped
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) {
            binding.mapView.onResume()
        }
    }

    override fun onPause() {
        saveMapViewport()
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (_binding == null) return
        if (hidden) {
            saveMapViewport()
            binding.mapView.onPause()
        } else {
            binding.mapView.onResume()
        }
    }

    override fun onDestroyView() {
        saveMapViewport()
        binding.mapView.onDetach()
        _binding = null
        super.onDestroyView()
    }

    private fun saveMapViewport() {
        val bindingRef = _binding ?: return
        val center = bindingRef.mapView.mapCenter
        viewModel.updateViewport(
            lat = center.latitude,
            lon = center.longitude,
            zoom = bindingRef.mapView.zoomLevelDouble
        )
    }
}
