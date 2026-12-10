package com.soundiff.app.ui.presets

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
        data class Folder(val folder: PresetFolder, val expanded: Boolean) : Row
        data class Preset(val preset: SavedPreset) : Row
    }

    private var rows: List<Row> = emptyList()
    private var appliedId: String? = null
    private var busy = false
    private var uid: String? = null

    fun submit(presets: List<SavedPreset>, expanded: Set<String>, appliedId: String?, busy: Boolean, uid: String?) {
        this.appliedId = appliedId
        this.busy = busy
        this.uid = uid
        rows = buildList {
            groupPresets(presets).forEach { folder ->
                val isExpanded = folder.key in expanded
                add(Row.Folder(folder, isExpanded))
                if (isExpanded) folder.presets.forEach { add(Row.Preset(it)) }
            }
        }
        notifyDataSetChanged()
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
            binding.tab3TvFolderName.text = context.getString(
                R.string.tab3_folder_title, if (row.expanded) "▼" else "▶",
                name, row.folder.presets.size
            )
            binding.root.setOnClickListener { onToggle(row.folder.key) }
        }
    }

    private inner class PresetHolder(private val binding: ItemPresetBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(preset: SavedPreset) {
            val context = binding.root.context
            binding.tab3TvPresetName.text = preset.name
            binding.tab3TvPresetMode.setText(
                if (preset.settings.isProMode) R.string.tab3_mode_pro else R.string.tab3_mode_basic
            )
            val gains = if (preset.settings.isProMode) preset.settings.proOffsets else preset.settings.basicOffsets
            binding.tab3TvPresetValues.text = context.getString(
                if (preset.settings.isProMode) R.string.tab3_pro_values else R.string.tab3_basic_values,
                *gains.toTypedArray()
            )
            binding.tab3TvApplied.visibility =
                if (preset.id == appliedId) View.VISIBLE else View.GONE
            binding.tab3BtnApply.isEnabled = !busy
            binding.tab3BtnDelete.isEnabled = !busy && (preset.cloud == null || preset.cloud.ownerUid == uid)
            binding.tab3BtnShare.visibility = if (preset.cloud != null) View.VISIBLE else View.GONE
            binding.tab3BtnShare.isEnabled = !busy
            binding.tab3TvSource.setText(if (preset.cloud == null) R.string.tab3_source_local else R.string.tab3_source_cloud)
            binding.tab3BtnShare.setOnClickListener { onShare(preset) }
            binding.tab3BtnApply.contentDescription =
                context.getString(R.string.tab3_apply_named, preset.name)
            binding.tab3BtnDelete.contentDescription =
                context.getString(R.string.tab3_delete_named, preset.name)
            binding.tab3BtnApply.setOnClickListener { onApply(preset) }
            binding.tab3BtnDelete.setOnClickListener { onDelete(preset) }
        }
    }
}
