// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/MainActivity.kt
package com.example.landmarks.ui

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.landmarks.R
import com.example.landmarks.databinding.ActivityMainBinding
import com.example.landmarks.ui.activity.ActivityFragment
import com.example.landmarks.ui.addview.AddViewFragment
import com.example.landmarks.ui.common.UiDialogs
import com.example.landmarks.ui.common.VisitActionViewModel
import com.example.landmarks.ui.common.VisitUiEvent
import com.example.landmarks.ui.landmarks.LandmarksFragment
import com.example.landmarks.ui.map.MapFragment
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Single-Activity host managing the 4-tab BottomNavigationView, offline connectivity banner,
 * pending-visit badge, and activity-level API/Visit dialogs and Snackbars.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private val visitViewModel: VisitActionViewModel by viewModels()

    private var currentTabId: Int = R.id.nav_map

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)

        currentTabId = savedInstanceState?.getInt(KEY_SELECTED_TAB, R.id.nav_map) ?: R.id.nav_map

        setupBottomNavigation()
        switchToTab(currentTabId)
        observeViewModels()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SELECTED_TAB, currentTabId)
    }

    private fun setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            switchToTab(item.itemId)
            true
        }
        // Prevent redundant fragment transactions when re-tapping the active tab.
        binding.bottomNav.setOnItemReselectedListener { }

        if (binding.bottomNav.selectedItemId != currentTabId) {
            binding.bottomNav.selectedItemId = currentTabId
        }
    }

    /**
     * Switches tabs using show/hide + FragmentManager tags so MapView and list scroll positions
     * survive tab switching and configuration changes without recreating fragments unnecessarily.
     */
    private fun switchToTab(menuItemId: Int) {
        currentTabId = menuItemId
        val targetTag = tagForMenuId(menuItemId)
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()

        for (tag in ALL_TAGS) {
            val existing = fm.findFragmentByTag(tag)
            if (tag == targetTag) {
                if (existing == null) {
                    tx.add(R.id.fragmentContainer, createFragmentForTag(tag), tag)
                } else {
                    tx.show(existing)
                }
            } else if (existing != null && !existing.isHidden) {
                tx.hide(existing)
            }
        }
        tx.commit()

        binding.toolbar.title = titleForMenuId(menuItemId)
    }

    private fun observeViewModels() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.isOnline.collect { online ->
                        binding.offlineBanner.visibility = if (online) View.GONE else View.VISIBLE
                    }
                }
                launch {
                    viewModel.pendingVisitCount.collect { pendingCount ->
                        if (pendingCount > 0) {
                            binding.bottomNav.getOrCreateBadge(R.id.nav_activity).apply {
                                isVisible = true
                                number = pendingCount
                            }
                        } else {
                            binding.bottomNav.removeBadge(R.id.nav_activity)
                        }
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is MainUiEvent.InvalidKey -> {
                                UiDialogs.showInvalidApiKeyDialog(this@MainActivity, event.message)
                            }
                            is MainUiEvent.ErrorMessage -> {
                                UiDialogs.showErrorDialog(
                                    this@MainActivity,
                                    event.title,
                                    event.message
                                )
                            }
                        }
                    }
                }
                launch {
                    visitViewModel.events.collect { event ->
                        when (event) {
                            is VisitUiEvent.Queued -> {
                                UiDialogs.showSnackbar(
                                    binding.fragmentContainer,
                                    getString(R.string.visit_queued_snackbar, event.landmarkTitle),
                                    anchorAbove = binding.bottomNav
                                )
                            }
                            is VisitUiEvent.Completed -> {
                                val dist = String.format(Locale.US, "%.2f", event.distanceMeters)
                                UiDialogs.showSnackbar(
                                    binding.fragmentContainer,
                                    getString(R.string.visit_completed_snackbar, event.landmarkTitle, dist),
                                    anchorAbove = binding.bottomNav
                                )
                            }
                            is VisitUiEvent.Failed -> {
                                UiDialogs.showErrorDialog(
                                    this@MainActivity,
                                    getString(R.string.visit_failed_title, event.landmarkTitle),
                                    event.reason
                                )
                            }
                            is VisitUiEvent.GpsDisabled -> {
                                UiDialogs.showGpsDisabledDialog(this@MainActivity)
                            }
                            is VisitUiEvent.LocationUnavailable -> {
                                UiDialogs.showErrorDialog(
                                    this@MainActivity,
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

    private fun tagForMenuId(menuItemId: Int): String = when (menuItemId) {
        R.id.nav_map -> TAG_MAP
        R.id.nav_landmarks -> TAG_LANDMARKS
        R.id.nav_activity -> TAG_ACTIVITY
        R.id.nav_add_view -> TAG_ADD_VIEW
        else -> TAG_MAP
    }

    private fun titleForMenuId(menuItemId: Int): String = when (menuItemId) {
        R.id.nav_map -> getString(R.string.tab_map)
        R.id.nav_landmarks -> getString(R.string.tab_landmarks)
        R.id.nav_activity -> getString(R.string.tab_activity)
        R.id.nav_add_view -> getString(R.string.tab_add_view)
        else -> getString(R.string.app_name)
    }

    private fun createFragmentForTag(tag: String): Fragment = when (tag) {
        TAG_MAP -> MapFragment()
        TAG_LANDMARKS -> LandmarksFragment()
        TAG_ACTIVITY -> ActivityFragment()
        TAG_ADD_VIEW -> AddViewFragment()
        else -> MapFragment()
    }

    companion object {
        private const val KEY_SELECTED_TAB = "key_selected_tab"
        private const val TAG_MAP = "tab_map"
        private const val TAG_LANDMARKS = "tab_landmarks"
        private const val TAG_ACTIVITY = "tab_activity"
        private const val TAG_ADD_VIEW = "tab_add_view"
        private val ALL_TAGS = listOf(TAG_MAP, TAG_LANDMARKS, TAG_ACTIVITY, TAG_ADD_VIEW)
    }
}
