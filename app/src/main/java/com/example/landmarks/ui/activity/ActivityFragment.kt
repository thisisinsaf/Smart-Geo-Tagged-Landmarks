// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/activity/ActivityFragment.kt
package com.example.landmarks.ui.activity

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.landmarks.R
import com.example.landmarks.databinding.FragmentActivityBinding
import com.example.landmarks.ui.common.UiDialogs
import kotlinx.coroutines.launch

/**
 * Activity tab displaying live visit history (landmark name, formatted time, and distance/status)
 * directly from Room, ordered newest first.
 */
class ActivityFragment : Fragment() {

    private var _binding: FragmentActivityBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ActivityViewModel by viewModels()
    private lateinit var adapter: VisitHistoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentActivityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = VisitHistoryAdapter { failedVisit ->
            viewModel.retryVisit(failedVisit)
            UiDialogs.showSnackbar(
                binding.root,
                getString(R.string.visit_requeued_snackbar, failedVisit.landmarkTitle)
            )
        }

        binding.rvVisits.layoutManager = LinearLayoutManager(requireContext())
        binding.rvVisits.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.visits.collect { visits ->
                    adapter.submitList(visits)
                    val isEmpty = visits.isEmpty()
                    binding.tvEmptyVisits.visibility = if (isEmpty) View.VISIBLE else View.GONE
                    binding.rvVisits.visibility = if (isEmpty) View.GONE else View.VISIBLE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
