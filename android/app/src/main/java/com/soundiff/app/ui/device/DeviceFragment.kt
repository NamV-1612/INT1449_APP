package com.soundiff.app.ui.device

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.soundiff.app.MainActivity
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
import java.text.NumberFormat

/**
 * Tab 1 (Device) — Soft Stone Studio Hero Showcase + expandable Wave Finder Sheet.
 */
class DeviceFragment : Fragment() {

    private var _binding: FragmentDeviceBinding? = null
    private val binding get() = _binding!!

    private lateinit var headphoneAdapter: HeadphoneAdapter
    private var allHeadphones: List<HeadphoneProfile> = emptyList()
    private var currentFilter: HeadphoneFilter = HeadphoneFilter.ALL
    private var currentSort: HeadphoneSort = HeadphoneSort.DEFAULT
    private var currentQuery: String = ""
    private var isFinderExpanded: Boolean = false
    private var activeToast: Toast? = null
    private var isUpdatingSwitchUi = false
    private var isLoadingCatalog = false
    private var renderedPhotoHeadphoneId: String? = null
    private var statePersistJob: Job? = null
    private var filterJob: Job? = null

    private val heroAnimators = mutableListOf<Animator>()
    private var statusDotAnimator: ObjectAnimator? = null

    private val finderBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            setFinderExpanded(expanded = false, animate = true)
        }
    }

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
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, finderBackCallback)

        restoreUiFilterState(savedInstanceState)
        setupHeadphoneList()
        loadInitialHeadphoneState()
        setupControls()
        observeEqState()
        startHeroAnimations()
        (activity as? MainActivity)?.attachFinderOverlaySheet(binding.tab1FinderSheet) {
            setFinderExpanded(expanded = false, animate = true)
        }
        setFinderExpanded(expanded = isFinderExpanded, animate = false)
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
        updateEqModeUi(currentState.eqEnabled, currentState.context, currentState.speakerWarning)

        binding.tab1SwitchEq.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSwitchUi) return@setOnCheckedChangeListener
            HeadphoneRepository.saveEqEnabled(requireContext(), isChecked)
            EqStateHolder.update { it.copy(eqEnabled = isChecked) }
            val msgRes = if (isChecked) R.string.tab1_toast_eq_on else R.string.tab1_toast_eq_off
            showToast(getString(msgRes))
        }
    }

    override fun onResume() {
        super.onResume()
        updateBackCallbackState()
    }

    override fun onPause() {
        finderBackCallback.isEnabled = false
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FILTER, currentFilter.name)
        outState.putString(KEY_SORT, currentSort.name)
        outState.putBoolean(KEY_FINDER_EXPANDED, isFinderExpanded)
    }

    private fun restoreUiFilterState(savedInstanceState: Bundle?) {
        val savedFilter = savedInstanceState?.getString(KEY_FILTER)
        currentFilter = HeadphoneFilter.entries.firstOrNull { it.name == savedFilter } ?: HeadphoneFilter.ALL

        val savedSort = savedInstanceState?.getString(KEY_SORT)
        currentSort = HeadphoneSort.entries.firstOrNull { it.name == savedSort } ?: HeadphoneSort.DEFAULT

        isFinderExpanded = savedInstanceState?.getBoolean(KEY_FINDER_EXPANDED, false) ?: false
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
        updateEqModeUi(eqEnabled, listeningContext, currentState.speakerWarning)

        val cached = HeadphoneRepository.cachedHeadphonesOrNull()
        if (cached != null && cached.isNotEmpty()) {
            allHeadphones = cached
            isLoadingCatalog = false
            updateCatalogCountUi(cached.size)
            applyLoadedCatalog(ctx, cached)
            return
        }

        isLoadingCatalog = true
        binding.tab1TvEmptyList.visibility = View.GONE
        binding.tab1TvFinderSub.setText(R.string.tab1_loading_catalog)
        renderHeadphonePhoto(currentState.selectedHeadphone)

        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = HeadphoneRepository.loadHeadphonesAsync(appCtx)
            if (_binding == null) return@launch
            allHeadphones = loaded
            isLoadingCatalog = false
            updateCatalogCountUi(loaded.size)
            applyLoadedCatalog(appCtx, loaded)
        }
    }

    private fun updateCatalogCountUi(count: Int) {
        if (count <= 0) {
            binding.tab1TvPeekHint.setText(R.string.tab1_search_hint)
            binding.tab1TvFinderSub.setText(R.string.tab1_loading_catalog)
            return
        }
        val locale = resources.configuration.locales[0]
        val formatted = NumberFormat.getIntegerInstance(locale).format(count)
        binding.tab1TvPeekHint.text = getString(R.string.tab1_find_peek_fmt, formatted)
        binding.tab1TvFinderSub.text = getString(R.string.tab1_finder_sub_fmt, formatted)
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

        val openFinderListener = View.OnClickListener {
            setFinderExpanded(expanded = true, animate = true)
        }
        binding.tab1DrawerPeek.setOnClickListener(openFinderListener)
        binding.tab1PeekSearchBox.setOnClickListener(openFinderListener)
        binding.tab1BtnOpenFinder.setOnClickListener(openFinderListener)

        val closeFinderListener = View.OnClickListener {
            setFinderExpanded(expanded = false, animate = true)
        }
        binding.tab1FinderScrim.setOnClickListener(closeFinderListener)
        binding.tab1BtnCloseFinder.setOnClickListener(closeFinderListener)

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

    private fun setFinderExpanded(expanded: Boolean, animate: Boolean) {
        isFinderExpanded = expanded
        updateBackCallbackState()

        val mainActivity = activity as? MainActivity
        val scrim = binding.tab1FinderScrim
        val sheet = binding.tab1FinderSheet

        scrim.animate().cancel()
        sheet.animate().cancel()

        if (!expanded) {
            hideKeyboard(binding.tab1EtSearch)
        }

        if (mainActivity != null) {
            scrim.visibility = View.GONE
            mainActivity.setFinderOverlayVisible(visible = expanded, animate = animate)
        }

        if (!animate) {
            val targetVisibility = if (expanded) View.VISIBLE else View.GONE
            if (mainActivity == null) {
                scrim.visibility = targetVisibility
                scrim.alpha = if (expanded) 1f else 0f
            }
            sheet.visibility = targetVisibility
            sheet.translationY = 0f
            return
        }

        if (expanded) {
            if (mainActivity == null) {
                scrim.alpha = 0f
                scrim.visibility = View.VISIBLE
                scrim.animate()
                    .alpha(1f)
                    .setDuration(FINDER_OPEN_MS)
                    .setListener(null)
                    .start()
            }

            val startOffset = (resources.displayMetrics.heightPixels * 0.55f).coerceAtLeast(320f)
            sheet.translationY = startOffset
            sheet.visibility = View.VISIBLE
            sheet.animate()
                .translationY(0f)
                .setDuration(FINDER_OPEN_MS)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .setListener(null)
                .start()
        } else {
            if (sheet.visibility != View.VISIBLE) {
                if (mainActivity == null) scrim.visibility = View.GONE
                return
            }
            if (mainActivity == null) {
                scrim.animate()
                    .alpha(0f)
                    .setDuration(FINDER_CLOSE_MS)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            if (_binding != null && !isFinderExpanded) {
                                scrim.visibility = View.GONE
                            }
                        }
                    })
                    .start()
            }

            val targetOffset = (sheet.height.takeIf { it > 0 }?.toFloat()
                ?: (resources.displayMetrics.heightPixels * 0.7f))
            sheet.animate()
                .translationY(targetOffset)
                .setDuration(FINDER_CLOSE_MS)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (_binding != null && !isFinderExpanded) {
                            sheet.visibility = View.GONE
                            sheet.translationY = 0f
                        }
                    }
                })
                .start()
        }
    }

    private fun updateBackCallbackState() {
        finderBackCallback.isEnabled = isResumed && isFinderExpanded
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
                    updateEqModeUi(state.eqEnabled, state.context, state.speakerWarning)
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
        setFinderExpanded(expanded = false, animate = true)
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

    private fun updateEqModeUi(
        eqEnabled: Boolean,
        activeContext: ListeningContext,
        speakerWarning: Boolean
    ) {
        val statusRes = if (eqEnabled) R.string.tab1_status_auto_eq else R.string.tab1_status_original
        binding.tab1TvStatus.setText(statusRes)

        val ctx = requireContext()
        val dotColor = if (eqEnabled && !speakerWarning) {
            ContextCompat.getColor(ctx, R.color.studio_dot_green)
        } else {
            ContextCompat.getColor(ctx, R.color.studio_dot_warn)
        }
        binding.tab1StatusDot.backgroundTintList = ColorStateList.valueOf(dotColor)
        updateStatusDotPulse(shouldPulse = eqEnabled)

        binding.tab1TvEnvLabel.alpha = if (eqEnabled) 1f else 0.55f

        val density = resources.displayMetrics.density
        val accent = ContextCompat.getColor(ctx, R.color.studio_accent)
        val white = ContextCompat.getColor(ctx, R.color.white)
        val textMuted = ContextCompat.getColor(ctx, R.color.studio_text_muted)
        val ctxBg = ContextCompat.getColor(ctx, R.color.studio_ctx_bg)
        val ctxBorder = ContextCompat.getColor(ctx, R.color.studio_ctx_border)
        val lockedTrack = ContextCompat.getColor(ctx, R.color.studio_track)
        val strokePx = (1f * density).toInt().coerceAtLeast(1)

        profileButtons().forEach { (button, contextMode, _) ->
            button.isEnabled = eqEnabled
            val isSelected = contextMode == activeContext
            when {
                eqEnabled && isSelected -> {
                    button.alpha = 1f
                    button.backgroundTintList = ColorStateList.valueOf(accent)
                    button.strokeWidth = 0
                    button.setTextColor(white)
                    button.iconTint = ColorStateList.valueOf(white)
                    button.elevation = 4f * density
                }
                eqEnabled -> {
                    button.alpha = 1f
                    button.backgroundTintList = ColorStateList.valueOf(ctxBg)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                    button.elevation = 0f
                }
                isSelected -> {
                    button.alpha = 0.88f
                    button.backgroundTintList = ColorStateList.valueOf(lockedTrack)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                    button.elevation = 0f
                }
                else -> {
                    button.alpha = 0.44f
                    button.backgroundTintList = ColorStateList.valueOf(ctxBg)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                    button.elevation = 0f
                }
            }
        }
    }

    private fun updateFilterButtonStyles() {
        val ctx = requireContext()
        val activeBg = ContextCompat.getColor(ctx, R.color.studio_pill_active_bg)
        val activeText = ContextCompat.getColor(ctx, R.color.white)
        val mutedText = ContextCompat.getColor(ctx, R.color.studio_text_muted)
        val density = resources.displayMetrics.density

        filterButtons().forEach { (button, filterMode) ->
            val isSelected = filterMode == currentFilter
            button.backgroundTintList = ColorStateList.valueOf(if (isSelected) activeBg else Color.TRANSPARENT)
            button.setTextColor(if (isSelected) activeText else mutedText)
            button.elevation = if (isSelected) 2f * density else 0f
        }
    }

    private fun updateSortButtonUi() {
        val textRes = if (currentSort == HeadphoneSort.NAME_ZA) {
            R.string.tab1_btn_sort_za
        } else {
            R.string.tab1_btn_sort_az
        }
        binding.tab1BtnSort.setText(textRes)

        val ctx = requireContext()
        val isActive = currentSort != HeadphoneSort.DEFAULT
        val bgColor = ContextCompat.getColor(
            ctx,
            if (isActive) R.color.studio_accent else R.color.studio_card_soft
        )
        val fgColor = ContextCompat.getColor(
            ctx,
            if (isActive) R.color.white else R.color.studio_text
        )
        binding.tab1BtnSort.backgroundTintList = ColorStateList.valueOf(bgColor)
        binding.tab1BtnSort.setTextColor(fgColor)
        binding.tab1BtnSort.iconTint = ColorStateList.valueOf(fgColor)
    }

    private fun startHeroAnimations() {
        stopHeroAnimations()
        val density = resources.displayMetrics.density

        val floatAnim = ObjectAnimator.ofFloat(binding.tab1PhotoSlot, View.TRANSLATION_Y, 0f, -6f * density).apply {
            duration = 3800L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        val innerHalo = ObjectAnimator.ofPropertyValuesHolder(
            binding.tab1HeroRingInner,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.05f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.05f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 0.85f)
        ).apply {
            duration = 3600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        val outerHalo = ObjectAnimator.ofPropertyValuesHolder(
            binding.tab1HeroRingOuter,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.02f, 1.11f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.02f, 1.11f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.25f, 0.52f)
        ).apply {
            duration = 4600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        heroAnimators += listOf(floatAnim, innerHalo, outerHalo)
    }

    private fun updateStatusDotPulse(shouldPulse: Boolean) {
        if (shouldPulse) {
            if (statusDotAnimator?.isRunning == true) return
            statusDotAnimator = ObjectAnimator.ofPropertyValuesHolder(
                binding.tab1StatusDot,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.32f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.32f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 1.0f, 0.62f)
            ).apply {
                duration = 2400L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
        } else {
            statusDotAnimator?.cancel()
            statusDotAnimator = null
            binding.tab1StatusDot.scaleX = 1f
            binding.tab1StatusDot.scaleY = 1f
            binding.tab1StatusDot.alpha = 1f
        }
    }

    private fun stopHeroAnimations() {
        heroAnimators.forEach { it.cancel() }
        heroAnimators.clear()
        statusDotAnimator?.cancel()
        statusDotAnimator = null
    }

    private fun profileButtons(): List<Triple<MaterialButton, ListeningContext, Int>> = listOf(
        Triple(binding.tab1BtnProfileCustom, ListeningContext.CUSTOM, R.string.tab1_profile_custom),
        Triple(binding.tab1BtnProfileNight, ListeningContext.NIGHT, R.string.tab1_profile_night),
        Triple(binding.tab1BtnProfileStreet, ListeningContext.STREET, R.string.tab1_profile_street),
        Triple(binding.tab1BtnProfileFps, ListeningContext.FPS, R.string.tab1_profile_fps)
    )

    private fun filterButtons(): List<Pair<MaterialButton, HeadphoneFilter>> = listOf(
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
        (activity as? MainActivity)?.detachFinderOverlaySheet(binding.tab1FinderSheet)
        finderBackCallback.isEnabled = false
        stopHeroAnimations()
        binding.tab1FinderScrim.animate().cancel()
        binding.tab1FinderSheet.animate().cancel()
        filterJob?.cancel()
        filterJob = null
        activeToast?.cancel()
        activeToast = null
        renderedPhotoHeadphoneId = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val KEY_FILTER = "tab1_filter"
        private const val KEY_SORT = "tab1_sort"
        private const val KEY_FINDER_EXPANDED = "tab1_finder_expanded"
        private const val DEBOUNCE_THRESHOLD = 200
        private const val SEARCH_DEBOUNCE_MS = 180L
        private const val FINDER_OPEN_MS = 240L
        private const val FINDER_CLOSE_MS = 200L
    }
}
