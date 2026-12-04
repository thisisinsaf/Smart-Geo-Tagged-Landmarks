// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/ui/addview/ManageLandmarkAdapter.kt
package com.example.landmarks.ui.addview

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.landmarks.R
import com.example.landmarks.data.local.LandmarkEntity
import com.example.landmarks.databinding.ItemManageLandmarkBinding
import java.util.Locale

/**
 * Shared [ListAdapter] used by both the Active (Delete) and Deleted (Restore) sections
 * on the Add/View tab so row layout and diff logic are not duplicated.
 */
class ManageLandmarkAdapter(
    private val isDeletedSection: Boolean,
    private val onActionClick: (LandmarkEntity) -> Unit
) : ListAdapter<LandmarkEntity, ManageLandmarkAdapter.ManageViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ManageViewHolder {
        val binding = ItemManageLandmarkBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ManageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ManageViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ManageViewHolder(
        private val binding: ItemManageLandmarkBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: LandmarkEntity) {
            val ctx = binding.root.context
            binding.tvManageTitle.text = item.title
            binding.tvManageMeta.text = ctx.getString(
                R.string.manage_landmark_meta,
                String.format(Locale.US, "%.2f", item.score),
                String.format(Locale.US, "%.4f", item.lat),
                String.format(Locale.US, "%.4f", item.lon)
            )

            binding.ivManageThumb.load(item.imageUrl) {
                crossfade(true)
                placeholder(R.drawable.ic_landmark_placeholder)
                error(R.drawable.ic_landmark_error)
                fallback(R.drawable.ic_landmark_placeholder)
            }

            binding.btnManageAction.text = if (isDeletedSection) {
                ctx.getString(R.string.action_restore)
            } else {
                ctx.getString(R.string.action_delete)
            }
            binding.btnManageAction.setOnClickListener { onActionClick(item) }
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
