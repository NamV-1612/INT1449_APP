package com.soundiff.app.ui.device

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.HeadphoneFilter
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.HeadphoneSort
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.databinding.FragmentDeviceBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tab 1 (Device) — Lượt 2.5: loads 34 AutoEq profiles, supports search/filter/sort,
 * SharedPreferences persistence (including updates from Tab 2/Tab 3), GetContent photo picker,
 * and AUTO-EQ <-> ORIGINAL profile lock.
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
    private var isUpdatingSwitchUi = false
    private var renderedPhotoHeadphoneId: String? = null
    private var statePersistJob: Job? = null

    private val photoPickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            val activeHeadphone = EqStateHolder.state.value.selectedHeadphone ?: return@registerForActivityResult
            val appCtx = requireContext().applicationContext
            viewLifecycleOwner.lifecycleScope.launch {
                val savedFile = withContext(Dispatchers.IO) {
                    HeadphoneRepository.saveCustomPhoto(appCtx, activeHeadphone.id, uri)
                }
                if (_binding == null) return@launch
                if (savedFile != null) {
                    renderedPhotoHeadphoneId = null
                    renderHeadphonePhoto(activeHeadphone)
                    showToast(getString(R.string.tab1_toast_photo_updated, activeHeadphone.name))
                } else {
                    showToast(getString(R.string.tab1_toast_photo_error))
                }
            }
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDeviceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tab1IvPhoto.clipToOutline = true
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

        // Sync switch without firing listener during restoration, then attach real EqStateHolder listener.
        binding.tab1SwitchEq.setOnCheckedChangeListener(null)
        val currentState = EqStateHolder.state.value
        binding.tab1SwitchEq.isChecked = currentState.eqEnabled
        updateEqModeUi(currentState.eqEnabled, currentState.context)

        binding.tab1SwitchEq.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSwitchUi) return@setOnCheckedChangeListener
            HeadphoneRepository.saveEqEnabled(requireContext(), isChecked)
            EqStateHolder.update { it.copy(eqEnabled = isChecked) }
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

        val hasInitializedRepo = currentState.headphones.isNotEmpty()
        val listeningContext = if (hasInitializedRepo) {
            currentState.context
        } else {
            HeadphoneRepository.getSavedContext(ctx)
        }
        val eqEnabled = if (hasInitializedRepo) {
            currentState.eqEnabled
        } else {
            HeadphoneRepository.getSavedEqEnabled(ctx)
        }

        EqStateHolder.update {
            it.copy(
                headphones = allHeadphones,
                selectedHeadphone = selected,
                context = listeningContext,
                eqEnabled = eqEnabled
            )
        }

        if (selected != null && HeadphoneRepository.getSavedHeadphoneId(ctx) == null) {
            HeadphoneRepository.saveSelectedHeadphoneId(ctx, selected.id)
        }

        updateFilterButtonStyles()
        updateSortButtonUi()
        updateEqModeUi(eqEnabled, listeningContext)
        renderHeadphonePhoto(selected)
        refreshHeadphoneList()
    }

    private fun setupControls() {
        val photoClickListener = View.OnClickListener {
            photoPickerLauncher.launch("image/*")
        }
        binding.tab1IvPhoto.setOnClickListener(photoClickListener)
        binding.tab1BtnPickPhoto.setOnClickListener(photoClickListener)

        binding.tab1BtnResetPhoto.setOnClickListener {
            val activeHeadphone = EqStateHolder.state.value.selectedHeadphone ?: return@setOnClickListener
            HeadphoneRepository.clearCustomPhoto(requireContext(), activeHeadphone.id)
            renderedPhotoHeadphoneId = null
            renderHeadphonePhoto(activeHeadphone)
            showToast(getString(R.string.tab1_toast_photo_reset))
        }

        profileButtons().forEach { (button, contextMode, labelRes) ->
            button.setOnClickListener {
                if (!EqStateHolder.state.value.eqEnabled) return@setOnClickListener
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
        // Persist cross-tab updates (Tab 2 EQ switch, Tab 3 Apply Preset) even while Tab 1 is offscreen.
        if (statePersistJob == null) {
            val appCtx = requireContext().applicationContext
            statePersistJob = lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.CREATED) {
                    EqStateHolder.state.collect { state ->
                        persistChangedEqState(appCtx, state)
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                EqStateHolder.state.collect { state ->
                    val selected = state.selectedHeadphone
                    binding.tab1TvHeadphoneName.text =
                        selected?.name ?: getString(R.string.tab1_headphone_placeholder)
                    headphoneAdapter.updateSelectedId(selected?.id)

                    if (renderedPhotoHeadphoneId != selected?.id) {
                        renderHeadphonePhoto(selected)
                    }

                    if (binding.tab1SwitchEq.isChecked != state.eqEnabled) {
                        isUpdatingSwitchUi = true
                        binding.tab1SwitchEq.isChecked = state.eqEnabled
                        isUpdatingSwitchUi = false
                    }
                    updateEqModeUi(state.eqEnabled, state.context)
                }
            }
        }
    }

    private fun persistChangedEqState(appCtx: Context, state: EqUiState) {
        state.selectedHeadphone?.let { hp ->
            if (HeadphoneRepository.getSavedHeadphoneId(appCtx) != hp.id) {
                HeadphoneRepository.saveSelectedHeadphoneId(appCtx, hp.id)
            }
        }
        if (HeadphoneRepository.getSavedContext(appCtx) != state.context) {
            HeadphoneRepository.saveListeningContext(appCtx, state.context)
        }
        if (HeadphoneRepository.getSavedEqEnabled(appCtx) != state.eqEnabled) {
            HeadphoneRepository.saveEqEnabled(appCtx, state.eqEnabled)
        }
    }

    private fun onHeadphoneSelected(headphone: HeadphoneProfile) {
        HeadphoneRepository.saveSelectedHeadphoneId(requireContext(), headphone.id)
        EqStateHolder.update { it.copy(selectedHeadphone = headphone) }
        showToast(getString(R.string.tab1_toast_loaded_hp, headphone.name))
    }

    private fun renderHeadphonePhoto(headphone: HeadphoneProfile?) {
        renderedPhotoHeadphoneId = headphone?.id
        if (headphone == null) {
            binding.tab1IvPhoto.setImageResource(R.drawable.hp_iem)
            binding.tab1BtnResetPhoto.visibility = View.GONE
            return
        }

        val ctx = requireContext()
        val customFile = HeadphoneRepository.getCustomPhotoFile(ctx, headphone.id)
        if (customFile.exists() && customFile.length() > 0L) {
            binding.tab1BtnResetPhoto.visibility = View.VISIBLE
            val targetId = headphone.id
            viewLifecycleOwner.lifecycleScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(customFile.absolutePath)
                }
                if (_binding == null || renderedPhotoHeadphoneId != targetId) return@launch
                if (bitmap != null) {
                    binding.tab1IvPhoto.setImageBitmap(bitmap)
                } else {
                    binding.tab1IvPhoto.setImageResource(HeadphoneRepository.defaultDrawableForType(headphone.type))
                    binding.tab1BtnResetPhoto.visibility = View.GONE
                }
            }
        } else {
            binding.tab1IvPhoto.setImageResource(HeadphoneRepository.defaultDrawableForType(headphone.type))
            binding.tab1BtnResetPhoto.visibility = View.GONE
        }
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

    private fun updateEqModeUi(eqEnabled: Boolean, activeContext: ListeningContext) {
        val statusRes = if (eqEnabled) R.string.tab1_status_auto_eq else R.string.tab1_status_original
        binding.tab1TvStatus.setText(statusRes)
        binding.tab1TvEnvLabel.alpha = if (eqEnabled) 1f else 0.6f
        binding.tab1ProfileRow.alpha = if (eqEnabled) 1f else 0.45f

        val ctx = requireContext()
        val accent = ContextCompat.getColor(ctx, R.color.studio_accent)
        val white = ContextCompat.getColor(ctx, R.color.white)
        val textPrimary = ContextCompat.getColor(ctx, R.color.studio_text)
        val textMuted = ContextCompat.getColor(ctx, R.color.studio_text_muted)
        val lockedTrack = ContextCompat.getColor(ctx, R.color.studio_track)

        profileButtons().forEach { (button, contextMode, _) ->
            button.isEnabled = eqEnabled
            val isSelected = contextMode == activeContext
            val bgColor = when {
                !eqEnabled && isSelected -> lockedTrack
                eqEnabled && isSelected -> accent
                else -> Color.TRANSPARENT
            }
            val textColor = when {
                !eqEnabled -> textMuted
                isSelected -> white
                else -> textPrimary
            }
            applyButtonStyle(button, bgColor, textColor)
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
        applyButtonStyle(button, bgColor, textColor)
    }

    private fun applyButtonStyle(button: Button, bgColor: Int, textColor: Int) {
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
        renderedPhotoHeadphoneId = null
        _binding = null
    }

    companion object {
        private const val KEY_FILTER = "tab1_filter"
        private const val KEY_SORT = "tab1_sort"
    }
}
