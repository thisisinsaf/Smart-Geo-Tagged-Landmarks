// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/activity/ActivityFragment.kt
package com.example.landmarks.ui.activity

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.landmarks.R
import com.example.landmarks.databinding.FragmentPlaceholderBinding

/**
 * Step 5 placeholder for the Activity tab (replaced with live visit history in Step 11).
 */
class ActivityFragment : Fragment() {

    private var _binding: FragmentPlaceholderBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlaceholderBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvPlaceholder.text = getString(R.string.placeholder_activity)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
