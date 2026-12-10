package com.soundiff.app.ui.device

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.soundiff.app.R
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.databinding.ItemHeadphoneBinding

/**
 * Simple RecyclerView adapter for the 34 AutoEq headphones on Tab 1.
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
        selectedId = activeId
        notifyDataSetChanged()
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

            binding.tab1ItemName.text = profile.name
            val typeLabel = when {
                profile.type.equals("In-ear", ignoreCase = true) -> ctx.getString(R.string.tab1_filter_iem)
                profile.type.equals("TWS", ignoreCase = true) -> ctx.getString(R.string.tab1_filter_tws)
                profile.type.equals("Chụp tai", ignoreCase = true) -> ctx.getString(R.string.tab1_filter_overear)
                else -> profile.type
            }
            binding.tab1ItemMeta.text = "$typeLabel · ${profile.measurementSource}"

            val cardBgColor = ContextCompat.getColor(
                ctx,
                if (isSelected) R.color.studio_accent_soft else R.color.studio_card_soft
            )
            binding.tab1ItemRoot.backgroundTintList = ColorStateList.valueOf(cardBgColor)

            if (isSelected) {
                binding.tab1ItemStatus.setText(R.string.tab1_item_using)
                binding.tab1ItemStatus.setBackgroundResource(R.drawable.bg_accent_pill)
                binding.tab1ItemStatus.setTextColor(ContextCompat.getColor(ctx, R.color.white))
            } else {
                binding.tab1ItemStatus.setText(R.string.tab1_item_pick)
                binding.tab1ItemStatus.setBackgroundResource(R.drawable.bg_card_rounded)
                binding.tab1ItemStatus.setTextColor(ContextCompat.getColor(ctx, R.color.studio_text_muted))
            }

            binding.root.setOnClickListener { onSelect(profile) }
        }
    }
}
