package com.soundiff.app.ui.device

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.data.HeadphoneFilter
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.HeadphoneSort
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.databinding.FragmentDeviceBinding
import kotlinx.coroutines.launch

/**
 * Tab 1 (Device) — Commit 2.1: loads 34 AutoEq profiles from assets/autoeq_headphones.json,
 * supports live search, type filtering, A–Z/Z–A sort, SharedPreferences persistence, and EqStateHolder sync.
 * Photo picker (GetContent) and ORIGINAL-mode profile locking will be added in Commit 2.2.
 */
class DeviceFragment : Fragment() {

    private var _binding: FragmentDeviceBinding? = null
    private val binding get() = _binding!!

    private lateinit var headphoneAdapter: HeadphoneAdapter
    private var allHeadphones: List<HeadphoneProfile> = emptyList()
    private var currentFilter: HeadphoneFilter = HeadphoneFilter.ALL
    private var currentSort: HeadphoneSort = HeadphoneSort.DEFAULT
    private var currentQuery: String = ""
    private var activeToast: Toast? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDeviceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        restoreUiFilterState(savedInstanceState)
        setupHeadphoneList()
        loadInitialHeadphoneState()
        setupControls()
        observeEqState()
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // Re-sync search query after Android restores EditText text (e.g., on VI/EN or L/D recreation).
        currentQuery = binding.tab1EtSearch.text?.toString().orEmpty()
        refreshHeadphoneList()

