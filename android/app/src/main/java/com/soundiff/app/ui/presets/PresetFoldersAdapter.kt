package com.soundiff.app.ui.presets

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.soundiff.app.R
import com.soundiff.app.databinding.ItemPresetBinding
import com.soundiff.app.databinding.ItemPresetFolderBinding

internal class PresetFoldersAdapter(
    private val onToggle: (String) -> Unit,
    private val onApply: (SavedPreset) -> Unit,
    private val onDelete: (SavedPreset) -> Unit,
    private val onShare: (SavedPreset) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed interface Row {
        data class Folder(
            val folder: PresetFolder,
            val expanded: Boolean,
            val hasActive: Boolean
        ) : Row

        data class Preset(
            val preset: SavedPreset,
            val isApplied: Boolean,
            val isBusy: Boolean,
            val ownerMatches: Boolean
        ) : Row
    }

    private var rows: List<Row> = emptyList()
    private var appliedId: String? = null
    private var busy = false
    private var uid: String? = null
    private var writableVaultId: String? = null

    fun submit(
        presets: List<SavedPreset>,
        expanded: Set<String>,
        appliedId: String?,
        busy: Boolean,
        uid: String?,
        writableVaultId: String? = null
    ) {
        this.appliedId = appliedId
        this.busy = busy
        this.uid = uid
        this.writableVaultId = writableVaultId
        val oldRows = rows
        val newRows = buildList {
            groupPresets(presets).forEach { folder ->
                val isExpanded = folder.key in expanded
                val hasActive = appliedId != null && folder.presets.any { it.id == appliedId }
                add(Row.Folder(folder, isExpanded, hasActive))
                if (isExpanded) {
                    folder.presets.forEach { preset ->
                        add(
                            Row.Preset(
                                preset = preset,
                                isApplied = preset.id == appliedId,
                                isBusy = busy,
                                ownerMatches = canDeletePreset(preset)
                            )
                        )
                    }
                }
            }
        }
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldRows.size
            override fun getNewListSize(): Int = newRows.size

            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                val oldItem = oldRows[oldPos]
                val newItem = newRows[newPos]
                return when {
                    oldItem is Row.Folder && newItem is Row.Folder ->
                        oldItem.folder.key == newItem.folder.key
                    oldItem is Row.Preset && newItem is Row.Preset ->
                        oldItem.preset.id == newItem.preset.id
                    else -> false
                }
            }

            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldRows[oldPos] == newRows[newPos]
        })
        rows = newRows
        diff.dispatchUpdatesTo(this)
    }

    override fun getItemCount() = rows.size
    override fun getItemViewType(position: Int) = if (rows[position] is Row.Folder) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            FolderHolder(ItemPresetFolderBinding.inflate(inflater, parent, false))
        } else {
            PresetHolder(ItemPresetBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Folder -> (holder as FolderHolder).bind(row)
            is Row.Preset -> (holder as PresetHolder).bind(row.preset)
        }
    }

    private inner class FolderHolder(private val binding: ItemPresetFolderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(row: Row.Folder) {
            val context = binding.root.context
            val name = row.folder.presets.first().settings.headphone?.name
                ?: context.getString(R.string.tab3_default_headphone)
            val hasActive = appliedId != null && row.folder.presets.any { it.id == appliedId }

            binding.tab3TvFolderName.text = name
            binding.tab3TvFolderCount.text = context.getString(
                R.string.tab3_folder_count_fmt,
                row.folder.presets.size
            )
            binding.tab3IvFolderChevron.setImageResource(
                if (row.expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down
            )

            val accent = ContextCompat.getColor(context, R.color.studio_accent)
            if (hasActive) {
                binding.tab3FolderCard.setBackgroundResource(R.drawable.bg_tab3_folder_card_active)
                binding.tab3FolderIconBox.setBackgroundResource(R.drawable.bg_tab3_icon_box_active)
                binding.tab3IvFolderIcon.visibility = View.GONE
                binding.tab3FolderMiniWave.visibility = View.VISIBLE
                binding.tab3FolderMiniWave.setWaveColor(accent)
                binding.tab3FolderMiniWave.setAnimated(true)
            } else {
                binding.tab3FolderCard.setBackgroundResource(R.drawable.bg_tab3_folder_card)
                binding.tab3FolderIconBox.setBackgroundResource(R.drawable.bg_search_box)
                binding.tab3FolderMiniWave.setAnimated(false)
                binding.tab3FolderMiniWave.visibility = View.GONE
                binding.tab3IvFolderIcon.visibility = View.VISIBLE
            }

            binding.root.setOnClickListener { onToggle(row.folder.key) }
        }
    }

    private inner class PresetHolder(private val binding: ItemPresetBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(preset: SavedPreset) {
            val context = binding.root.context
            val isApplied = preset.id == appliedId
            val density = context.resources.displayMetrics.density

            binding.tab3TvPresetName.text = preset.name
            binding.tab3TvPresetMode.setText(
                if (preset.settings.isProMode) R.string.tab3_mode_pro else R.string.tab3_mode_basic
            )
            val gains = if (preset.settings.isProMode) preset.settings.proOffsets else preset.settings.basicOffsets
            binding.tab3TvPresetValues.text = context.getString(
                if (preset.settings.isProMode) R.string.tab3_pro_values else R.string.tab3_basic_values,
                *gains.toTypedArray()
            )
            // Keep tab3_tv_applied hidden per Studio spec (active indicator uses gradient + animated MiniWave)
            binding.tab3TvApplied.visibility = View.GONE

            binding.tab3TvSource.setText(
                if (preset.cloud == null) R.string.tab3_source_local else R.string.tab3_source_cloud
            )

            val white = ContextCompat.getColor(context, R.color.white)
            val selMuted = ContextCompat.getColor(context, R.color.studio_sel_muted)
            val textPrimary = ContextCompat.getColor(context, R.color.studio_text)
            val textMuted = ContextCompat.getColor(context, R.color.studio_text_muted)
            val accent = ContextCompat.getColor(context, R.color.studio_accent)
            val cardColor = ContextCompat.getColor(context, R.color.studio_card)
            val glassBtnColor = Color.argb(54, 255, 255, 255)

            if (isApplied) {
                binding.tab3PresetCard.setBackgroundResource(R.drawable.bg_selected_bronze)
                binding.tab3PresetCard.elevation = 0f
                binding.tab3PresetIconBox.setBackgroundResource(R.drawable.bg_item_icon_box_selected)
                binding.tab3IvPresetSource.visibility = View.GONE
                binding.tab3PresetMiniWave.visibility = View.VISIBLE
                binding.tab3PresetMiniWave.setWaveColor(white)
                binding.tab3PresetMiniWave.setAnimated(true)

                binding.tab3TvPresetName.setTextColor(white)
                binding.tab3TvSource.setTextColor(selMuted)
                binding.tab3TvPresetSep.setTextColor(selMuted)
                binding.tab3TvPresetMode.setTextColor(selMuted)
                binding.tab3TvPresetValues.setTextColor(selMuted)

                binding.tab3BtnApply.visibility = View.GONE
                binding.tab3BtnShare.backgroundTintList = ColorStateList.valueOf(glassBtnColor)
                binding.tab3BtnShare.iconTint = ColorStateList.valueOf(white)
                binding.tab3BtnDelete.backgroundTintList = ColorStateList.valueOf(glassBtnColor)
                binding.tab3BtnDelete.iconTint = ColorStateList.valueOf(white)
            } else {
                binding.tab3PresetCard.setBackgroundResource(R.drawable.bg_tab3_preset_normal)
                binding.tab3PresetCard.elevation = 0f
                binding.tab3PresetIconBox.setBackgroundResource(R.drawable.bg_search_box)
                binding.tab3PresetMiniWave.setAnimated(false)
                binding.tab3PresetMiniWave.visibility = View.GONE
                binding.tab3IvPresetSource.visibility = View.VISIBLE
                binding.tab3IvPresetSource.setImageResource(
                    if (preset.cloud == null) R.drawable.ic_tab3_phone else R.drawable.ic_cloud
                )
                ImageViewCompat.setImageTintList(binding.tab3IvPresetSource, ColorStateList.valueOf(accent))

                binding.tab3TvPresetName.setTextColor(textPrimary)
                binding.tab3TvSource.setTextColor(textMuted)
                binding.tab3TvPresetSep.setTextColor(textMuted)
                binding.tab3TvPresetMode.setTextColor(textMuted)
                binding.tab3TvPresetValues.setTextColor(textMuted)

                binding.tab3BtnApply.visibility = View.GONE
                binding.tab3BtnShare.backgroundTintList = ColorStateList.valueOf(cardColor)
                binding.tab3BtnShare.iconTint = ColorStateList.valueOf(textMuted)
                binding.tab3BtnDelete.backgroundTintList = ColorStateList.valueOf(cardColor)
                binding.tab3BtnDelete.iconTint = ColorStateList.valueOf(textMuted)
            }

            val canDelete = !busy && canDeletePreset(preset)
            binding.tab3BtnApply.isEnabled = !busy
            binding.tab3PresetCard.isEnabled = !busy
            binding.tab3BtnDelete.isEnabled = canDelete
            binding.tab3BtnDelete.alpha = if (canDelete) 1f else 0.35f
            binding.tab3BtnShare.visibility = if (preset.cloud != null) View.VISIBLE else View.GONE
            binding.tab3BtnShare.isEnabled = !busy

            binding.tab3BtnShare.setOnClickListener { onShare(preset) }
            binding.tab3BtnApply.contentDescription =
                context.getString(R.string.tab3_apply_named, preset.name)
            binding.tab3BtnDelete.contentDescription =
                context.getString(R.string.tab3_delete_named, preset.name)
            binding.tab3BtnApply.setOnClickListener { onApply(preset) }
            binding.tab3PresetCard.setOnClickListener { onApply(preset) }
            binding.tab3BtnDelete.setOnClickListener { onDelete(preset) }
        }
    }

    private fun canDeletePreset(preset: SavedPreset): Boolean =
        preset.cloud == null ||
            preset.cloud.ownerUid == uid ||
            (writableVaultId != null && preset.cloud.vaultCode == writableVaultId)
}
