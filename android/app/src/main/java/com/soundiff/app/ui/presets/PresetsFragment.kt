package com.soundiff.app.ui.presets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.R
import com.soundiff.app.databinding.DialogSaveSyncBinding
import com.soundiff.app.databinding.DialogSyncCodeBinding
import com.soundiff.app.databinding.FragmentPresetsBinding
import kotlinx.coroutines.launch

class PresetsFragment : Fragment() {
    private var _binding: FragmentPresetsBinding? = null
    private val binding get() = _binding!!
    private val vault: PresetVaultViewModel by viewModels()
    private lateinit var adapter: PresetFoldersAdapter
    private var dialog: AlertDialog? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPresetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        adapter = PresetFoldersAdapter(
            onToggle = vault::toggleFolder,
            onApply = vault::apply,
            onDelete = ::confirmDelete,
            onShare = { it.cloud?.shareCode?.let(::showShareCode) }
        )
        binding.tab3RvPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.tab3RvPresets.adapter = adapter
        binding.tab3BtnSave.setOnClickListener { showSaveDialog() }
        binding.tab3BtnDownload.setOnClickListener {
            vault.downloadOrConnect(binding.tab3EditCode.text.toString())
        }
        binding.tab3EditCode.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && binding.tab3BtnDownload.isEnabled) {
                vault.downloadOrConnect(binding.tab3EditCode.text.toString())
                true
            } else {
                false
            }
        }
        binding.tab3BtnCopySync.setOnClickListener { copyCode(vault.state.value.syncCode) }
        binding.tab3BtnChangeSync.setOnClickListener { showSyncDialog() }
        binding.tab3BtnOwnVault.setOnClickListener { vault.useOwnVault() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { vault.state.collect(::render) }
                launch {
                    vault.notices.collect { notice ->
                        when (notice) {
                            is VaultNotice.Message -> toast(notice.resource)
                            is VaultNotice.Share -> showShareCode(notice.code)
                        }
                    }
                }
            }
        }
    }

    private fun render(state: VaultUiState) {
        val ctx = requireContext()
        binding.tab3BtnSave.isEnabled = state.loaded && !state.busy
        binding.tab3BtnDownload.isEnabled = state.loaded && !state.busy
        binding.tab3BtnChangeSync.isEnabled = state.loaded && !state.busy
        binding.tab3BtnOwnVault.isEnabled = state.loaded && !state.busy
        binding.tab3BtnCopySync.isEnabled = state.syncCode.isNotBlank()

        binding.tab3TvStatus.setText(if (state.busy) R.string.tab3_cloud_working else state.status)
        val isOnlineConnected = state.status == R.string.tab3_cloud_connected || state.writable
        binding.tab3TvSyncLabel.setText(
            if (isOnlineConnected) R.string.tab3_cloud_live else R.string.tab3_sync_label
        )
        val dotColor = ContextCompat.getColor(
            ctx,
            if (isOnlineConnected) R.color.studio_dot_green else R.color.studio_dot_warn
        )
        binding.tab3StatusDot.backgroundTintList = ColorStateList.valueOf(dotColor)

        binding.tab3TvSyncCode.text = state.syncCode
        binding.tab3TvCurrentHeadphone.text = getString(
            R.string.tab3_current_headphone,
            state.headphoneName ?: getString(R.string.tab3_default_headphone)
        )
        binding.tab3TvEmpty.visibility =
            if (state.loaded && state.presets.isEmpty()) View.VISIBLE else View.GONE
        binding.tab3TvPresetsLabel.text = getString(R.string.tab3_presets_count, state.presets.size)
        adapter.submit(state.presets, state.expanded, state.appliedId, state.busy, state.uid)
    }

    private fun showSaveDialog() {
        if (!vault.state.value.loaded || vault.state.value.busy || dialog?.isShowing == true) return
        val state = vault.state.value
        val form = DialogSaveSyncBinding.inflate(layoutInflater)
        form.tab3EditName.setText(R.string.tab3_default_preset_name)
        form.tab3EditName.selectAll()
        form.tab3TvSaveHeadphone.text = state.headphoneName ?: getString(R.string.tab3_default_headphone)
        form.tab3SwitchCloud.isEnabled = state.writable
        form.tab3TvCloudHint.setText(
            if (state.writable) R.string.tab3_share_after_save else R.string.tab3_cloud_save_unavailable
        )
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_save)
            .setView(form.root)
            .setNegativeButton(R.string.tab3_cancel, null)
            .setPositiveButton(R.string.tab3_save, null)
            .create().also { saveDialog ->
                styleStudioDialog(saveDialog)
                saveDialog.setOnShowListener {
                    saveDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val name = form.tab3EditName.text.toString().trim()
                        if (name.isBlank()) {
                            form.tab3EditName.error = getString(R.string.tab3_name_required)
                        } else {
                            val online = form.tab3SwitchCloud.isChecked
                            saveDialog.dismiss()
                            vault.save(name, online)
                        }
                    }
                }
                saveDialog.show()
            }
    }

    private fun showSyncDialog() {
        if (dialog?.isShowing == true) return
        val form = DialogSyncCodeBinding.inflate(layoutInflater)
        form.tab3EditSyncCode.setText(vault.state.value.ownCode)
        form.tab3EditSyncCode.selectAll()
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_change_sync)
            .setView(form.root)
            .setNegativeButton(R.string.tab3_cancel, null)
            .setPositiveButton(R.string.tab3_save_sync, null)
            .create().also { syncDialog ->
                styleStudioDialog(syncDialog)
                syncDialog.setOnShowListener {
                    syncDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val code = CloudCodes.normalize(form.tab3EditSyncCode.text.toString())
                        if (!CloudCodes.isSync(code)) {
                            form.tab3EditSyncCode.error = getString(R.string.tab3_invalid_sync_code)
                        } else {
                            syncDialog.dismiss()
                            vault.customizeOwnSyncCode(code)
                        }
                    }
                }
                syncDialog.show()
            }
    }

    private fun confirmDelete(preset: SavedPreset) {
        if (vault.state.value.busy || dialog?.isShowing == true) return
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_delete_title)
            .setMessage(
                getString(
                    if (preset.cloud == null) R.string.tab3_delete_message else R.string.tab3_delete_cloud_message,
                    preset.name
                )
            )
            .setNegativeButton(R.string.tab3_cancel, null)
            .setPositiveButton(R.string.tab3_delete) { _, _ -> vault.delete(preset) }
            .create().also { deleteDialog ->
                styleStudioDialog(deleteDialog)
                deleteDialog.show()
            }
    }

    private fun showShareCode(code: String) {
        dialog?.dismiss()
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.tab3_share_title)
            .setMessage(getString(R.string.tab3_share_message, code))
            .setNegativeButton(R.string.tab3_close, null)
            .setPositiveButton(R.string.tab3_copy_code) { _, _ -> copyCode(code) }
            .create().also { shareDialog ->
                styleStudioDialog(shareDialog)
                shareDialog.show()
            }
    }

    private fun styleStudioDialog(alertDialog: AlertDialog) {
        alertDialog.window?.setBackgroundDrawableResource(R.drawable.bg_tab3_dialog_24)
    }

    private fun copyCode(code: String) {
        if (code.isBlank()) return
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.tab3_sync_label), code))
        toast(R.string.tab3_copied)
    }

    private fun toast(message: Int) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        binding.tab3RvPresets.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
