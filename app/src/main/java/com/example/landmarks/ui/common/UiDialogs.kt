// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/common/UiDialogs.kt
package com.example.landmarks.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.Toast
import com.example.landmarks.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * Shared UI feedback helpers enforcing consistent exam UX:
 * - Toast / Snackbar for success & lightweight notices
 * - Material AlertDialog for errors (403 invalid_or_expired_key, GPS disabled, permission denied)
 */
object UiDialogs {

    fun showErrorDialog(
        context: Context,
        title: String,
        message: String
    ) {
        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    fun showInvalidApiKeyDialog(context: Context, details: String? = null) {
        val body = if (details.isNullOrBlank()) {
            context.getString(R.string.error_invalid_key_message)
        } else {
            "${context.getString(R.string.error_invalid_key_message)}\n\n$details"
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.error_invalid_key_title)
            .setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    fun showLocationPermissionDeniedDialog(context: Context) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.location_permission_title)
            .setMessage(R.string.location_permission_denied_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
            .show()
    }

    fun showGpsDisabledDialog(context: Context) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.gps_disabled_title)
            .setMessage(R.string.gps_disabled_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.action_location_settings) { _, _ ->
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .show()
    }

    fun showSnackbar(hostView: View, message: String, anchorAbove: View? = null) {
        val snackbar = Snackbar.make(hostView, message, Snackbar.LENGTH_SHORT)
        if (anchorAbove != null) {
            snackbar.anchorView = anchorAbove
        }
        snackbar.show()
    }

    fun showToast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
