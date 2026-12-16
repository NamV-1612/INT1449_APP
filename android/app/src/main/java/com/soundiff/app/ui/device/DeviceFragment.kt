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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tab 1 (Device) — Lượt 3.4: loads expanded AutoEq catalog asynchronously on Dispatchers.IO,
 * supports debounced search/filter/sort, SharedPreferences persistence, GetContent photo picker,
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
    private var isLoadingCatalog = false
    private var renderedPhotoHeadphoneId: String? = null
    private var statePersistJob: Job? = null
    private var filterJob: Job? = null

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
        scheduleFilterRefresh(debounceMs = 0L)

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
        val appCtx = ctx.applicationContext
        val currentState = EqStateHolder.state.value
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

        if (!hasInitializedRepo) {
            EqStateHolder.update {
                it.copy(context = listeningContext, eqEnabled = eqEnabled)
            }
        }

        updateFilterButtonStyles()
        updateSortButtonUi()
        updateEqModeUi(eqEnabled, listeningContext)

        val cached = HeadphoneRepository.cachedHeadphonesOrNull()
        if (cached != null && cached.isNotEmpty()) {
            allHeadphones = cached
            isLoadingCatalog = false
            applyLoadedCatalog(ctx, cached)
            return
        }

        isLoadingCatalog = true
        binding.tab1TvEmptyList.visibility = View.GONE
        renderHeadphonePhoto(currentState.selectedHeadphone)

        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = HeadphoneRepository.loadHeadphonesAsync(appCtx)
            if (_binding == null) return@launch
            allHeadphones = loaded
            isLoadingCatalog = false
            applyLoadedCatalog(appCtx, loaded)
        }
    }

    private fun applyLoadedCatalog(ctx: Context, loaded: List<HeadphoneProfile>) {
        val currentState = EqStateHolder.state.value
        val savedId = HeadphoneRepository.getSavedHeadphoneId(ctx)
        val selected = currentState.selectedHeadphone
            ?.takeIf { active -> loaded.any { it.id == active.id } }
            ?: savedId?.let { id -> loaded.firstOrNull { it.id == id } }
            ?: loaded.firstOrNull()

        EqStateHolder.update { latest ->
            val resolvedSelected = latest.selectedHeadphone
                ?.takeIf { active -> loaded.any { it.id == active.id } }
                ?: selected
            val shouldLoadDefaultCurve = !latest.hasUserEditedCustomEq &&
                latest.proOffsets.contentEquals(EqUiState.DEFAULT_PRO_OFFSETS)
            latest.withSelectedHeadphone(
                headphone = resolvedSelected,
                applyCurveToCustom = shouldLoadDefaultCurve
            ).copy(headphones = loaded)
        }

        if (selected != null && savedId == null) {
            HeadphoneRepository.saveSelectedHeadphoneId(ctx, selected.id)
        }

        renderHeadphonePhoto(EqStateHolder.state.value.selectedHeadphone)
        scheduleFilterRefresh(debounceMs = 0L)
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
                    scheduleFilterRefresh(debounceMs = 0L)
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
            scheduleFilterRefresh(debounceMs = 0L)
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
                scheduleFilterRefresh(debounceMs = SEARCH_DEBOUNCE_MS)
            }
        }

        binding.tab1EtSearch.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(view)
                scheduleFilterRefresh(debounceMs = 0L)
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
        EqStateHolder.update { it.withSelectedHeadphone(headphone, applyCurveToCustom = true) }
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

    private fun scheduleFilterRefresh(debounceMs: Long) {
        filterJob?.cancel()
        val source = allHeadphones
        if (source.isEmpty()) {
            headphoneAdapter.submitData(emptyList(), EqStateHolder.state.value.selectedHeadphone?.id)
            binding.tab1TvEmptyList.visibility = if (isLoadingCatalog) View.GONE else View.VISIBLE
            return
        }

        val querySnapshot = currentQuery
        val filterSnapshot = currentFilter
        val sortSnapshot = currentSort
        val shouldDebounce = debounceMs > 0L && source.size > DEBOUNCE_THRESHOLD

        filterJob = viewLifecycleOwner.lifecycleScope.launch {
            if (shouldDebounce) {
                delay(debounceMs)
            }
            val filtered = withContext(Dispatchers.Default) {
                HeadphoneRepository.filterAndSort(
                    source = source,
                    query = querySnapshot,
                    filter = filterSnapshot,
                    sort = sortSnapshot
                )
            }
            if (_binding == null) return@launch
            val activeId = EqStateHolder.state.value.selectedHeadphone?.id
            headphoneAdapter.submitData(filtered, activeId)
            binding.tab1TvEmptyList.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        }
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
        filterJob?.cancel()
        filterJob = null
        activeToast?.cancel()
        activeToast = null
        renderedPhotoHeadphoneId = null
        _binding = null
    }

    companion object {
        private const val KEY_FILTER = "tab1_filter"
        private const val KEY_SORT = "tab1_sort"
        private const val DEBOUNCE_THRESHOLD = 200
        private const val SEARCH_DEBOUNCE_MS = 180L
    }
}
