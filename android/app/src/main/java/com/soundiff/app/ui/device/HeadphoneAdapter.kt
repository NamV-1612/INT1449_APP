package com.soundiff.app.ui.device

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.soundiff.app.R
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.databinding.ItemHeadphoneBinding

/**
 * RecyclerView adapter for the AutoEq catalog inside the Wave Finder sheet on Tab 1.
 */
class HeadphoneAdapter(
    private val onSelect: (HeadphoneProfile) -> Unit
) : RecyclerView.Adapter<HeadphoneAdapter.ViewHolder>() {

    private val items = mutableListOf<HeadphoneProfile>()
    private var selectedId: String? = null

    fun submitData(newItems: List<HeadphoneProfile>, activeId: String?) {
        items.clear()
        items.addAll(newItems)
        selectedId = activeId
        notifyDataSetChanged()
    }

    fun updateSelectedId(activeId: String?) {
        if (selectedId == activeId) return
        val prevId = selectedId
        selectedId = activeId
        val prevIndex = if (prevId != null) items.indexOfFirst { it.id == prevId } else -1
        val nextIndex = if (activeId != null) items.indexOfFirst { it.id == activeId } else -1
        if (prevIndex >= 0) notifyItemChanged(prevIndex)
        if (nextIndex >= 0 && nextIndex != prevIndex) notifyItemChanged(nextIndex)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHeadphoneBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemHeadphoneBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(profile: HeadphoneProfile) {
            val ctx = binding.root.context
            val isSelected = profile.id == selectedId
            val density = ctx.resources.displayMetrics.density

            binding.tab1ItemName.text = profile.name
            val (typeLabel, typeIconRes) = when {
                profile.type.equals("In-ear", ignoreCase = true) ->
                    ctx.getString(R.string.tab1_filter_iem) to R.drawable.ic_iem
                profile.type.equals("TWS", ignoreCase = true) ->
                    ctx.getString(R.string.tab1_filter_tws) to R.drawable.ic_tws
                profile.type.equals("Chụp tai", ignoreCase = true) ->
                    ctx.getString(R.string.tab1_filter_overear) to R.drawable.ic_headphones
                else ->
                    profile.type to R.drawable.ic_iem
            }
            binding.tab1ItemTypeIcon.setImageResource(typeIconRes)
            binding.tab1ItemMeta.text = "${typeLabel.uppercase()} · ${profile.measurementSource.uppercase()}"

            binding.tab1ItemRoot.backgroundTintList = null
            binding.tab1ItemStatus.background = null
            binding.tab1ItemStatus.setPadding(0, 0, 0, 0)

            val white = ContextCompat.getColor(ctx, R.color.white)
            val accent = ContextCompat.getColor(ctx, R.color.studio_accent)

            if (isSelected) {
                binding.tab1ItemRoot.setBackgroundResource(R.drawable.bg_selected_bronze)
                binding.tab1ItemRoot.elevation = 0f
                binding.tab1ItemIconBox.setBackgroundResource(R.drawable.bg_item_icon_box_selected)
                ImageViewCompat.setImageTintList(binding.tab1ItemTypeIcon, ColorStateList.valueOf(white))
                binding.tab1ItemName.setTextColor(white)
                binding.tab1ItemMeta.setTextColor(ContextCompat.getColor(ctx, R.color.studio_sel_muted))

                binding.tab1ItemStatusPill.setBackgroundResource(R.drawable.bg_sel_pill)
                binding.tab1ItemMiniWave.visibility = View.VISIBLE
                binding.tab1ItemMiniWave.setWaveColor(white)
                binding.tab1ItemMiniWave.setAnimated(true)
                binding.tab1ItemStatus.setText(R.string.tab1_item_using)
                binding.tab1ItemStatus.setTextColor(white)
            } else {
                binding.tab1ItemRoot.setBackgroundResource(R.drawable.bg_headphone_item_normal)
                binding.tab1ItemRoot.elevation = 0f
                binding.tab1ItemIconBox.setBackgroundResource(R.drawable.bg_item_icon_box_normal)
                ImageViewCompat.setImageTintList(binding.tab1ItemTypeIcon, ColorStateList.valueOf(accent))
                binding.tab1ItemName.setTextColor(ContextCompat.getColor(ctx, R.color.studio_text))
                binding.tab1ItemMeta.setTextColor(ContextCompat.getColor(ctx, R.color.studio_text_muted))

                binding.tab1ItemStatusPill.setBackgroundResource(R.drawable.bg_pick_pill)
                binding.tab1ItemMiniWave.setAnimated(false)
                binding.tab1ItemMiniWave.visibility = View.GONE
                binding.tab1ItemStatus.setText(R.string.tab1_item_pick)
                binding.tab1ItemStatus.setTextColor(accent)
            }

            binding.root.setOnClickListener { onSelect(profile) }
        }
    }
}
