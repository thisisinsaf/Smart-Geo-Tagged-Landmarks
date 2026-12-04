// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/common/UiDialogs.kt
package com.example.landmarks.ui.common

import android.content.Context
import android.view.View
import android.widget.Toast
import com.example.landmarks.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * Shared UI feedback helpers enforcing consistent exam UX:
 * - Toast / Snackbar for success & lightweight notices
 * - Material AlertDialog for errors (including HTTP 403 invalid_or_expired_key)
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

    fun showSnackbar(anchorView: View, message: String) {
        Snackbar.make(anchorView, message, Snackbar.LENGTH_SHORT).show()
    }

    fun showToast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
