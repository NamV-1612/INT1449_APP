package com.soundiff.app.ui.device

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.R
import com.soundiff.app.databinding.FragmentDeviceBinding

/**
 * Tab 1 (Device) — Lượt 1 raw skeleton with placeholder ("nút ma") interactions.
 * Real 34-headphone loading, photo picker, and EqStateHolder sync will be wired in Lượt 2.
 */
class DeviceFragment : Fragment() {

    private var _binding: FragmentDeviceBinding? = null
    private val binding get() = _binding!!
    private var activeToast: Toast? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDeviceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupEmptyRecyclerView()
        setupPlaceholderControls()
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // Sync status text after view state restoration so locale/theme changes never trigger spurious toasts.
        binding.tab1SwitchEq.setOnCheckedChangeListener(null)
        updateEqStatusLabel(binding.tab1SwitchEq.isChecked)
        binding.tab1SwitchEq.setOnCheckedChangeListener { _, isChecked ->
            updateEqStatusLabel(isChecked)
            val msgRes = if (isChecked) R.string.tab1_toast_eq_on else R.string.tab1_toast_eq_off
            showPlaceholderToast(getString(msgRes))
        }
    }

    private fun setupEmptyRecyclerView() {
        binding.tab1RvHeadphones.layoutManager = LinearLayoutManager(requireContext())
        binding.tab1TvEmptyList.visibility = View.VISIBLE
    }

    private fun setupPlaceholderControls() {
        val photoClickListener = View.OnClickListener {
            showPlaceholderToast(getString(R.string.tab1_toast_photo))
        }
        binding.tab1IvPhoto.setOnClickListener(photoClickListener)
        binding.tab1BtnPickPhoto.setOnClickListener(photoClickListener)

        listOf(
            binding.tab1BtnProfileCustom to R.string.tab1_profile_custom,
            binding.tab1BtnProfileNight to R.string.tab1_profile_night,
            binding.tab1BtnProfileStreet to R.string.tab1_profile_street,
            binding.tab1BtnProfileFps to R.string.tab1_profile_fps
        ).forEach { (button, labelRes) ->
            button.setOnClickListener {
                showPlaceholderToast(getString(R.string.tab1_toast_profile, getString(labelRes)))
            }
        }

        binding.tab1BtnSort.setOnClickListener {
            showPlaceholderToast(getString(R.string.tab1_toast_sort))
        }

        listOf(
            binding.tab1BtnFilterAll to R.string.tab1_filter_all,
            binding.tab1BtnFilterIem to R.string.tab1_filter_iem,
            binding.tab1BtnFilterTws to R.string.tab1_filter_tws,
            binding.tab1BtnFilterOverear to R.string.tab1_filter_overear
        ).forEach { (button, labelRes) ->
            button.setOnClickListener {
                showPlaceholderToast(getString(R.string.tab1_toast_filter, getString(labelRes)))
            }
        }

        binding.tab1EtSearch.setOnEditorActionListener { textView, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val query = textView.text?.toString()?.trim().orEmpty()
                showPlaceholderToast(getString(R.string.tab1_toast_search, query))
                true
            } else {
                false
            }
        }
    }

    private fun updateEqStatusLabel(isEqEnabled: Boolean) {
        val statusRes = if (isEqEnabled) R.string.tab1_status_auto_eq else R.string.tab1_status_original
        binding.tab1TvStatus.setText(statusRes)
    }

    private fun showPlaceholderToast(message: String) {
        activeToast?.cancel()
        activeToast = Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).apply {
            show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        activeToast?.cancel()
        activeToast = null
        _binding = null
    }
}
