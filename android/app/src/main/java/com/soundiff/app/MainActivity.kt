package com.soundiff.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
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

    private lateinit var islandTabs: List<IslandTab>
    private var isSeekingMiniPlayback = false
    private var isTab1FinderOpen = false
    private var onOverlayDismissRequested: (() -> Unit)? = null
    private var brandPulseAnimator: ObjectAnimator? = null

    private val pickLocalAudioLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            val name = resolveDisplayName(uri)
            audioEngine.playUri(uri, name)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioEngine = AudioEngine.getInstance(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopBar()
        setupPager()
        setupGlobalMiniPlayer()
        observeGlobalAudioState()
    }

    fun attachFinderOverlaySheet(sheet: View, onScrimClick: () -> Unit) {
        onOverlayDismissRequested = onScrimClick
        binding.globalOverlayDim.setOnClickListener { onOverlayDismissRequested?.invoke() }
        (sheet.parent as? ViewGroup)?.removeView(sheet)
        binding.globalSheetHost.removeAllViews()
        binding.globalSheetHost.addView(sheet)
    }

    fun detachFinderOverlaySheet(sheet: View) {
        if (sheet.parent === binding.globalSheetHost) {
            binding.globalSheetHost.removeView(sheet)
        }
        onOverlayDismissRequested = null
        setFinderOverlayVisible(visible = false, animate = false)
    }

    fun setFinderOverlayVisible(visible: Boolean, animate: Boolean) {
        isTab1FinderOpen = visible
        updateMiniPlayerContainerState()

        val dim = binding.globalOverlayDim
        val host = binding.globalSheetHost
        dim.animate().cancel()

        applyBackdropBlur(visible)

        if (visible) {
            host.visibility = View.VISIBLE
            dim.setBackgroundColor(resolveScrimColor())
            if (animate) {
                dim.alpha = 0f
                dim.visibility = View.VISIBLE
                dim.animate()
                    .alpha(1f)
                    .setDuration(240L)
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
                    .setDuration(200L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            if (!isTab1FinderOpen) {
                                dim.visibility = View.GONE
                                host.visibility = View.GONE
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

    private fun applyBackdropBlur(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effect = if (enabled) {
                RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
            } else {
                null
            }
            binding.mainContentShell.setRenderEffect(effect)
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

    private fun setupPager() {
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

        binding.bottomNav.doOnLayout {
            updateBottomIslandSelection(binding.viewPager.currentItem, animate = false)
        }

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (position != 0 && isTab1FinderOpen) {
                    onOverlayDismissRequested?.invoke()
                }
                updateBottomIslandSelection(position, animate = true)
                updateMiniPlayerContainerState()
            }
        })

        islandTabs.forEachIndexed { idx, tab ->
            tab.container.setOnClickListener {
                if (idx != 0 && isTab1FinderOpen) {
                    onOverlayDismissRequested?.invoke()
                }
                if (binding.viewPager.currentItem != idx) {
                    binding.viewPager.currentItem = idx
                }
            }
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
        val isExternalIdle = eq.externalAppsEnabled && !eq.isPlaying
        binding.globalMiniTrackTitle.text = when {
            isExternalIdle -> getString(R.string.player_global_running)
            status.trackTitle.isNotBlank() -> status.trackTitle
            else -> getString(R.string.tab2_audio_idle)
        }

        binding.globalMiniPlayBtn.setImageResource(
            if (eq.isPlaying) R.drawable.ic_tab2_pause else R.drawable.ic_tab2_play
        )
        binding.globalMiniSeekRow.visibility = if (isExternalIdle) View.GONE else View.VISIBLE
        binding.globalMiniSeek.isEnabled = eq.isPlaying && audioEngine.durationMs() > 0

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

    private fun updateMiniPlayerContainerState() {
        val onTab1 = binding.viewPager.currentItem == 0
        val shouldHide = onTab1 && isTab1FinderOpen
        binding.globalMiniPlayer.visibility = if (shouldHide) View.GONE else View.VISIBLE
        if (shouldHide) return

        val density = resources.displayMetrics.density
        if (onTab1) {
            binding.globalMiniPlayer.setBackgroundResource(R.drawable.bg_mini_player_on_sheet)
            binding.globalMiniPlayer.elevation = 0f
            binding.globalMiniArtBox.setBackgroundResource(R.drawable.bg_top_circle)
            binding.globalMiniExpandBtn.setBackgroundResource(R.drawable.bg_top_circle)
        } else {
            binding.globalMiniPlayer.setBackgroundResource(R.drawable.bg_mini_player_pill)
            binding.globalMiniPlayer.elevation = 4f * density
            binding.globalMiniArtBox.setBackgroundResource(R.drawable.bg_search_box)
            binding.globalMiniExpandBtn.setBackgroundResource(R.drawable.bg_search_box)
        }
    }

    private fun updateBottomIslandSelection(selectedIndex: Int, animate: Boolean) {
        val activeColor = ContextCompat.getColor(this, R.color.studio_island_active_fg)
        val mutedColor = ContextCompat.getColor(this, R.color.studio_island_muted)

        val targetTab = islandTabs.getOrNull(selectedIndex) ?: return
        val pill = binding.navActivePill

        if (targetTab.container.width > 0) {
            val lp = pill.layoutParams
            if (lp.width != targetTab.container.width) {
                lp.width = targetTab.container.width
                pill.layoutParams = lp
            }
            val targetX = (targetTab.container.left - binding.bottomNav.paddingLeft).toFloat()
            pill.animate().cancel()
            if (animate) {
                pill.animate()
                    .translationX(targetX)
                    .setDuration(240L)
                    .setInterpolator(OvershootInterpolator(0.85f))
                    .start()
            } else {
                pill.translationX = targetX
            }
        }

        islandTabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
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
                        .start()
                } else {
                    tab.label.alpha = 1f
                    tab.label.scaleX = 1f
                    tab.label.scaleY = 1f
                }
            } else {
                tab.label.alpha = 0f
                tab.label.visibility = View.GONE
            }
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

    override fun onDestroy() {
        brandPulseAnimator?.cancel()
        brandPulseAnimator = null
        super.onDestroy()
    }
}
