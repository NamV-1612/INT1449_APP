package com.soundiff.app.ui.eq

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.databinding.FragmentEqBinding
import com.soundiff.app.ui.common.SoundiffFonts
import com.soundiff.app.ui.common.StudioMotion
import com.soundiff.app.ui.common.StudioToast
import com.soundiff.app.ui.presets.AiPresetDialog
import com.soundiff.app.ui.soundtest.SoundTestActivity
import kotlinx.coroutines.launch

class EqFragment : Fragment() {

    private var _binding: FragmentEqBinding? = null
    private val binding get() = _binding!!

    private lateinit var audioEngine: AudioEngine
    private var activeBandLabel: String = "60–250Hz"
    private var activeBandDb: Float = 3.5f
    private var highlightedBands: Set<Int> = setOf(0, 1)
    private var isSyncingMasterSwitch = false
    private var lastShownBlockedReason: String? = null
    private var lastRenderedProMode: Boolean? = null
    private var lastAppliedLockBlur: Boolean? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEqBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        audioEngine = AudioEngine.getInstance(requireContext())

        setupMasterToggle()
        setupModeButtons()
        setupTurn3DummyButtons()
        setupBasicSeekBars()
        setupProSeekBars()
        StudioMotion.attachPressFeedback(
            binding.tab2BtnAbTest,
            binding.tab2BtnAiPreset,
            binding.tab2BtnAutoNeg,
            binding.tab2BtnBasic,
            binding.tab2BtnPro,
            binding.tab2BtnSwitchCustom,
            scaleDown = 0.96f
        )
        observeUiAndEngineState()
    }

    private fun setupMasterToggle() {
        binding.tab2SwitchMasterEq.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingMasterSwitch) return@setOnCheckedChangeListener
            if (EqStateHolder.state.value.eqEnabled != isChecked) {
                HeadphoneRepository.saveEqEnabled(requireContext(), isChecked)
                EqStateHolder.update { it.copy(eqEnabled = isChecked) }
            }
        }
    }

    private fun setupModeButtons() {
        binding.tab2BtnBasic.setOnClickListener {
            highlightedBands = setOf(0, 1)
            EqStateHolder.update { it.copy(isProMode = false) }
        }
        binding.tab2BtnPro.setOnClickListener {
            highlightedBands = setOf(0)
            EqStateHolder.update { it.copy(isProMode = true) }
        }
        val returnToCustom = View.OnClickListener {
            HeadphoneRepository.saveListeningContext(requireContext(), ListeningContext.CUSTOM)
            EqStateHolder.update { it.copy(context = ListeningContext.CUSTOM) }
            StudioToast.show(requireContext(), R.string.tab2_toast_switched_custom)
        }
        binding.tab2BtnSwitchCustom.setOnClickListener(returnToCustom)
        binding.tab2ContextBanner.setOnClickListener(returnToCustom)
    }

    private fun setupTurn3DummyButtons() {
        binding.tab2BtnAbTest.setOnClickListener {
            startActivity(Intent(requireContext(), SoundTestActivity::class.java))
        }
        binding.tab2BtnAiPreset.setOnClickListener {
            AiPresetDialog.show(requireContext(), viewLifecycleOwner)
        }
    }

    private fun setupBasicSeekBars() {
        val seekList = listOf(binding.tab2SeekBass, binding.tab2SeekMid, binding.tab2SeekTreble)
        val labels = listOf("60–250Hz", "500Hz–2k", "4–8kHz")
        val bandGroups = listOf(setOf(0, 1), setOf(2), setOf(3, 4))

        seekList.forEachIndexed { idx, sb ->
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val db = progressToDb(progress)
                    activeBandLabel = labels[idx]
                    activeBandDb = db
                    highlightedBands = bandGroups[idx]
                    EqStateHolder.update { st -> st.withBasicBand(idx, db) }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
    }

    private fun setupProSeekBars() {
        val proSeeks = listOf(
            binding.tab2SeekP60,
            binding.tab2SeekP230,
            binding.tab2SeekP910,
            binding.tab2SeekP3k6,
            binding.tab2SeekP14k
        )
        val proLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

        proSeeks.forEachIndexed { idx, sb ->
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val db = progressToDb(progress)
                    activeBandLabel = proLabels[idx]
                    activeBandDb = db
                    highlightedBands = setOf(idx)
                    EqStateHolder.update { st -> st.withProBand(idx, db) }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        binding.tab2SeekBassBoost.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                highlightedBands = setOf(0, 1)
                EqStateHolder.update { it.copy(bassBoostPercent = progress) }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.tab2SeekVirtualizer.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                EqStateHolder.update { it.copy(virtualizerPercent = progress) }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun observeUiAndEngineState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                audioEngine.refreshOutputDeviceWarning()

                launch {
                    EqStateHolder.state.collect { st ->
                        renderUiState(st)
                    }
                }
                launch {
                    audioEngine.status.collect { engineStatus ->
                        val reason = engineStatus.session0BlockedReason
                        if (reason != null && reason != lastShownBlockedReason) {
                            lastShownBlockedReason = reason
                            StudioToast.show(requireContext(), reason)
                        } else if (reason == null) {
                            lastShownBlockedReason = null
                        }
                    }
                }
                launch {
                    audioEngine.visualizerLevel.collect { level ->
                        binding.tab2CurveView.setAudioLevel(level)
                    }
                }
            }
        }
    }

    private fun renderUiState(st: EqUiState) {
        val ctx = requireContext()
        binding.tab2TvHeadphone.text = st.selectedHeadphone?.name ?: getString(R.string.tab2_default_hp)
        val ctxRes = when (st.context) {
            ListeningContext.CUSTOM -> R.string.tab2_ctx_custom
            ListeningContext.NIGHT -> R.string.tab2_ctx_night
            ListeningContext.STREET -> R.string.tab2_ctx_street
            ListeningContext.FPS -> R.string.tab2_ctx_fps
        }
        val ctxLabel = getString(ctxRes)
        if (st.eqEnabled) {
            binding.tab2TvStatus.text = getString(R.string.tab2_mode_context_fmt, ctxLabel)
        } else {
            binding.tab2TvStatus.setText(R.string.tab2_mode_original)
        }

        val dotColor = if (st.eqEnabled && !st.speakerWarning) {
            ContextCompat.getColor(ctx, R.color.studio_dot_green)
        } else {
            ContextCompat.getColor(ctx, R.color.studio_dot_warn)
        }
        binding.tab2StatusDot.backgroundTintList = ColorStateList.valueOf(dotColor)

        if (binding.tab2SwitchMasterEq.isChecked != st.eqEnabled) {
            isSyncingMasterSwitch = true
            binding.tab2SwitchMasterEq.isChecked = st.eqEnabled
            isSyncingMasterSwitch = false
        }

        // Update 5-band smooth curve monitor
        binding.tab2CurveView.setCurveData(
            bands5Db = st.effective5BandsDb(),
            enabled = st.eqEnabled,
            highlighted = highlightedBands
        )

        // Auto profile lock blur overlay over entire EQ body (Graph -> High band)
        val isLockedOverlay = st.eqEnabled && st.isContextLocked
        val slidersEditable = st.eqEnabled && !st.isContextLocked
        if (lastAppliedLockBlur != isLockedOverlay) {
            lastAppliedLockBlur = isLockedOverlay
            if (isLockedOverlay) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    binding.tab2EqBody.setRenderEffect(
                        RenderEffect.createBlurEffect(16f, 16f, Shader.TileMode.CLAMP)
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                binding.tab2EqBody.setRenderEffect(null)
            }
        }
        if (isLockedOverlay) {
            binding.tab2TvContextBannerTitle.text = getString(R.string.tab2_context_banner_title_fmt, ctxLabel)
            if (binding.tab2ContextBanner.visibility != View.VISIBLE) {
                binding.tab2ContextBanner.animate().setListener(null).cancel()
                binding.tab2ContextBanner.alpha = 0f
                binding.tab2ContextBanner.visibility = View.VISIBLE
                binding.tab2ContextBanner.animate()
                    .alpha(1f)
                    .setDuration(200L)
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .start()
            }
            binding.tab2EqBody.alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.72f else 0.22f
        } else {
            binding.tab2ContextBanner.animate().setListener(null).cancel()
            binding.tab2ContextBanner.visibility = View.GONE
            binding.tab2EqBody.alpha = if (st.eqEnabled) 1.0f else 0.45f
        }

        binding.tab2SlidersContainer.alpha = 1.0f
        val allSliders = listOf(
            binding.tab2SeekBass, binding.tab2SeekMid, binding.tab2SeekTreble,
            binding.tab2SeekP60, binding.tab2SeekP230, binding.tab2SeekP910,
            binding.tab2SeekP3k6, binding.tab2SeekP14k,
            binding.tab2SeekBassBoost, binding.tab2SeekVirtualizer
        )
        allSliders.forEach { it.isEnabled = slidersEditable }
        binding.tab2BtnAutoNeg.isEnabled = slidersEditable
        binding.tab2BtnAutoNeg.alpha = if (slidersEditable) 1f else 0.55f

        // Toggle Basic <-> Pro group + style Segmented Pill (only animate when mode actually changes)
        val prevMode = lastRenderedProMode
        if (prevMode != st.isProMode) {
            lastRenderedProMode = st.isProMode
            val incoming = if (st.isProMode) binding.tab2ProGroup else binding.tab2BasicGroup
            val outgoing = if (st.isProMode) binding.tab2BasicGroup else binding.tab2ProGroup
            outgoing.animate().setListener(null).cancel()
            incoming.animate().setListener(null).cancel()
            outgoing.visibility = View.GONE
            incoming.visibility = View.VISIBLE
            if (prevMode != null) {
                val shiftPx = 22f * resources.displayMetrics.density * (if (st.isProMode) 1f else -1f)
                incoming.alpha = 0.2f
                incoming.translationX = shiftPx
                incoming.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(240L)
                    .setInterpolator(StudioMotion.EASE_OUT)
                    .withEndAction {
                        incoming.alpha = 1f
                        incoming.translationX = 0f
                    }
                    .start()
            } else {
                incoming.alpha = 1f
                incoming.translationX = 0f
            }
            styleModeSegment(!st.isProMode)
        }

        val shownPro = st.displayedProOffsets()
        val shownBasic = st.displayedBasicOffsets()

        val (displayDb, displayLabel) = if (st.isProMode) {
            val idx = (highlightedBands.firstOrNull() ?: 0).coerceIn(0, 4)
            val labels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
            shownPro[idx] to labels[idx]
        } else {
            when {
                2 in highlightedBands -> shownBasic[1] to getString(R.string.tab2_band_mid_short)
                3 in highlightedBands || 4 in highlightedBands -> shownBasic[2] to getString(R.string.tab2_band_treble_short)
                else -> shownBasic[0] to getString(R.string.tab2_band_bass_short)
            }
        }
        activeBandDb = displayDb
        activeBandLabel = displayLabel
        binding.tab2TvAdjustingLbl.text = getString(R.string.tab2_adjusting_fmt, displayLabel.uppercase())
        binding.tab2TvBigDb.text = SoundiffFonts.formatDbWithUnit(
            context = ctx,
            db = displayDb,
            unitColor = ContextCompat.getColor(ctx, R.color.studio_accent),
            unitSizeSp = 11
        )

        // Sync Basic sliders + value chips
        updateBasicBandRow(binding.tab2TvBass, binding.tab2ChipBass, binding.tab2SeekBass, getString(R.string.tab2_band_bass_short), shownBasic[0])
        updateBasicBandRow(binding.tab2TvMid, binding.tab2ChipMid, binding.tab2SeekMid, getString(R.string.tab2_band_mid_short), shownBasic[1])
        updateBasicBandRow(binding.tab2TvTreble, binding.tab2ChipTreble, binding.tab2SeekTreble, getString(R.string.tab2_band_treble_short), shownBasic[2])

        // Sync 5 Vertical Pro Faders + Bass Boost & Virtualizer
        updateProBandCol(binding.tab2TvP60, binding.tab2SeekP60, shownPro[0])
        updateProBandCol(binding.tab2TvP230, binding.tab2SeekP230, shownPro[1])
        updateProBandCol(binding.tab2TvP910, binding.tab2SeekP910, shownPro[2])
        updateProBandCol(binding.tab2TvP3k6, binding.tab2SeekP3k6, shownPro[3])
        updateProBandCol(binding.tab2TvP14k, binding.tab2SeekP14k, shownPro[4])

        binding.tab2TvBassBoost.setText(R.string.tab2_bass_boost)
        binding.tab2ChipBassBoost.text = "${st.bassBoostPercent}%"
        if (binding.tab2SeekBassBoost.progress != st.bassBoostPercent) {
            binding.tab2SeekBassBoost.progress = st.bassBoostPercent
        }
        binding.tab2TvVirtualizer.setText(R.string.tab2_virtualizer)
        binding.tab2ChipVirtualizer.text = "${st.virtualizerPercent}%"
        if (binding.tab2SeekVirtualizer.progress != st.virtualizerPercent) {
            binding.tab2SeekVirtualizer.progress = st.virtualizerPercent
        }
    }

    private fun styleModeSegment(isBasicActive: Boolean) {
        val ctx = requireContext()
        val cardColor = ContextCompat.getColor(ctx, R.color.studio_card)
        val activeText = ContextCompat.getColor(ctx, R.color.studio_text)
        val mutedText = ContextCompat.getColor(ctx, R.color.studio_text_muted)
        val strokeColor = ContextCompat.getColor(ctx, R.color.studio_sheet_stroke)
        val strokePx = (1f * resources.displayMetrics.density).toInt().coerceAtLeast(1)

        binding.tab2BtnBasic.apply {
            backgroundTintList = ColorStateList.valueOf(if (isBasicActive) cardColor else Color.TRANSPARENT)
            setTextColor(if (isBasicActive) activeText else mutedText)
            strokeWidth = if (isBasicActive) strokePx else 0
            this.strokeColor = ColorStateList.valueOf(strokeColor)
            elevation = 0f
            stateListAnimator = null
        }
        binding.tab2BtnPro.apply {
            backgroundTintList = ColorStateList.valueOf(if (!isBasicActive) cardColor else Color.TRANSPARENT)
            setTextColor(if (!isBasicActive) activeText else mutedText)
            strokeWidth = if (!isBasicActive) strokePx else 0
            this.strokeColor = ColorStateList.valueOf(strokeColor)
            elevation = 0f
            stateListAnimator = null
        }
    }

    private fun updateBasicBandRow(
        titleView: TextView,
        chipView: TextView,
        seekBar: SeekBar,
        shortTitle: String,
        db: Float
    ) {
        titleView.text = shortTitle
        chipView.text = String.format("%+.1f dB", db)
        val p = dbToProgress(db)
        if (seekBar.progress != p) seekBar.progress = p
    }

    private fun updateProBandCol(valueView: TextView, seekBar: SeekBar, db: Float) {
        valueView.text = String.format("%+.1f", db)
        val p = dbToProgress(db)
        if (seekBar.progress != p) seekBar.progress = p
    }

    private fun progressToDb(progress: Int): Float = (progress / 2f) - 12f

    private fun dbToProgress(db: Float): Int = ((db + 12f) * 2f).toInt().coerceIn(0, 48)

    override fun onDestroyView() {
        _binding?.let {
            it.tab2BasicGroup.animate().setListener(null).cancel()
            it.tab2ProGroup.animate().setListener(null).cancel()
            it.tab2ContextBanner.animate().setListener(null).cancel()
        }
        lastRenderedProMode = null
        lastAppliedLockBlur = null
        super.onDestroyView()
        _binding = null
    }
}
