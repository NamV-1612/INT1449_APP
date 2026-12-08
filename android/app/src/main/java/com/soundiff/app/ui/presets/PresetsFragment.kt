package com.soundiff.app.ui.presets

import android.os.Bundle
import android.text.InputFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.databinding.DialogSaveSyncBinding
import com.soundiff.app.databinding.FragmentPresetsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PresetsFragment : Fragment() {
    private var _binding: FragmentPresetsBinding? = null
    private val binding get() = _binding!!
    private lateinit var store: PresetStore
    private lateinit var adapter: PresetFoldersAdapter
    private var presets: List<SavedPreset> = emptyList()
    private val expandedFolders = mutableSetOf<String>()
    private var appliedId: String? = null
    private var loaded = false
    private var busy = false
    private var dialog: AlertDialog? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPresetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        store = PresetStore(requireContext())
        appliedId = savedInstanceState?.getString("tab3_applied_id") ?: appliedId
        savedInstanceState?.getStringArrayList("tab3_expanded")?.let {
            expandedFolders.clear()
            expandedFolders.addAll(it)
        }
        adapter = PresetFoldersAdapter(
            onToggle = { key ->
                if (!expandedFolders.add(key)) expandedFolders.remove(key)
                render()
            },
            onApply = ::applyPreset,
            onDelete = ::confirmDelete
        )
        binding.tab3RvPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.tab3RvPresets.adapter = adapter
        binding.tab3BtnSave.setOnClickListener { showSaveDialog() }
        // Đồng bộ trực tuyến thuộc mốc 2.2; mốc 2.1 chỉ đọc/ghi kho máy.
        binding.tab3BtnDownload.setOnClickListener { toast(R.string.tab3_cloud_pending) }

        loaded = false
        binding.tab3TvStatus.setText(R.string.tab3_loading)
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { store.load() } }
            result.onSuccess {
                presets = it
                loaded = true
                if (presets.none { it.id == appliedId && it.settings.matches(EqStateHolder.state.value) }) {
                    appliedId = null
                }
                publishPresets()
                binding.tab3TvStatus.setText(R.string.tab3_cloud_pending)
            }.onFailure {
                // Giữ nguyên dữ liệu trên đĩa nếu JSON không đọc được.
                binding.tab3TvStatus.setText(R.string.tab3_load_failed)
            }
            render()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                EqStateHolder.state.collect { state ->
                    binding.tab3TvSyncCode.text = state.syncCode
                    binding.tab3TvCurrentHeadphone.text = getString(
                        R.string.tab3_current_headphone,
                        state.selectedHeadphone?.name ?: getString(R.string.tab3_default_headphone)
                    )
                    if (loaded && appliedId != null &&
                        presets.firstOrNull { it.id == appliedId }?.settings?.matches(state) != true) {
                        appliedId = null
                        render()
                    }
                }
            }
        }
    }

    private fun publishPresets() {
        val defaultName = getString(R.string.tab3_default_headphone)
        EqStateHolder.update { state ->
            state.copy(presets = presets.map { it.toEqPreset(defaultName) })
        }
    }

    private fun render() {
        if (_binding == null) return
        binding.tab3BtnSave.isEnabled = loaded && !busy
        binding.tab3TvEmpty.visibility = if (loaded && presets.isEmpty()) View.VISIBLE else View.GONE
        binding.tab3TvPresetsLabel.text = getString(R.string.tab3_presets_count, presets.size)
        adapter.submit(presets, expandedFolders, appliedId, busy)
    }

    private fun showSaveDialog() {
        if (!loaded || busy || dialog?.isShowing == true) return
        val form = DialogSaveSyncBinding.inflate(layoutInflater)
        form.tab3EditName.filters = arrayOf(InputFilter.LengthFilter(SavedPreset.MAX_NAME_LENGTH))
        form.tab3EditName.setText(R.string.tab3_default_preset_name)
        form.tab3EditName.selectAll()
        form.tab3TvSaveHeadphone.text = EqStateHolder.state.value.selectedHeadphone?.name
            ?: getString(R.string.tab3_default_headphone)
        val saveDialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_save_title)
            .setView(form.root)
            .setNegativeButton(R.string.tab3_cancel, null)
            .setPositiveButton(R.string.tab3_save, null)
            .create()
        dialog = saveDialog
        saveDialog.setOnShowListener {
            saveDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = form.tab3EditName.text.toString().trim()
                if (name.isBlank()) {
                    form.tab3EditName.error = getString(R.string.tab3_name_required)
                    return@setOnClickListener
                }
                val preset = runCatching { SavedPreset.capture(name, EqStateHolder.state.value) }
                    .getOrElse {
                        toast(R.string.tab3_invalid_settings)
                        return@setOnClickListener
                    }
                saveDialog.dismiss()
                persist(presets + preset) {
                    expandedFolders.add(preset.folderKey)
                    toast(R.string.tab3_saved)
                }
            }
        }
        saveDialog.show()
    }

    private fun applyPreset(preset: SavedPreset) {
        if (busy) return
        appliedId = preset.id
        // Chỉ đổi trạng thái EQ, không điều hướng Tab và không can thiệp audioSessionId.
        EqStateHolder.update { preset.settings.applyTo(it) }
        render()
        toast(R.string.tab3_applied)
    }

    private fun confirmDelete(preset: SavedPreset) {
        if (busy || dialog?.isShowing == true) return
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_delete_title)
            .setMessage(getString(R.string.tab3_delete_message, preset.name))
            .setNegativeButton(R.string.tab3_cancel, null)
            .setPositiveButton(R.string.tab3_delete) { _, _ ->
                persist(presets.filterNot { it.id == preset.id }) {
                    if (appliedId == preset.id) appliedId = null
                    toast(R.string.tab3_deleted)
                }
            }.show()
    }

    private fun persist(next: List<SavedPreset>, onSaved: () -> Unit) {
        if (!loaded || busy) return
        busy = true
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { runCatching { store.save(next) } }
                result.onSuccess {
                    presets = next
                    onSaved()
                    publishPresets()
                }.onFailure { toast(R.string.tab3_save_failed) }
            } finally {
                busy = false
                render()
            }
        }
    }

    private fun toast(message: Int) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("tab3_applied_id", appliedId)
        outState.putStringArrayList("tab3_expanded", ArrayList(expandedFolders))
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        binding.tab3RvPresets.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
