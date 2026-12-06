package com.soundiff.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.soundiff.app.databinding.ActivityMainBinding
import com.soundiff.app.ui.device.DeviceFragment
import com.soundiff.app.ui.eq.EqFragment
import com.soundiff.app.ui.presets.PresetsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopBar()
        setupPager()
    }

    private fun setupTopBar() {
        binding.btnLang.setOnClickListener {
            val currentLocales = AppCompatDelegate.getApplicationLocales()
            val isEn = currentLocales.toLanguageTags().startsWith("en")
            val nextLocale = if (isEn) "vi" else "en"
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(nextLocale))
        }

        binding.btnTheme.setOnClickListener {
            val currentMode = AppCompatDelegate.getDefaultNightMode()
            val nextMode = if (currentMode == AppCompatDelegate.MODE_NIGHT_YES) {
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

        val tabIds = listOf(R.id.nav_device, R.id.nav_eq, R.id.nav_presets)

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                binding.bottomNav.selectedItemId = tabIds[position]
            }
        })

        binding.bottomNav.setOnItemSelectedListener { item ->
            val idx = tabIds.indexOf(item.itemId)
            if (idx >= 0) {
                binding.viewPager.currentItem = idx
                true
            } else {
                false
            }
        }
    }
}
