// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/activity/VisitHistoryAdapter.kt
package com.example.landmarks.ui.activity

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.landmarks.R
import com.example.landmarks.data.local.VisitEntity
import com.example.landmarks.data.local.VisitStatus
import com.example.landmarks.databinding.ItemVisitHistoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * RecyclerView [ListAdapter] rendering live visit history entries from Room.
 */
class VisitHistoryAdapter(
    private val onRetryClick: (VisitEntity) -> Unit
) : ListAdapter<VisitEntity, VisitHistoryAdapter.VisitViewHolder>(DIFF_CALLBACK) {

    private val dateFormatter = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VisitViewHolder {
        val binding = ItemVisitHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VisitViewHolder(binding)
    }

    override fun onBindViewHolder(holder: VisitViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VisitViewHolder(
        private val binding: ItemVisitHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: VisitEntity) {
            val ctx = binding.root.context
            binding.tvLandmarkName.text = item.landmarkTitle
            binding.tvVisitTime.text = dateFormatter.format(Date(item.createdAt))

            when (item.status) {
                VisitStatus.QUEUED -> {
                    binding.progressVisit.visibility = View.GONE
                    binding.tvErrorDetail.visibility = View.GONE
                    binding.tvDistanceOrStatus.text = ctx.getString(R.string.visit_status_queued)
                    binding.tvDistanceOrStatus.setTextColor(
                        ContextCompat.getColor(ctx, R.color.status_pending_fg)
                    )
                    binding.root.setOnClickListener(null)
                    binding.root.isClickable = false
                }
                VisitStatus.SUBMITTED -> {
                    binding.progressVisit.visibility = View.VISIBLE
                    binding.tvErrorDetail.visibility = View.GONE
                    binding.tvDistanceOrStatus.text = ctx.getString(R.string.visit_status_processing)
                    binding.tvDistanceOrStatus.setTextColor(
                        ContextCompat.getColor(ctx, R.color.status_pending_fg)
                    )
                    binding.root.setOnClickListener(null)
                    binding.root.isClickable = false
                }
                VisitStatus.DONE -> {
                    binding.progressVisit.visibility = View.GONE
                    binding.tvErrorDetail.visibility = View.GONE
                    val formattedDist = String.format(Locale.US, "%.2f", item.distance ?: 0.0)
                    binding.tvDistanceOrStatus.text =
                        ctx.getString(R.string.visit_distance_format, formattedDist)
                    binding.tvDistanceOrStatus.setTextColor(
                        ContextCompat.getColor(ctx, R.color.status_done_fg)
                    )
                    binding.root.setOnClickListener(null)
                    binding.root.isClickable = false
                }
                VisitStatus.FAILED -> {
                    binding.progressVisit.visibility = View.GONE
                    binding.tvDistanceOrStatus.text = ctx.getString(R.string.visit_status_failed_retry)
                    binding.tvDistanceOrStatus.setTextColor(
                        ContextCompat.getColor(ctx, R.color.status_failed_fg)
                    )
                    val err = item.errorMessage
                    if (err.isNullOrBlank()) {
                        binding.tvErrorDetail.visibility = View.GONE
                    } else {
                        binding.tvErrorDetail.visibility = View.VISIBLE
                        binding.tvErrorDetail.text = err
                    }
                    binding.root.isClickable = true
                    binding.root.setOnClickListener { onRetryClick(item) }
                }
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<VisitEntity>() {
            override fun areItemsTheSame(oldItem: VisitEntity, newItem: VisitEntity): Boolean =
                oldItem.localId == newItem.localId

            override fun areContentsTheSame(oldItem: VisitEntity, newItem: VisitEntity): Boolean =
                oldItem == newItem
        }
    }
}
