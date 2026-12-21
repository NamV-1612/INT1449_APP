package com.soundiff.app

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.AudioEngineStatus
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.databinding.ActivityMainBinding
import com.soundiff.app.ui.common.PlayerDrawerBottomSheet
import com.soundiff.app.ui.common.StudioMotion
import com.soundiff.app.ui.device.DeviceFragment
import com.soundiff.app.ui.eq.EqFragment
import com.soundiff.app.ui.presets.PresetsFragment
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var audioEngine: AudioEngine

    private data class IslandTab(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView
    )

    private data class ModalEntry(
        val id: Int,
        val view: View,
        val isShortBottomModal: Boolean,
        val cancelable: Boolean,
        val onDismiss: (() -> Unit)?
    )

    private lateinit var islandTabs: List<IslandTab>
    private var selectedTabIndex = 0
    private var isPagerInitialized = false
    private var isPillAnimating = false
    private var currentImeBottomPx = 0
    private var isSeekingMiniPlayback = false
    private var isTab1FinderOpen = false
    private var onOverlayDismissRequested: (() -> Unit)? = null
    private var onDockHeightChanged: ((Int, Int) -> Unit)? = null
    private var brandPulseAnimator: ObjectAnimator? = null
    private var studioToastDismissRunnable: Runnable? = null
    private val activeModalStack = mutableListOf<ModalEntry>()
    private var nextModalId = 1

    private val modalBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            val top = activeModalStack.lastOrNull() ?: return
            if (top.cancelable) {
                dismissWaveModal(top.id)
            }
        }
    }

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            audioEngine.onHostForeground()
        }

    private val pickLocalAudioLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            val name = resolveDisplayName(uri)
            audioEngine.playUri(uri, name)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        WindowCompat.setDecorFitsSystemWindows(window, false)
        audioEngine = AudioEngine.getInstance(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopBar()
        setupPager(savedInstanceState)
        setupGlobalMiniPlayer()
        setupUnifiedModalHost()
        setupModalImeClearance()
        observeGlobalAudioState()
        binding.bottomDock.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            notifyDockMetrics(view.height)
        }
    }

    override fun onStart() {
        super.onStart()
        ensureNotificationPermissionAndStartService()
    }

    private fun ensureNotificationPermissionAndStartService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                audioEngine.onHostForeground()
                return
            }
            val prefs = getSharedPreferences("soundiff_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("asked_notif_perm", false)) {
                prefs.edit().putBoolean("asked_notif_perm", true).apply()
                binding.rootContainer.post {
                    if (!isDestroyed && !isFinishing) {
                        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                return
            }
        }
        audioEngine.onHostForeground()
    }

    private fun setupUnifiedModalHost() {
        onBackPressedDispatcher.addCallback(this, modalBackCallback)
        binding.globalModalScrim.setOnClickListener {
            val top = activeModalStack.lastOrNull() ?: return@setOnClickListener
            if (top.cancelable) {
                dismissWaveModal(top.id)
            }
        }
    }

    private fun setupModalImeClearance() {
        // With decorFitsSystemWindows=false + adjustResize, Android always dispatches accurate
        // IME insets without resizing rootContainer. We pad rootContainer only for systemBars
        // (so bottomDock, Tab 1/2/3, and AI & Preset stay pinned behind the keyboard), and lift
        // only short bottom-anchored modals (Đổi mã đồng bộ / Lưu cấu hình) above the keyboard.
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            if (v.paddingLeft != sysBars.left ||
                v.paddingTop != sysBars.top ||
                v.paddingRight != sysBars.right ||
                v.paddingBottom != sysBars.bottom
            ) {
                v.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            }

            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val effectiveImePx = (imeBottom - sysBars.bottom).coerceAtLeast(0)
            if (currentImeBottomPx != effectiveImePx) {
                currentImeBottomPx = effectiveImePx
                updateTopModalImeTranslation()
            }
            insets
        }
        ViewCompat.requestApplyInsets(binding.rootContainer)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val visibleRect = Rect()
            binding.rootContainer.viewTreeObserver.addOnGlobalLayoutListener {
                binding.rootContainer.getWindowVisibleDisplayFrame(visibleRect)
                val screenHeight = binding.rootContainer.rootView.height
                val navBottom = binding.rootContainer.paddingBottom
                val imeHeight = (screenHeight - visibleRect.bottom - navBottom).coerceAtLeast(0)
                val normalized = if (imeHeight > (120f * resources.displayMetrics.density)) imeHeight else 0
                if (currentImeBottomPx != normalized) {
                    currentImeBottomPx = normalized
                    updateTopModalImeTranslation()
                }
            }
        }
    }

    private fun computeTopModalShift(entry: ModalEntry): Float {
        if (!entry.isShortBottomModal || currentImeBottomPx <= 0) return 0f
        val hostH = binding.globalModalHost.height
        val viewH = entry.view.height
        if (hostH <= 0 || viewH <= 0) return -currentImeBottomPx.toFloat()
        val maxShift = (hostH - viewH).coerceAtLeast(0)
        return -currentImeBottomPx.coerceAtMost(maxShift).toFloat()
    }

    private fun updateTopModalImeTranslation() {
        val top = activeModalStack.lastOrNull() ?: return
        val view = top.view
        val targetShift = computeTopModalShift(top)
        if (view.translationY == targetShift) return
        view.animate().cancel()
        view.animate()
            .translationY(targetShift)
            .setDuration(190L)
            .setInterpolator(StudioMotion.EASE_OUT)
            .start()
    }

    private fun clearShellFocusAndHideIme() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        val focused = currentFocus ?: binding.mainContentShell.findFocus()
        if (focused != null) {
            imm?.hideSoftInputFromWindow(focused.windowToken, 0)
            focused.clearFocus()
        } else {
            imm?.hideSoftInputFromWindow(binding.rootContainer.windowToken, 0)
        }
    }

    fun showWaveModal(
        content: View,
        maxHeightFraction: Float? = null,
        cancelable: Boolean = true,
        onDismiss: (() -> Unit)? = null
    ): Int {
        clearShellFocusAndHideIme()
        val id = nextModalId++
        (content.parent as? ViewGroup)?.removeView(content)
        val screenH = resources.displayMetrics.heightPixels
        val height = if (maxHeightFraction != null) {
            (screenH * maxHeightFraction).toInt().coerceAtLeast(1)
        } else {
            ViewGroup.LayoutParams.WRAP_CONTENT
        }
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            height,
            Gravity.BOTTOM
        )
        content.isClickable = true
        content.isFocusable = true

        val entry = ModalEntry(
            id = id,
            view = content,
            isShortBottomModal = maxHeightFraction == null,
            cancelable = cancelable,
            onDismiss = onDismiss
        )
        activeModalStack.lastOrNull()?.view?.visibility = View.INVISIBLE
        activeModalStack.add(entry)
        modalBackCallback.isEnabled = true

        binding.globalModalHost.addView(content, params)
        binding.globalModalHost.visibility = View.VISIBLE
        binding.globalModalHost.isClickable = true
        binding.globalModalScrim.isClickable = true
        binding.globalModalScrim.isFocusable = true
        binding.globalModalScrim.setBackgroundColor(resolveScrimColor())

        val scrim = binding.globalModalScrim
        scrim.animate().cancel()
        if (scrim.visibility != View.VISIBLE) {
            scrim.alpha = 0f
            scrim.visibility = View.VISIBLE
            scrim.animate().alpha(1f).setDuration(220L).setListener(null).start()
        } else {
            scrim.alpha = 1f
        }

        val startOffset = (screenH * 0.42f).coerceAtLeast(220f)
        val targetShift = computeTopModalShift(entry)
        content.translationY = startOffset
        content.alpha = 0f
        content.animate().cancel()
        content.animate()
            .withLayer()
            .translationY(targetShift)
            .alpha(1f)
            .setDuration(250L)
            .setInterpolator(StudioMotion.EASE_OUT)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    updateTopModalImeTranslation()
                }
            })
            .start()
        content.doOnLayout {
            if (isWaveModalShowing(id) && currentImeBottomPx > 0) {
                updateTopModalImeTranslation()
            }
        }

        syncBackdropBlur()
        return id
    }

    fun isWaveModalShowing(id: Int): Boolean = activeModalStack.any { it.id == id }

    fun dismissWaveModal(id: Int) {
        val idx = activeModalStack.indexOfFirst { it.id == id }
        if (idx < 0) return
        val entry = activeModalStack.removeAt(idx)
        val isStackNowEmpty = activeModalStack.isEmpty()
        modalBackCallback.isEnabled = !isStackNowEmpty

        val wasTop = idx == activeModalStack.size
        if (!isStackNowEmpty && wasTop) {
            activeModalStack.last().view.visibility = View.VISIBLE
        }

        val view = entry.view
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        val modalFocus = view.findFocus()
        if (modalFocus != null) {
            imm?.hideSoftInputFromWindow(modalFocus.windowToken, 0)
            modalFocus.clearFocus()
        } else {
            imm?.hideSoftInputFromWindow(binding.globalModalHost.windowToken, 0)
        }
        binding.rootContainer.clearFocus()

        // Always update blur synchronously right away so it can NEVER get stuck!
        syncBackdropBlur()
        entry.onDismiss?.invoke()

        view.animate().cancel()

        if (isStackNowEmpty) {
            binding.globalModalScrim.isClickable = false
            binding.globalModalScrim.isFocusable = false
            binding.globalModalScrim.animate().cancel()
            binding.globalModalScrim.animate()
                .alpha(0f)
                .setDuration(180L)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (activeModalStack.isEmpty()) {
                            binding.globalModalScrim.visibility = View.GONE
                            binding.globalModalHost.visibility = View.GONE
                            syncBackdropBlur()
                        }
                    }
                })
                .start()
        }

        val exitOffset = view.height.takeIf { it > 0 }?.toFloat()
            ?: (resources.displayMetrics.heightPixels * 0.55f)
        view.animate()
            .withLayer()
            .translationY(exitOffset)
            .alpha(0.3f)
            .setDuration(195L)
            .setInterpolator(StudioMotion.EASE_OUT)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    binding.globalModalHost.removeView(view)
                    if (activeModalStack.isEmpty()) {
                        binding.globalModalHost.visibility = View.GONE
                        syncBackdropBlur()
                    }
                }
            })
            .start()
    }

    fun attachFinderOverlaySheet(sheet: View, onScrimClick: () -> Unit) {
        onOverlayDismissRequested = onScrimClick
        binding.globalOverlayDim.setOnClickListener { onOverlayDismissRequested?.invoke() }
        (sheet.parent as? ViewGroup)?.removeView(sheet)
        binding.globalSheetHost.removeAllViews()
        val sheetHeight = (resources.displayMetrics.heightPixels * 0.76f).toInt().coerceAtLeast(1)
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            sheetHeight,
            Gravity.BOTTOM
        )
        binding.globalSheetHost.addView(sheet, params)
    }

    fun detachFinderOverlaySheet(sheet: View) {
        if (sheet.parent === binding.globalSheetHost) {
            binding.globalSheetHost.removeView(sheet)
        }
        onOverlayDismissRequested = null
        setFinderOverlayVisible(visible = false, animate = false)
    }

    fun observeDockHeight(listener: ((Int, Int) -> Unit)?) {
        onDockHeightChanged = listener
        if (listener != null && binding.bottomDock.height > 0) {
            notifyDockMetrics(binding.bottomDock.height)
        }
    }

    private fun notifyDockMetrics(dockHeightPx: Int) {
        val navLp = binding.bottomNav.layoutParams as? ViewGroup.MarginLayoutParams
        val navHeightWithMargin = binding.bottomNav.height + (navLp?.bottomMargin ?: 0)
        onDockHeightChanged?.invoke(dockHeightPx, navHeightWithMargin)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::binding.isInitialized) {
            outState.putInt(KEY_SELECTED_TAB, binding.viewPager.currentItem)
        }
    }

    fun rootBottomOnScreenPx(): Int {
        val loc = IntArray(2)
        binding.rootContainer.getLocationOnScreen(loc)
        return loc[1] + binding.rootContainer.height - binding.rootContainer.paddingBottom
    }

    fun finderOverlayHeightPx(): Int =
        binding.globalSheetHost.height.takeIf { it > 0 }
            ?: (resources.displayMetrics.heightPixels * 0.76f).toInt().coerceAtLeast(1)

    fun finishFinderOverlayHide() {
        if (!isTab1FinderOpen) {
            binding.globalSheetHost.visibility = View.GONE
        }
    }

    fun beginFinderDrag() {
        binding.globalSheetHost.visibility = View.VISIBLE
        val dim = binding.globalOverlayDim
        dim.animate().cancel()
        dim.setBackgroundColor(resolveScrimColor())
        if (dim.visibility != View.VISIBLE) {
            dim.alpha = 0f
            dim.visibility = View.VISIBLE
        }
        binding.globalMiniPlayer.animate().cancel()
    }

    fun setFinderOverlayProgress(openFraction: Float) {
        val fraction = openFraction.coerceIn(0f, 1f)
        val dim = binding.globalOverlayDim
        if (dim.visibility != View.VISIBLE && fraction > 0f) {
            dim.visibility = View.VISIBLE
            dim.setBackgroundColor(resolveScrimColor())
        }
        dim.alpha = fraction
        if (binding.viewPager.currentItem == 0) {
            val mini = binding.globalMiniPlayer
            val miniReveal = ((0.60f - fraction) / 0.60f).coerceIn(0f, 1f)
            if (miniReveal > 0f) {
                if (mini.visibility != View.VISIBLE) mini.visibility = View.VISIBLE
                mini.alpha = miniReveal
                mini.translationY = (1f - miniReveal) * (10f * resources.displayMetrics.density)
            } else {
                mini.alpha = 0f
                if (mini.visibility != View.GONE) mini.visibility = View.GONE
            }
        }
    }

    fun setFinderOverlayVisible(visible: Boolean, animate: Boolean) {
        isTab1FinderOpen = visible
        updateMiniPlayerContainerState(animateTransition = animate)

        val dim = binding.globalOverlayDim
        val host = binding.globalSheetHost
        dim.animate().cancel()

        syncBackdropBlur()

        if (visible) {
            host.visibility = View.VISIBLE
            dim.setBackgroundColor(resolveScrimColor())
            if (animate) {
                if (dim.visibility != View.VISIBLE) {
                    dim.alpha = 0f
                    dim.visibility = View.VISIBLE
                }
                dim.animate()
                    .alpha(1f)
                    .setDuration(260L)
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .setListener(null)
                    .start()
            } else {
                dim.alpha = 1f
                dim.visibility = View.VISIBLE
            }
        } else {
            if (animate && dim.visibility == View.VISIBLE) {
                dim.animate()
                    .alpha(0f)
                    .setDuration(240L)
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            if (!isTab1FinderOpen) {
                                dim.visibility = View.GONE
                            }
                        }
                    })
                    .start()
            } else {
                dim.alpha = 0f
                dim.visibility = View.GONE
                host.visibility = View.GONE
            }
        }
    }

    fun launchPickLocalAudio() {
        pickLocalAudioLauncher.launch("audio/*")
    }

    private fun syncBackdropBlur() {
        val contentBlurred = isTab1FinderOpen || activeModalStack.isNotEmpty()
        val dockBlurred = activeModalStack.isNotEmpty()
        applyRenderBlur(binding.mainContentShell, contentBlurred)
        applyRenderBlur(binding.bottomDock, dockBlurred)
    }

    private fun applyRenderBlur(target: View, enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = if (enabled) {
                RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
            } else {
                null
            }
            target.setRenderEffect(effect)
        }
    }

    private fun resolveScrimColor(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.getColor(this, R.color.studio_scrim)
        }
        return if (isNightModeActive()) Color.parseColor("#A60A0B0E") else Color.parseColor("#6E181614")
    }

    private fun setupTopBar() {
        updateThemeButtonIcon()
        StudioMotion.attachPressFeedback(binding.btnLang, binding.btnTheme, scaleDown = 0.94f)

        binding.btnLang.setOnClickListener {
            val appLocales = AppCompatDelegate.getApplicationLocales()
            val currentLang = if (!appLocales.isEmpty) {
                appLocales.toLanguageTags()
            } else {
                resources.configuration.locales[0]?.language ?: "vi"
            }
            val nextLocale = if (currentLang.startsWith("en", ignoreCase = true)) "vi" else "en"
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(nextLocale))
        }

        binding.btnTheme.setOnClickListener {
            val nextMode = if (isNightModeActive()) {
                AppCompatDelegate.MODE_NIGHT_NO
            } else {
                AppCompatDelegate.MODE_NIGHT_YES
            }
            AppCompatDelegate.setDefaultNightMode(nextMode)
        }
    }

    private fun setupPager(savedInstanceState: Bundle?) {
        binding.viewPager.offscreenPageLimit = 2
        binding.viewPager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = 3
            override fun createFragment(position: Int): Fragment = when (position) {
                0 -> DeviceFragment()
                1 -> EqFragment()
                else -> PresetsFragment()
            }
        }

        islandTabs = listOf(
            IslandTab(binding.navDeviceItem, binding.navDeviceIcon, binding.navDeviceLabel),
            IslandTab(binding.navEqItem, binding.navEqIcon, binding.navEqLabel),
            IslandTab(binding.navPresetsItem, binding.navPresetsIcon, binding.navPresetsLabel)
        )

        val restoredTab = savedInstanceState?.getInt(KEY_SELECTED_TAB, 0)
            ?: binding.viewPager.currentItem
        selectedTabIndex = restoredTab.coerceIn(0, islandTabs.lastIndex)
        // Apply initial tab selection before first layout pass so navDeviceIcon is never left shifted.
        updateBottomIslandSelection(selectedTabIndex, animate = false)

        binding.bottomNav.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (!isPillAnimating || (right - left) != (oldRight - oldLeft)) {
                syncActivePillGeometry(animate = false)
            }
        }
        binding.bottomNav.doOnLayout {
            val active = binding.viewPager.currentItem.coerceIn(0, islandTabs.lastIndex)
            if (active != selectedTabIndex) {
                binding.navItemsRow.post {
                    if (!isDestroyed) updateBottomIslandSelection(active, animate = false)
                }
            } else {
                syncActivePillGeometry(animate = false)
            }
            binding.viewPager.post { isPagerInitialized = true }
        }

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (position != 0 && isTab1FinderOpen) {
                    onOverlayDismissRequested?.invoke()
                }
                clearShellFocusAndHideIme()
                resetSiblingTabTransforms(activePosition = position)
                val shouldAnimate = isPagerInitialized && selectedTabIndex != position
                updateBottomIslandSelection(position, animate = shouldAnimate)
                updateMiniPlayerContainerState()
            }
        })

        islandTabs.forEachIndexed { idx, tab ->
            StudioMotion.attachPressFeedback(tab.container, scaleDown = 0.96f)
            tab.container.setOnClickListener {
                if (idx != 0 && isTab1FinderOpen) {
                    onOverlayDismissRequested?.invoke()
                }
                val prev = binding.viewPager.currentItem
                if (prev != idx) {
                    binding.viewPager.setCurrentItem(idx, false)
                    animateIncomingTabTransition(idx)
                }
            }
        }
    }

    private fun resetSiblingTabTransforms(activePosition: Int) {
        for (i in 0..2) {
            if (i == activePosition) continue
            supportFragmentManager.findFragmentByTag("f$i")?.view?.let { v ->
                v.animate().setListener(null).cancel()
                v.alpha = 1f
                v.translationX = 0f
                v.translationY = 0f
                v.scaleX = 1f
                v.scaleY = 1f
            }
        }
    }

    private fun animateIncomingTabTransition(position: Int) {
        binding.viewPager.post {
            val fragView = supportFragmentManager.findFragmentByTag("f$position")?.view ?: return@post
            val liftPx = 10f * resources.displayMetrics.density
            fragView.animate().cancel()
            fragView.alpha = 0.25f
            fragView.translationX = 0f
            fragView.translationY = liftPx
            fragView.scaleX = 0.985f
            fragView.scaleY = 0.985f
            fragView.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(210L)
                .setInterpolator(StudioMotion.EASE_OUT)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        fragView.alpha = 1f
                        fragView.translationY = 0f
                        fragView.scaleX = 1f
                        fragView.scaleY = 1f
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        fragView.alpha = 1f
                        fragView.translationY = 0f
                        fragView.scaleX = 1f
                        fragView.scaleY = 1f
                    }
                })
                .start()
        }
    }

    private fun setupGlobalMiniPlayer() {
        val openDrawer = View.OnClickListener {
            PlayerDrawerBottomSheet.show(this) {
                launchPickLocalAudio()
            }
        }
        binding.globalMiniArtBox.setOnClickListener(openDrawer)
        binding.globalMiniTrackTitle.setOnClickListener(openDrawer)
        binding.globalMiniExpandBtn.setOnClickListener(openDrawer)

        binding.globalMiniPlayBtn.setOnClickListener {
            audioEngine.togglePlayPauseSample()
        }
        StudioMotion.attachPressFeedback(
            binding.globalMiniPlayBtn,
            binding.globalMiniExpandBtn,
            scaleDown = 0.93f
        )

        val density = resources.displayMetrics.density
        val swipeMinDistPx = 42f * density
        val swipeDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.2f && dy < -swipeMinDistPx) {
                    PlayerDrawerBottomSheet.show(this@MainActivity) { launchPickLocalAudio() }
                    return true
                }
                if (kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.3f && kotlin.math.abs(dx) > swipeMinDistPx) {
                    if (dx < 0) audioEngine.nextSample() else audioEngine.previousSample()
                    return true
                }
                return false
            }
        })
        binding.globalMiniPlayer.setOnTouchListener { _, event ->
            if (!isSeekingMiniPlayback) {
                swipeDetector.onTouchEvent(event)
            }
            false
        }

        binding.globalMiniSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val dur = audioEngine.durationMs()
                    binding.globalMiniCurTime.text = formatMs(progress)
                    binding.globalMiniDurTime.text = formatMs(dur)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeekingMiniPlayback = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                audioEngine.seekTo(seekBar?.progress ?: 0)
                isSeekingMiniPlayback = false
            }
        })

        updateMiniPlayerContainerState()
    }

    private fun observeGlobalAudioState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(EqStateHolder.state, audioEngine.status) { eq, status ->
                        eq to status
                    }.collect { (eq, status) ->
                        renderGlobalMiniPlayer(eq, status)
                    }
                }
                launch {
                    while (true) {
                        if (EqStateHolder.state.value.isPlaying && !isSeekingMiniPlayback) {
                            updateMiniSeekProgress()
                        }
                        delay(400L)
                    }
                }
            }
        }
    }

    private fun renderGlobalMiniPlayer(eq: EqUiState, status: AudioEngineStatus) {
        val isExternalPlayingNow = status.externalPackageName != null && !eq.isPlaying
        val defaultSampleTitle = audioEngine.sampleTracks.firstOrNull()?.title.orEmpty()
        binding.globalMiniTrackTitle.text = when {
            isExternalPlayingNow -> getString(R.string.player_global_running)
            status.trackTitle.isNotBlank() -> status.trackTitle
            defaultSampleTitle.isNotBlank() -> defaultSampleTitle
            else -> getString(R.string.tab2_audio_idle)
        }

        binding.globalMiniPlayBtn.setImageResource(
            if (eq.isPlaying) R.drawable.ic_tab2_pause else R.drawable.ic_tab2_play
        )
        // Always keep the seek bar visible unless an external app (Spotify/SoundCloud) is actively captured
        binding.globalMiniSeekRow.visibility = if (isExternalPlayingNow) View.GONE else View.VISIBLE
        binding.globalMiniSeek.isEnabled = audioEngine.durationMs() > 0

        if (!isSeekingMiniPlayback) {
            updateMiniSeekProgress()
        }

        updateBrandWaveAnimation(eq.isPlaying)
    }

    private fun updateMiniSeekProgress() {
        val dur = audioEngine.durationMs()
        val pos = audioEngine.currentPositionMs()
        if (dur > 0) {
            binding.globalMiniSeek.max = dur
            binding.globalMiniSeek.progress = pos.coerceIn(0, dur)
            binding.globalMiniCurTime.text = formatMs(pos)
            binding.globalMiniDurTime.text = formatMs(dur)
        } else {
            binding.globalMiniSeek.max = 100
            binding.globalMiniSeek.progress = 0
            binding.globalMiniCurTime.text = "00:00"
            binding.globalMiniDurTime.text = "00:00"
        }
    }

    private fun updateMiniPlayerContainerState(animateTransition: Boolean = false) {
        val onTab1 = binding.viewPager.currentItem == 0
        val shouldHide = onTab1 && isTab1FinderOpen
        val mini = binding.globalMiniPlayer
        mini.animate().cancel()
        if (shouldHide) {
            if (animateTransition && mini.visibility == View.VISIBLE) {
                mini.animate()
                    .setStartDelay(0L)
                    .setListener(null)
                    .alpha(0f)
                    .translationY(10f * resources.displayMetrics.density)
                    .setDuration(140L)
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .withEndAction {
                        if (isTab1FinderOpen && binding.viewPager.currentItem == 0) {
                            mini.visibility = View.GONE
                            mini.alpha = 1f
                            mini.translationY = 0f
                        }
                    }
                    .start()
            } else {
                mini.visibility = View.GONE
            }
            return
        }

        val wasGone = mini.visibility != View.VISIBLE
        mini.visibility = View.VISIBLE
        val density = resources.displayMetrics.density
        if (onTab1) {
            mini.setBackgroundResource(R.drawable.bg_mini_player_on_sheet)
            mini.elevation = 0f
            binding.globalMiniArtBox.setBackgroundResource(R.drawable.bg_top_circle)
            binding.globalMiniExpandBtn.setBackgroundResource(R.drawable.bg_top_circle)
        } else {
            mini.setBackgroundResource(R.drawable.bg_mini_player_pill)
            mini.elevation = 0f
            binding.globalMiniArtBox.setBackgroundResource(R.drawable.bg_search_box)
            binding.globalMiniExpandBtn.setBackgroundResource(R.drawable.bg_circle_soft)
        }

        if (animateTransition && (wasGone || mini.alpha < 0.99f)) {
            if (wasGone) {
                mini.alpha = 0f
                mini.translationY = 10f * density
            }
            mini.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(if (wasGone) 70L else 0L)
                .setDuration(180L)
                .setInterpolator(StudioMotion.EASE_OUT)
                .start()
        } else {
            mini.alpha = 1f
            mini.translationY = 0f
        }
    }

    private fun updateBottomIslandSelection(selectedIndex: Int, animate: Boolean) {
        selectedTabIndex = selectedIndex.coerceIn(0, islandTabs.lastIndex)
        val activeColor = ContextCompat.getColor(this, R.color.studio_island_active_fg)
        val mutedColor = ContextCompat.getColor(this, R.color.studio_island_muted)

        islandTabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedTabIndex
            val iconColor = if (isSelected) activeColor else mutedColor
            ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(iconColor))
            tab.label.setTextColor(activeColor)
            tab.label.animate().cancel()

            if (isSelected) {
                val wasVisible = tab.label.visibility == View.VISIBLE
                tab.label.visibility = View.VISIBLE
                if (animate && !wasVisible) {
                    tab.label.alpha = 0f
                    tab.label.scaleX = 0.86f
                    tab.label.scaleY = 0.86f
                    tab.label.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(AccelerateDecelerateInterpolator())
                        .withEndAction {
                            tab.label.alpha = 1f
                            tab.label.scaleX = 1f
                            tab.label.scaleY = 1f
                        }
                        .start()
                } else {
                    tab.label.alpha = 1f
                    tab.label.scaleX = 1f
                    tab.label.scaleY = 1f
                }
            } else {
                tab.label.alpha = 0f
                tab.label.scaleX = 1f
                tab.label.scaleY = 1f
                tab.label.visibility = View.GONE
            }
        }

        // Wait until LinearLayout recalculates child bounds after label visibility changes,
        // and defer layout request if called during an active layout pass so icons center cleanly.
        if (binding.navItemsRow.isInLayout) {
            binding.navItemsRow.post {
                if (!isDestroyed) {
                    binding.navItemsRow.requestLayout()
                    syncActivePillGeometry(animate = animate && binding.navItemsRow.width > 0)
                }
            }
        } else {
            binding.navItemsRow.doOnLayout {
                syncActivePillGeometry(animate = animate && it.width > 0)
            }
        }
    }

    private fun syncActivePillGeometry(animate: Boolean) {
        val targetTab = islandTabs.getOrNull(selectedTabIndex) ?: return
        val tabWidth = targetTab.container.width
        if (tabWidth <= 0) return

        val pill = binding.navActivePill
        val lp = pill.layoutParams
        if (lp.width != tabWidth) {
            lp.width = tabWidth
            pill.layoutParams = lp
            if (pill.isInLayout) {
                pill.post { if (!isDestroyed) pill.requestLayout() }
            }
        }

        // targetTab.container.left is already relative to navItemsRow (which sits inside
        // bottomNav's 6dp paddingLeft), matching navActivePill's layout origin directly.
        val targetX = targetTab.container.left.toFloat()
        pill.animate().cancel()
        if (animate) {
            isPillAnimating = true
            pill.animate()
                .withLayer()
                .translationX(targetX)
                .setDuration(260L)
                .setInterpolator(StudioMotion.SPRING)
                .withEndAction {
                    isPillAnimating = false
                    pill.translationX = targetX
                }
                .start()
        } else {
            isPillAnimating = false
            pill.translationX = targetX
        }
    }

    private fun updateBrandWaveAnimation(playing: Boolean) {
        if (playing) {
            if (brandPulseAnimator?.isRunning == true) return
            brandPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                binding.brandWaveBox,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.08f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.08f)
            ).apply {
                duration = 550L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
        } else {
            brandPulseAnimator?.cancel()
            brandPulseAnimator = null
            binding.brandWaveBox.scaleX = 1f
            binding.brandWaveBox.scaleY = 1f
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatMs(ms: Int): String {
        val secTotal = (ms / 1000).coerceAtLeast(0)
        return String.format("%02d:%02d", secTotal / 60, secTotal % 60)
    }

    private fun updateThemeButtonIcon() {
        val iconRes = if (isNightModeActive()) R.drawable.ic_sun else R.drawable.ic_moon
        binding.btnTheme.setImageResource(iconRes)
    }

    private fun isNightModeActive(): Boolean {
        val uiNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiNightMask == Configuration.UI_MODE_NIGHT_YES
    }

    fun showStudioToast(message: CharSequence) {
        val toastView = binding.studioToastView
        studioToastDismissRunnable?.let { toastView.removeCallbacks(it) }
        toastView.animate().cancel()
        toastView.text = message
        val density = resources.displayMetrics.density
        if (toastView.visibility != View.VISIBLE) {
            toastView.alpha = 0f
            toastView.translationY = -8f * density
            toastView.visibility = View.VISIBLE
        }
        toastView.animate()
            .withLayer()
            .alpha(1f)
            .translationY(0f)
            .setDuration(180L)
            .setInterpolator(StudioMotion.EASE_OUT)
            .setListener(null)
            .start()

        val dismissTask = Runnable {
            toastView.animate().cancel()
            toastView.animate()
                .withLayer()
                .alpha(0f)
                .translationY(-6f * density)
                .setDuration(180L)
                .setInterpolator(StudioMotion.EASE_OUT)
                .withEndAction {
                    toastView.visibility = View.GONE
                    toastView.translationY = 0f
                }
                .start()
        }
        studioToastDismissRunnable = dismissTask
        toastView.postDelayed(dismissTask, STUDIO_TOAST_DURATION_MS)
    }

    override fun onDestroy() {
        studioToastDismissRunnable?.let { binding.studioToastView.removeCallbacks(it) }
        studioToastDismissRunnable = null
        brandPulseAnimator?.cancel()
        brandPulseAnimator = null
        super.onDestroy()
    }

    companion object {
        private const val KEY_SELECTED_TAB = "soundiff_selected_tab"
        private const val STUDIO_TOAST_DURATION_MS = 1500L
    }
}
