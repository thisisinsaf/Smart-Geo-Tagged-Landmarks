// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/landmarks/LandmarkAdapter.kt
package com.example.landmarks.ui.landmarks

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.landmarks.R
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.databinding.ItemLandmarkBinding
import java.util.Locale

/**
 * RecyclerView [ListAdapter] using [DiffUtil] to render landmark cards efficiently
 * and reflect live GPS/pending visit states per landmark.
 */
class LandmarkAdapter(
    private val onVisitClick: (LandmarkEntity) -> Unit,
    private val onDeleteClick: (LandmarkEntity) -> Unit
) : ListAdapter<LandmarkEntity, LandmarkAdapter.LandmarkViewHolder>(DIFF_CALLBACK) {

    private var pendingVisitIds: Set<Int> = emptySet()
    private var locatingLandmarkId: Int? = null

    fun updateVisitStates(pendingIds: Set<Int>, locatingId: Int?) {
        if (this.pendingVisitIds == pendingIds && this.locatingLandmarkId == locatingId) return
        this.pendingVisitIds = pendingIds
        this.locatingLandmarkId = locatingId
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LandmarkViewHolder {
        val binding = ItemLandmarkBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return LandmarkViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LandmarkViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class LandmarkViewHolder(
        private val binding: ItemLandmarkBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LandmarkEntity) {
            val ctx = binding.root.context
            binding.tvTitle.text = item.title
            binding.tvScore.text = ctx.getString(
                R.string.landmark_score_format,
                String.format(Locale.US, "%.2f", item.score)
            )
            binding.tvVisits.text = ctx.getString(
                R.string.landmark_visits_format,
                item.visitCount
            )

            binding.ivLandmark.load(item.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_landmark_placeholder)
                error(R.drawable.ic_landmark_error)
                fallback(R.drawable.ic_landmark_placeholder)
            }

            val isLocating = locatingLandmarkId == item.id
            val isPending = item.id in pendingVisitIds
            binding.btnVisit.isEnabled = !isLocating && !isPending && locatingLandmarkId == null
            binding.btnVisit.text = when {
                isLocating -> ctx.getString(R.string.visit_btn_locating)
                isPending -> ctx.getString(R.string.visit_btn_pending)
                else -> ctx.getString(R.string.action_visit)
            }

            binding.btnVisit.setOnClickListener { onVisitClick(item) }
            binding.btnDelete.setOnClickListener { onDeleteClick(item) }
            binding.root.setOnLongClickListener {
                onDeleteClick(item)
                true
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<LandmarkEntity>() {
            override fun areItemsTheSame(oldItem: LandmarkEntity, newItem: LandmarkEntity): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: LandmarkEntity, newItem: LandmarkEntity): Boolean =
                oldItem == newItem
        }
    }
}
