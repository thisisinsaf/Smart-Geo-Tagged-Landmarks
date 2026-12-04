// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/landmarks/LandmarksFragment.kt
package com.example.landmarks.ui.landmarks

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.landmarks.R
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.databinding.FragmentLandmarksBinding
import com.example.landmarks.ui.common.UiDialogs
import com.example.landmarks.ui.common.VisitActionViewModel
import com.example.landmarks.ui.common.VisitFlowCoordinator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Landmarks list tab displaying cached/refreshed landmarks with Coil images,
 * dynamic score sorting, dynamic min-score filtering, pull-to-refresh, GPS Visit, and Delete actions.
 */
class LandmarksFragment : Fragment() {

    private var _binding: FragmentLandmarksBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LandmarksViewModel by viewModels()
    private val visitViewModel: VisitActionViewModel by activityViewModels()
    private lateinit var visitCoordinator: VisitFlowCoordinator
    private lateinit var adapter: LandmarkAdapter

    // Guard against feedback loop when updating Slider bounds programmatically.
    private var suppressSliderCallback = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visitCoordinator = VisitFlowCoordinator(this, visitViewModel)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLandmarksBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupControls()
        observeViewModels()
    }

    private fun setupRecyclerView() {
        adapter = LandmarkAdapter(
            onVisitClick = { landmark ->
                visitCoordinator.startVisit(landmark)
            },
            onDeleteClick = { landmark ->
                confirmDelete(landmark)
            }
        )
        binding.rvLandmarks.layoutManager = LinearLayoutManager(requireContext())
        binding.rvLandmarks.adapter = adapter
    }

    private fun setupControls() {
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.refresh(silentOffline = false)
        }

        binding.btnSortToggle.setOnClickListener {
            viewModel.toggleSortOrder()
        }

        binding.sliderMinScore.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !suppressSliderCallback) {
                viewModel.setMinScore(value)
            }
        }
    }

    private fun observeViewModels() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderState(state)
                    }
                }
                launch {
                    combine(
                        visitViewModel.pendingVisitLandmarkIds,
                        visitViewModel.locatingLandmarkId
                    ) { pendingIds, locatingId -> pendingIds to locatingId }
                        .collect { (pendingIds, locatingId) ->
                            adapter.updateVisitStates(pendingIds, locatingId)
                        }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is LandmarksEvent.Snackbar -> {
                                UiDialogs.showSnackbar(binding.root, event.message)
                            }
                            is LandmarksEvent.InvalidKey -> {
                                UiDialogs.showInvalidApiKeyDialog(requireContext(), event.message)
                            }
                            is LandmarksEvent.ErrorDialog -> {
                                UiDialogs.showErrorDialog(
                                    requireContext(),
                                    event.title,
                                    event.message
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderState(state: LandmarksUiState) {
        binding.swipeRefresh.isRefreshing = state.isRefreshing

        binding.btnSortToggle.text = if (state.sortDescending) {
            getString(R.string.sort_high_to_low)
        } else {
            getString(R.string.sort_low_to_high)
        }

        // Compute dynamic slider bounds from the actual dataset (supports negative and positive scores).
        // Widen-then-narrow bounds safely because Material Slider requires valueFrom < valueTo
        // and value inside [valueFrom, valueTo] after every individual property setter.
        val hasRange = state.totalActiveCount > 0 && state.maxScoreInData > state.minScoreInData
        val safeFrom = state.minScoreInData
        val safeTo = if (hasRange) state.maxScoreInData else safeFrom + 1f
        val clampedValue = state.minScore.coerceIn(safeFrom, safeTo)

        val slider = binding.sliderMinScore
        suppressSliderCallback = true
        slider.isEnabled = hasRange
        val widenFrom = min(slider.valueFrom, safeFrom)
        val widenTo = max(slider.valueTo, safeTo)
        slider.valueFrom = widenFrom
        slider.valueTo = widenTo
        slider.value = clampedValue
        slider.valueFrom = safeFrom
        slider.valueTo = safeTo
        suppressSliderCallback = false

        binding.tvMinScoreValue.text = getString(
            R.string.filter_min_score_label,
            String.format(Locale.US, "%.1f", clampedValue),
            String.format(Locale.US, "%.1f", state.maxScoreInData)
        )

        adapter.submitList(state.items)

        val isEmpty = state.items.isEmpty()
        binding.tvEmptyState.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvLandmarks.visibility = if (isEmpty) View.GONE else View.VISIBLE

        if (isEmpty) {
            binding.tvEmptyState.text = if (state.totalActiveCount == 0) {
                getString(R.string.landmarks_empty_all)
            } else {
                getString(
                    R.string.landmarks_empty_filtered,
                    String.format(Locale.US, "%.1f", clampedValue)
                )
            }
        }
    }

    private fun confirmDelete(landmark: LandmarkEntity) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_confirm_title)
            .setMessage(getString(R.string.delete_confirm_message, landmark.title))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                viewModel.deleteLandmark(landmark)
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
