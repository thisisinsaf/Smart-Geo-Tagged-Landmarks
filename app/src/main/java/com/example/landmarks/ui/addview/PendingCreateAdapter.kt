// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/addview/PendingCreateAdapter.kt
package com.example.landmarks.ui.addview

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.landmarks.R
import com.example.landmarks.data.local.PendingCreateEntity
import com.example.landmarks.data.local.PendingCreateStatus
import com.example.landmarks.databinding.ItemPendingCreateBinding
import java.util.Locale

/**
 * Displays offline-created landmarks waiting in Room for WorkManager upload.
 */
class PendingCreateAdapter(
    private val onRetryClick: (PendingCreateEntity) -> Unit
) : ListAdapter<PendingCreateEntity, PendingCreateAdapter.PendingViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PendingViewHolder {
        val binding = ItemPendingCreateBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PendingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PendingViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PendingViewHolder(
        private val binding: ItemPendingCreateBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: PendingCreateEntity) {
            val ctx = binding.root.context
            binding.tvPendingTitle.text = item.title
            binding.tvPendingCoords.text = String.format(
                Locale.US,
                "%.4f, %.4f",
                item.lat,
                item.lon
            )

            when (item.status) {
                PendingCreateStatus.QUEUED -> {
                    binding.tvPendingStatus.text = ctx.getString(R.string.pending_create_queued)
                    binding.btnPendingRetry.visibility = View.GONE
                }
                PendingCreateStatus.UPLOADING -> {
                    binding.tvPendingStatus.text = ctx.getString(R.string.pending_create_uploading)
                    binding.btnPendingRetry.visibility = View.GONE
                }
                PendingCreateStatus.FAILED -> {
                    binding.tvPendingStatus.text =
                        item.errorMessage ?: ctx.getString(R.string.pending_create_failed)
                    binding.btnPendingRetry.visibility = View.VISIBLE
                    binding.btnPendingRetry.setOnClickListener { onRetryClick(item) }
                }
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<PendingCreateEntity>() {
            override fun areItemsTheSame(
                oldItem: PendingCreateEntity,
                newItem: PendingCreateEntity
            ): Boolean = oldItem.localId == newItem.localId

            override fun areContentsTheSame(
                oldItem: PendingCreateEntity,
                newItem: PendingCreateEntity
            ): Boolean = oldItem == newItem
        }
    }
}
