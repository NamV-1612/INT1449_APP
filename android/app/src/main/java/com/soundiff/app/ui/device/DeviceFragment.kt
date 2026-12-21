package com.soundiff.app.ui.device

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.soundiff.app.MainActivity
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.HeadphoneFilter
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.HeadphoneSort
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.databinding.FragmentDeviceBinding
import com.soundiff.app.ui.common.StudioMotion
import com.soundiff.app.ui.common.StudioToast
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
    private var lastRenderedContext: ListeningContext? = null
    private var activeDragMaxShift = 0f
    private var statePersistJob: Job? = null
    private var filterJob: Job? = null

    private val heroAnimators = mutableListOf<Animator>()
    private var statusDotAnimator: ObjectAnimator? = null

    private val finderBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            setFinderExpanded(expanded = false, animate = true)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDeviceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tab1IvPhoto.clipToOutline = false
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, finderBackCallback)

        restoreUiFilterState(savedInstanceState)
        setupHeadphoneList()
        loadInitialHeadphoneState()
        setupControls()
        observeEqState()
        startHeroAnimations()
        (activity as? MainActivity)?.let { main ->
            main.attachFinderOverlaySheet(binding.tab1FinderSheet) {
                setFinderExpanded(expanded = false, animate = true)
            }
            main.observeDockHeight(::applyDockMetrics)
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
            setHasFixedSize(true)
            setItemViewCacheSize(12)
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
        StudioMotion.attachPressFeedback(
            binding.tab1BtnSort,
            binding.tab1BtnCloseFinder,
            scaleDown = 0.95f
        )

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

        attachPeekDragHandler()
        attachFinderSheetDragHandler()

        profileButtons().forEach { (button, contextMode, labelRes) ->
            StudioMotion.attachPressFeedback(button, scaleDown = 0.95f)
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

    private fun attachPeekDragHandler() {
        binding.tab1DrawerPeek.onDragStart = {
            binding.tab1FinderSheet.animate().cancel()
            binding.tab1DrawerPeek.animate().cancel()
            activeDragMaxShift = computeExactPeekShiftPx()
            binding.tab1FinderSheet.visibility = View.VISIBLE
            binding.tab1FinderSheet.alpha = 1f
            binding.tab1FinderSheet.translationY = activeDragMaxShift
            (activity as? MainActivity)?.beginFinderDrag()
        }
        binding.tab1DrawerPeek.onDragDelta = { deltaY ->
            val maxShift = activeDragMaxShift.coerceAtLeast(1f)
            applyFinderDragTranslation(maxShift + deltaY, maxShift)
        }
        binding.tab1DrawerPeek.onDragEnd = { vy ->
            val maxShift = activeDragMaxShift.coerceAtLeast(1f)
            val sheetY = binding.tab1FinderSheet.translationY
            val shouldExpand = sheetY < maxShift * 0.82f || vy < -450f
            setFinderExpanded(
                expanded = shouldExpand,
                animate = true,
                fromCurrentTranslation = true
            )
        }
    }

    private fun attachFinderSheetDragHandler() {
        binding.tab1FinderSheet.scrollableChild = binding.tab1RvHeadphones
        binding.tab1FinderSheet.onDragStart = {
            binding.tab1FinderSheet.animate().cancel()
            binding.tab1DrawerPeek.animate().cancel()
            activeDragMaxShift = computeExactPeekShiftPx()
            (activity as? MainActivity)?.beginFinderDrag()
        }
        binding.tab1FinderSheet.onDragDelta = { deltaY ->
            val maxShift = activeDragMaxShift.coerceAtLeast(1f)
            applyFinderDragTranslation(deltaY, maxShift)
        }
        binding.tab1FinderSheet.onDragEnd = { vy ->
            val maxShift = activeDragMaxShift.coerceAtLeast(1f)
            val sheetY = binding.tab1FinderSheet.translationY
            val shouldCollapse = sheetY > maxShift * 0.20f || vy > 450f
            setFinderExpanded(
                expanded = !shouldCollapse,
                animate = true,
                fromCurrentTranslation = true
            )
        }
    }

    private fun applyFinderDragTranslation(translationY: Float, maxShift: Float) {
        val clamped = translationY.coerceIn(0f, maxShift)
        val openFraction = if (maxShift > 0f) (1f - clamped / maxShift).coerceIn(0f, 1f) else 0f
        binding.tab1FinderSheet.translationY = clamped
        binding.tab1DrawerPeek.alpha = (1f - openFraction * 1.85f).coerceIn(0f, 1f)
        (activity as? MainActivity)?.setFinderOverlayProgress(openFraction)
    }

    private fun setFinderExpanded(
        expanded: Boolean,
        animate: Boolean,
        fromCurrentTranslation: Boolean = false
    ) {
        isFinderExpanded = expanded
        updateBackCallbackState()

        val mainActivity = activity as? MainActivity
        val scrim = binding.tab1FinderScrim
        val sheet = binding.tab1FinderSheet
        val peek = binding.tab1DrawerPeek

        scrim.animate().cancel()
        sheet.animate().cancel()
        peek.animate().cancel()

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
            sheet.alpha = 1f
            peek.alpha = if (expanded) 0f else 1f
            if (!expanded) mainActivity?.finishFinderOverlayHide()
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

            peek.animate()
                .setStartDelay(0L)
                .setListener(null)
                .alpha(0f)
                .setDuration(140L)
                .setInterpolator(StudioMotion.EASE_OUT)
                .start()

            sheet.visibility = View.VISIBLE
            sheet.alpha = 1f
            if (fromCurrentTranslation && sheet.height > 0) {
                val maxShift = computeExactPeekShiftPx().coerceAtLeast(1f)
                val remaining = (sheet.translationY / maxShift).coerceIn(0.25f, 1f)
                sheet.animate()
                    .withLayer()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration((FINDER_OPEN_MS * remaining).toLong().coerceAtLeast(140L))
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .setListener(null)
                    .start()
            } else {
                sheet.doOnPreDraw {
                    if (_binding == null || !isFinderExpanded) return@doOnPreDraw
                    sheet.translationY = computeExactPeekShiftPx()
                    sheet.animate()
                        .withLayer()
                        .translationY(0f)
                        .alpha(1f)
                        .setDuration(FINDER_OPEN_MS)
                        .setInterpolator(StudioMotion.EASE_OUT)
                        .setListener(null)
                        .start()
                }
            }
        } else {
            if (sheet.visibility != View.VISIBLE) {
                peek.alpha = 1f
                mainActivity?.finishFinderOverlayHide()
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

            val targetOffset = computeExactPeekShiftPx()
            val remaining = if (fromCurrentTranslation && targetOffset > 0f) {
                ((targetOffset - sheet.translationY) / targetOffset).coerceIn(0.25f, 1f)
            } else {
                1f
            }
            val duration = (FINDER_CLOSE_MS * remaining).toLong().coerceAtLeast(130L)
            if (!fromCurrentTranslation) {
                peek.alpha = 0f
            }
            peek.animate()
                .alpha(1f)
                .setStartDelay(if (fromCurrentTranslation) 0L else 70L)
                .setDuration(if (fromCurrentTranslation) duration else (duration * 0.85f).toLong().coerceAtLeast(110L))
                .setInterpolator(StudioMotion.EASE_OUT)
                .start()

            sheet.animate()
                .withLayer()
                .translationY(targetOffset)
                .setDuration(duration)
                .setInterpolator(StudioMotion.EASE_OUT)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (_binding != null && !isFinderExpanded) {
                            sheet.visibility = View.GONE
                            sheet.translationY = 0f
                            sheet.alpha = 1f
                            peek.alpha = 1f
                            mainActivity?.finishFinderOverlayHide()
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
                AudioEngine.getInstance(requireContext()).refreshOutputDeviceWarning()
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

    private fun applyDockMetrics(dockHeightPx: Int, navHeightWithMarginPx: Int) {
        val b = _binding ?: return
        val density = resources.displayMetrics.density
        if (dockHeightPx > 0) {
            val extraGap = (10f * density).toInt()
            val desiredBottom = dockHeightPx + extraGap
            val body = b.tab1PeekBody
            if (body.paddingBottom != desiredBottom) {
                body.setPadding(body.paddingLeft, body.paddingTop, body.paddingRight, desiredBottom)
            }
        }
        if (navHeightWithMarginPx > 0) {
            val listGap = navHeightWithMarginPx + (10f * density).toInt()
            val lp = b.tab1ListContainer.layoutParams as? ViewGroup.MarginLayoutParams
            if (lp != null && lp.bottomMargin != listGap) {
                lp.bottomMargin = listGap
                b.tab1ListContainer.layoutParams = lp
            }
        }
    }

    private fun computeExactPeekShiftPx(): Float {
        val sheet = _binding?.tab1FinderSheet ?: return computeFinderPeekShiftPx()
        val peek = _binding?.tab1DrawerPeek ?: return computeFinderPeekShiftPx()
        if (peek.height <= 0) return computeFinderPeekShiftPx()

        val peekLoc = IntArray(2)
        peek.getLocationOnScreen(peekLoc)

        val main = activity as? MainActivity
        val restSheetTopY = when {
            sheet.height > 0 && (sheet.parent as? View)?.let { it.height > 0 } == true -> {
                val host = sheet.parent as View
                val hostLoc = IntArray(2)
                host.getLocationOnScreen(hostLoc)
                hostLoc[1] + host.height - sheet.height
            }
            main != null -> main.rootBottomOnScreenPx() - main.finderOverlayHeightPx()
            else -> return computeFinderPeekShiftPx()
        }
        return (peekLoc[1] - restSheetTopY).toFloat()
            .coerceAtLeast(160f * resources.displayMetrics.density)
    }

    private fun computeFinderPeekShiftPx(): Float {
        val sheetH = _binding?.tab1FinderSheet?.height?.takeIf { it > 0 }
            ?: (activity as? MainActivity)?.finderOverlayHeightPx()
            ?: (resources.displayMetrics.heightPixels * 0.76f).toInt()
        val peekH = _binding?.tab1DrawerPeek?.height?.takeIf { it > 0 }
            ?: (236f * resources.displayMetrics.density).toInt()
        return (sheetH - peekH).coerceAtLeast((160f * resources.displayMetrics.density).toInt()).toFloat()
    }

    private fun renderHeadphonePhoto(headphone: HeadphoneProfile?) {
        val targetId = headphone?.id
        if (renderedPhotoHeadphoneId == targetId && targetId != null) return
        val shouldAnimate = renderedPhotoHeadphoneId != null
        renderedPhotoHeadphoneId = targetId
        val drawableRes = if (headphone == null) {
            R.drawable.hp_iem
        } else {
            HeadphoneRepository.defaultDrawableForType(headphone.type)
        }
        binding.tab1IvPhoto.setImageResource(drawableRes)
        if (shouldAnimate) {
            binding.tab1IvPhoto.animateColorReveal(durationMs = 560L)
            animateHeroPhotoSwap()
        }
    }

    private fun animateHeroPhotoSwap() {
        val iv = _binding?.tab1IvPhoto ?: return
        iv.animate().cancel()
        iv.scaleX = 0.97f
        iv.scaleY = 0.97f
        iv.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(420L)
            .setInterpolator(StudioMotion.EASE_OUT)
            .start()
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
        val isHeadphoneConnected = !speakerWarning
        val statusRes = when {
            eqEnabled && isHeadphoneConnected -> R.string.tab1_status_auto_eq
            eqEnabled && !isHeadphoneConnected -> R.string.tab1_status_disconnected_auto_eq
            !eqEnabled && isHeadphoneConnected -> R.string.tab1_status_original
            else -> R.string.tab1_status_disconnected_original
        }
        binding.tab1TvStatus.setText(statusRes)
        binding.tab1SpeakerWarn.visibility = if (speakerWarning) View.VISIBLE else View.GONE

        val ctx = requireContext()
        val dotColor = if (eqEnabled && isHeadphoneConnected) {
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

        val contextChanged = lastRenderedContext != null && lastRenderedContext != activeContext
        lastRenderedContext = activeContext

        val selectedBorder = ContextCompat.getColor(ctx, R.color.studio_sel_border)
        profileButtons().forEach { (button, contextMode, _) ->
            button.isEnabled = eqEnabled
            button.elevation = 0f
            button.stateListAnimator = null
            val isSelected = contextMode == activeContext
            when {
                eqEnabled && isSelected -> {
                    button.alpha = 1f
                    button.backgroundTintList = ColorStateList.valueOf(accent)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(selectedBorder)
                    button.setTextColor(white)
                    button.iconTint = ColorStateList.valueOf(white)
                    if (contextChanged) {
                        button.animate().setListener(null).cancel()
                        button.scaleX = 0.94f
                        button.scaleY = 0.94f
                        button.animate()
                            .scaleX(1.03f)
                            .scaleY(1.03f)
                            .setDuration(130L)
                            .setInterpolator(StudioMotion.EASE_OUT)
                            .withEndAction {
                                if (!button.isAttachedToWindow) return@withEndAction
                                button.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(150L)
                                    .setInterpolator(StudioMotion.SPRING)
                                    .start()
                            }
                            .start()
                    }
                }
                eqEnabled -> {
                    button.alpha = 1f
                    button.backgroundTintList = ColorStateList.valueOf(ctxBg)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                }
                isSelected -> {
                    button.alpha = 0.88f
                    button.backgroundTintList = ColorStateList.valueOf(lockedTrack)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                }
                else -> {
                    button.alpha = 0.44f
                    button.backgroundTintList = ColorStateList.valueOf(ctxBg)
                    button.strokeWidth = strokePx
                    button.strokeColor = ColorStateList.valueOf(ctxBorder)
                    button.setTextColor(textMuted)
                    button.iconTint = ColorStateList.valueOf(textMuted)
                }
            }
        }
        if (contextChanged && eqEnabled) {
            binding.tab1PhotoSlot.animate().setListener(null).cancel()
            binding.tab1PhotoSlot.animate()
                .scaleX(1.04f)
                .scaleY(1.04f)
                .setDuration(140L)
                .setInterpolator(StudioMotion.EASE_OUT)
                .withEndAction {
                    val slot = _binding?.tab1PhotoSlot ?: return@withEndAction
                    slot.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(StudioMotion.SPRING)
                        .start()
                }
                .start()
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
            button.elevation = 0f
            button.stateListAnimator = null
        }
    }

    private fun updateSortButtonUi() {
        val descRes = when (currentSort) {
            HeadphoneSort.DEFAULT -> R.string.tab1_sort_default
            HeadphoneSort.NAME_AZ -> R.string.tab1_sort_az
            HeadphoneSort.NAME_ZA -> R.string.tab1_sort_za
        }
        binding.tab1BtnSort.contentDescription = getString(descRes)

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
        StudioToast.show(requireContext(), message)
    }

    override fun onDestroyView() {
        (activity as? MainActivity)?.let { main ->
            main.observeDockHeight(null)
            main.detachFinderOverlaySheet(binding.tab1FinderSheet)
        }
        finderBackCallback.isEnabled = false
        stopHeroAnimations()
        binding.tab1FinderScrim.animate().cancel()
        binding.tab1FinderSheet.animate().cancel()
        filterJob?.cancel()
        filterJob = null
        activeToast?.cancel()
        activeToast = null
        renderedPhotoHeadphoneId = null
        lastRenderedContext = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val KEY_FILTER = "tab1_filter"
        private const val KEY_SORT = "tab1_sort"
        private const val KEY_FINDER_EXPANDED = "tab1_finder_expanded"
        private const val DEBOUNCE_THRESHOLD = 200
        private const val SEARCH_DEBOUNCE_MS = 180L
        private const val FINDER_OPEN_MS = 260L
        private const val FINDER_CLOSE_MS = 210L
    }
}