        // Placeholder EQ switch for Commit 2.1; full ORIGINAL lock & EqStateHolder wiring comes in Commit 2.2.
        binding.tab1SwitchEq.setOnCheckedChangeListener(null)
        updateEqStatusLabel(binding.tab1SwitchEq.isChecked)
        binding.tab1SwitchEq.setOnCheckedChangeListener { _, isChecked ->
            updateEqStatusLabel(isChecked)
            val msgRes = if (isChecked) R.string.tab1_toast_eq_on else R.string.tab1_toast_eq_off
            showToast(getString(msgRes))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FILTER, currentFilter.name)
        outState.putString(KEY_SORT, currentSort.name)
    }

    private fun restoreUiFilterState(savedInstanceState: Bundle?) {
        val savedFilter = savedInstanceState?.getString(KEY_FILTER)
        currentFilter = HeadphoneFilter.entries.firstOrNull { it.name == savedFilter } ?: HeadphoneFilter.ALL

        val savedSort = savedInstanceState?.getString(KEY_SORT)
        currentSort = HeadphoneSort.entries.firstOrNull { it.name == savedSort } ?: HeadphoneSort.DEFAULT
    }

    private fun setupHeadphoneList() {
        headphoneAdapter = HeadphoneAdapter { headphone ->
            onHeadphoneSelected(headphone)
        }
        binding.tab1RvHeadphones.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = headphoneAdapter
        }
    }

    private fun loadInitialHeadphoneState() {
        val ctx = requireContext()
        allHeadphones = HeadphoneRepository.loadHeadphones(ctx)

        val currentState = EqStateHolder.state.value
        val selected = currentState.selectedHeadphone
            ?.takeIf { active -> allHeadphones.any { it.id == active.id } }
            ?: HeadphoneRepository.getSavedHeadphoneId(ctx)?.let { savedId ->
                allHeadphones.firstOrNull { it.id == savedId }
            }
            ?: allHeadphones.firstOrNull()

        val listeningContext = if (currentState.headphones.isNotEmpty()) {
            currentState.context
        } else {
            HeadphoneRepository.getSavedContext(ctx)
        }

        EqStateHolder.update {
            it.copy(
                headphones = allHeadphones,
                selectedHeadphone = selected,
                context = listeningContext
            )
        }

        if (selected != null && HeadphoneRepository.getSavedHeadphoneId(ctx) == null) {
            HeadphoneRepository.saveSelectedHeadphoneId(ctx, selected.id)
        }

        updateFilterButtonStyles()
        updateSortButtonUi()
        updateProfileButtonStyles(listeningContext)
        refreshHeadphoneList()
    }

    private fun setupControls() {
        // Photo picker remains a placeholder until Commit 2.2.
        val photoClickListener = View.OnClickListener {
            showToast(getString(R.string.tab1_toast_photo))
        }
        binding.tab1IvPhoto.setOnClickListener(photoClickListener)
        binding.tab1BtnPickPhoto.setOnClickListener(photoClickListener)

        profileButtons().forEach { (button, contextMode, labelRes) ->
            button.setOnClickListener {
                HeadphoneRepository.saveListeningContext(requireContext(), contextMode)
                EqStateHolder.update { it.copy(context = contextMode) }
                showToast(getString(R.string.tab1_toast_context_changed, getString(labelRes)))
            }
        }

        filterButtons().forEach { (button, filterMode) ->
            button.setOnClickListener {
                if (currentFilter != filterMode) {
                    currentFilter = filterMode
                    updateFilterButtonStyles()
                    refreshHeadphoneList()
                }
            }
        }

        binding.tab1BtnSort.setOnClickListener {
            currentSort = when (currentSort) {
                HeadphoneSort.DEFAULT -> HeadphoneSort.NAME_AZ
                HeadphoneSort.NAME_AZ -> HeadphoneSort.NAME_ZA
                HeadphoneSort.NAME_ZA -> HeadphoneSort.DEFAULT
            }
            updateSortButtonUi()
            refreshHeadphoneList()
            val sortLabelRes = when (currentSort) {
                HeadphoneSort.DEFAULT -> R.string.tab1_sort_default
                HeadphoneSort.NAME_AZ -> R.string.tab1_sort_az
                HeadphoneSort.NAME_ZA -> R.string.tab1_sort_za
            }
            showToast(getString(R.string.tab1_toast_sort_mode, getString(sortLabelRes)))
        }

        binding.tab1EtSearch.doAfterTextChanged { editable ->
            val nextQuery = editable?.toString().orEmpty()
            if (currentQuery != nextQuery) {
                currentQuery = nextQuery
                refreshHeadphoneList()
            }
        }

        binding.tab1EtSearch.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(view)
                true
            } else {
                false
            }
        }
    }

    private fun observeEqState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                EqStateHolder.state.collect { state ->
                    val selected = state.selectedHeadphone
                    binding.tab1TvHeadphoneName.text =
                        selected?.name ?: getString(R.string.tab1_headphone_placeholder)
                    headphoneAdapter.updateSelectedId(selected?.id)
                    updateProfileButtonStyles(state.context)
                }
            }
        }
    }

    private fun onHeadphoneSelected(headphone: HeadphoneProfile) {
        HeadphoneRepository.saveSelectedHeadphoneId(requireContext(), headphone.id)
        EqStateHolder.update { it.copy(selectedHeadphone = headphone) }
        showToast(getString(R.string.tab1_toast_loaded_hp, headphone.name))
    }

    private fun refreshHeadphoneList() {
        val filtered = HeadphoneRepository.filterAndSort(
            source = allHeadphones,
            query = currentQuery,
            filter = currentFilter,
            sort = currentSort
        )
        val activeId = EqStateHolder.state.value.selectedHeadphone?.id
        headphoneAdapter.submitData(filtered, activeId)
        binding.tab1TvEmptyList.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun updateProfileButtonStyles(activeContext: ListeningContext) {
        profileButtons().forEach { (button, contextMode, _) ->
            styleToggleButton(button, contextMode == activeContext)
        }
    }

    private fun updateFilterButtonStyles() {
        filterButtons().forEach { (button, filterMode) ->
            styleToggleButton(button, filterMode == currentFilter)
        }
    }

    private fun updateSortButtonUi() {
        val textRes = if (currentSort == HeadphoneSort.NAME_ZA) {
            R.string.tab1_btn_sort_za
        } else {
            R.string.tab1_btn_sort_az
        }
        binding.tab1BtnSort.setText(textRes)
        styleToggleButton(binding.tab1BtnSort, currentSort != HeadphoneSort.DEFAULT)
    }

    private fun styleToggleButton(button: Button, isSelected: Boolean) {
        val ctx = requireContext()
        val bgColor = if (isSelected) {
            ContextCompat.getColor(ctx, R.color.studio_accent)
        } else {
            Color.TRANSPARENT
        }
        val textColor = if (isSelected) {
            ContextCompat.getColor(ctx, R.color.white)
        } else {
            ContextCompat.getColor(ctx, R.color.studio_text)
        }
        button.backgroundTintList = ColorStateList.valueOf(bgColor)
        button.setTextColor(textColor)
    }

    private fun profileButtons(): List<Triple<Button, ListeningContext, Int>> = listOf(
        Triple(binding.tab1BtnProfileCustom, ListeningContext.CUSTOM, R.string.tab1_profile_custom),
        Triple(binding.tab1BtnProfileNight, ListeningContext.NIGHT, R.string.tab1_profile_night),
        Triple(binding.tab1BtnProfileStreet, ListeningContext.STREET, R.string.tab1_profile_street),
        Triple(binding.tab1BtnProfileFps, ListeningContext.FPS, R.string.tab1_profile_fps)
    )

    private fun filterButtons(): List<Pair<Button, HeadphoneFilter>> = listOf(
        binding.tab1BtnFilterAll to HeadphoneFilter.ALL,
        binding.tab1BtnFilterIem to HeadphoneFilter.IN_EAR,
        binding.tab1BtnFilterTws to HeadphoneFilter.TWS,
        binding.tab1BtnFilterOverear to HeadphoneFilter.OVER_EAR
    )

    private fun updateEqStatusLabel(isEqEnabled: Boolean) {
        val statusRes = if (isEqEnabled) R.string.tab1_status_auto_eq else R.string.tab1_status_original
        binding.tab1TvStatus.setText(statusRes)
    }

    private fun hideKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
        view.clearFocus()
    }

    private fun showToast(message: String) {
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

    companion object {
        private const val KEY_FILTER = "tab1_filter"
        private const val KEY_SORT = "tab1_sort"
    }
}
