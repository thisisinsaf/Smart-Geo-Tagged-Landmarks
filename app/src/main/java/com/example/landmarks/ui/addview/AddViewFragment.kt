// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/addview/AddViewFragment.kt
package com.example.landmarks.ui.addview

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.landmarks.R
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.databinding.FragmentAddViewBinding
import com.example.landmarks.ui.common.UiDialogs
import com.example.landmarks.util.LocationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Add/View tab providing:
 * 1) Landmark creation form with GPS autofill, Photo Picker, <2 MB compression, and multipart upload
 * 2) Pending offline uploads section (when queued offline)
 * 3) Active landmarks list with Delete action
 * 4) Deleted landmarks list with Restore action
 */
class AddViewFragment : Fragment() {

    private var _binding: FragmentAddViewBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AddViewViewModel by viewModels()
    private lateinit var locationHelper: LocationHelper

    private lateinit var activeAdapter: ManageLandmarkAdapter
    private lateinit var deletedAdapter: ManageLandmarkAdapter
    private lateinit var pendingAdapter: PendingCreateAdapter

    private var explicitGpsRequest = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImagePicked(uri)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted) {
            viewModel.fetchCurrentGps(silentOnFailure = !explicitGpsRequest)
        } else if (explicitGpsRequest) {
            UiDialogs.showLocationPermissionDeniedDialog(requireContext())
        }
        explicitGpsRequest = false
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddViewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        locationHelper = LocationHelper(requireContext())

        setupForm()
        setupLists()
        observeViewModel()
        maybeAutoFetchGps()
    }

    private fun setupForm() {
        binding.btnPickImage.setOnClickListener {
            pickImageLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnUseGps.setOnClickListener {
            explicitGpsRequest = true
            if (locationHelper.hasLocationPermission()) {
                viewModel.fetchCurrentGps(silentOnFailure = false)
            } else {
                locationPermissionLauncher.launch(LocationHelper.REQUIRED_PERMISSIONS)
            }
        }

        binding.btnSubmitLandmark.setOnClickListener {
            validateAndSubmit()
        }
    }

    private fun setupLists() {
        pendingAdapter = PendingCreateAdapter { item ->
            viewModel.retryPendingCreate(item)
        }
        binding.rvPendingCreates.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = pendingAdapter
            isNestedScrollingEnabled = false
        }

        activeAdapter = ManageLandmarkAdapter(isDeletedSection = false) { landmark ->
            confirmDelete(landmark)
        }
        binding.rvActiveManage.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = activeAdapter
            isNestedScrollingEnabled = false
        }

        deletedAdapter = ManageLandmarkAdapter(isDeletedSection = true) { landmark ->
            viewModel.restoreLandmark(landmark)
        }
        binding.rvDeletedManage.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = deletedAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun maybeAutoFetchGps() {
        if (viewModel.hasPromptedAutoGps) return
        viewModel.hasPromptedAutoGps = true

        // Only auto-fill if lat/lon fields are still blank.
        val latBlank = binding.etLat.text.isNullOrBlank()
        val lonBlank = binding.etLon.text.isNullOrBlank()
        if (!latBlank && !lonBlank) return

        if (locationHelper.hasLocationPermission()) {
            viewModel.fetchCurrentGps(silentOnFailure = true)
        } else {
            explicitGpsRequest = false
            locationPermissionLauncher.launch(LocationHelper.REQUIRED_PERMISSIONS)
        }
    }

    private fun validateAndSubmit() {
        binding.tilTitle.error = null
        binding.tilLat.error = null
        binding.tilLon.error = null

        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        val lat = binding.etLat.text?.toString()?.trim()?.toDoubleOrNull()
        val lon = binding.etLon.text?.toString()?.trim()?.toDoubleOrNull()

        var valid = true
        if (title.isEmpty()) {
            binding.tilTitle.error = getString(R.string.error_title_required)
            valid = false
        }
        if (lat == null || lat !in -90.0..90.0) {
            binding.tilLat.error = getString(R.string.error_invalid_lat)
            valid = false
        }
        if (lon == null || lon !in -180.0..180.0) {
            binding.tilLon.error = getString(R.string.error_invalid_lon)
            valid = false
        }
        if (viewModel.selectedImagePath.value.isNullOrBlank()) {
            UiDialogs.showErrorDialog(
                requireContext(),
                getString(R.string.error_image_required_title),
                getString(R.string.error_image_required_message)
            )
            valid = false
        }

        if (valid && lat != null && lon != null) {
            viewModel.submitLandmark(title, lat, lon)
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.selectedImagePath.collect { path ->
                        if (path != null && File(path).exists()) {
                            val file = File(path)
                            binding.ivImagePreview.visibility = View.VISIBLE
                            binding.ivImagePreview.load(file)
                            val kb = (file.length() / 1024L).coerceAtLeast(1L)
                            binding.tvImageMeta.text = getString(R.string.image_selected_kb, kb)
                        } else {
                            binding.ivImagePreview.visibility = View.GONE
                            binding.tvImageMeta.text = getString(R.string.image_not_selected)
                        }
                    }
                }
                launch {
                    viewModel.isSubmitting.collect { submitting ->
                        binding.progressUpload.visibility = if (submitting) View.VISIBLE else View.GONE
                        binding.btnSubmitLandmark.isEnabled = !submitting && !viewModel.isProcessingImage.value
                    }
                }
                launch {
                    viewModel.isProcessingImage.collect { processing ->
                        binding.btnPickImage.isEnabled = !processing
                        binding.btnSubmitLandmark.isEnabled = !processing && !viewModel.isSubmitting.value
                    }
                }
                launch {
                    viewModel.isFetchingGps.collect { fetching ->
                        binding.btnUseGps.isEnabled = !fetching
                        binding.btnUseGps.text = if (fetching) {
                            getString(R.string.visit_btn_locating)
                        } else {
                            getString(R.string.action_use_gps)
                        }
                    }
                }
                launch {
                    viewModel.pendingCreates.collect { pending ->
                        pendingAdapter.submitList(pending)
                        binding.sectionPendingUploads.visibility =
                            if (pending.isEmpty()) View.GONE else View.VISIBLE
                    }
                }
                launch {
                    viewModel.activeLandmarks.collect { active ->
                        activeAdapter.submitList(active)
                        binding.tvEmptyActive.visibility =
                            if (active.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.deletedLandmarks.collect { deleted ->
                        deletedAdapter.submitList(deleted)
                        binding.tvEmptyDeleted.visibility =
                            if (deleted.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is AddViewEvent.PrefillLocation -> {
                                binding.etLat.setText(String.format(Locale.US, "%.6f", event.lat))
                                binding.etLon.setText(String.format(Locale.US, "%.6f", event.lon))
                            }
                            is AddViewEvent.ClearForm -> {
                                binding.etTitle.text?.clear()
                                binding.tilTitle.error = null
                            }
                            is AddViewEvent.Snackbar -> {
                                UiDialogs.showSnackbar(binding.root, event.message)
                            }
                            is AddViewEvent.InvalidKey -> {
                                UiDialogs.showInvalidApiKeyDialog(requireContext(), event.message)
                            }
                            is AddViewEvent.ErrorDialog -> {
                                UiDialogs.showErrorDialog(
                                    requireContext(),
                                    event.title,
                                    event.message
                                )
                            }
                            is AddViewEvent.GpsDisabled -> {
                                UiDialogs.showGpsDisabledDialog(requireContext())
                            }
                            is AddViewEvent.LocationUnavailable -> {
                                UiDialogs.showErrorDialog(
                                    requireContext(),
                                    getString(R.string.location_unavailable_title),
                                    event.message
                                )
                            }
                        }
                    }
                }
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
