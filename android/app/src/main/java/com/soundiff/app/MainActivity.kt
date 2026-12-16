package com.soundiff.app

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.soundiff.app.databinding.ActivityMainBinding
import com.soundiff.app.ui.device.DeviceFragment
import com.soundiff.app.ui.eq.EqFragment
import com.soundiff.app.ui.presets.PresetsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private data class IslandTab(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView
    )

    private lateinit var islandTabs: List<IslandTab>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopBar()
        setupPager()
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

        updateBottomIslandSelection(binding.viewPager.currentItem, animate = false)

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateBottomIslandSelection(position, animate = true)
            }
        })

        islandTabs.forEachIndexed { idx, tab ->
            tab.container.setOnClickListener {
                if (binding.viewPager.currentItem != idx) {
                    binding.viewPager.currentItem = idx
                }
            }
        }
    }

    private fun updateBottomIslandSelection(selectedIndex: Int, animate: Boolean) {
        if (animate && binding.bottomNav.isLaidOut) {
            TransitionManager.beginDelayedTransition(
                binding.bottomNav,
                ChangeBounds().setDuration(180L)
            )
        }

        val activeColor = ContextCompat.getColor(this, R.color.studio_island_active_fg)
        val mutedColor = ContextCompat.getColor(this, R.color.studio_island_muted)

        islandTabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
            if (isSelected) {
                tab.container.setBackgroundResource(R.drawable.bg_island_active_pill)
                ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(activeColor))
                tab.label.setTextColor(activeColor)
                tab.label.visibility = View.VISIBLE
            } else {
                tab.container.background = null
                ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(mutedColor))
                tab.label.setTextColor(mutedColor)
                tab.label.visibility = View.GONE
            }
        }
    }

    private fun updateThemeButtonIcon() {
        val iconRes = if (isNightModeActive()) R.drawable.ic_sun else R.drawable.ic_moon
        binding.btnTheme.setImageResource(iconRes)
    }

    private fun isNightModeActive(): Boolean {
        val uiNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiNightMask == Configuration.UI_MODE_NIGHT_YES
    }
}
