package com.soundiff.app.ui.eq

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.AudioEngineStatus
import com.soundiff.app.audio.EqForegroundService
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.databinding.FragmentEqBinding
import com.soundiff.app.ui.presets.AiPresetDialog
import com.soundiff.app.ui.soundtest.SoundTestActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class EqFragment : Fragment() {

    private var _binding: FragmentEqBinding? = null
    private val binding get() = _binding!!

    private lateinit var audioEngine: AudioEngine
    private var activeBandLabel: String = "60–250Hz"
    private var activeBandDb: Float = 3.5f
    private var highlightedBands: Set<Int> = setOf(0, 1)
    private var isSyncingMasterSwitch = false
    private var isSyncingExternalSwitch = false
    private var isSeekingPlayback = false
    private var lastShownBlockedReason: String? = null

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            requestAudioPermissionIfNeeded()
            audioEngine.playUri(uri, queryDisplayName(uri))
        }
    }

    private val audioPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            audioEngine.refreshVisualizerPermissionIfNeeded()
        }
    }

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
        setupAudioSourceControls()
        setupPlaybackSeekBar()
        setupBasicSeekBars()
        setupProSeekBars()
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
        binding.tab2BtnSwitchCustom.setOnClickListener {
            HeadphoneRepository.saveListeningContext(requireContext(), ListeningContext.CUSTOM)
            EqStateHolder.update { it.copy(context = ListeningContext.CUSTOM) }
            Toast.makeText(requireContext(), R.string.tab2_toast_switched_custom, Toast.LENGTH_SHORT).show()
        }
        binding.tab2BtnAutoNeg.setOnClickListener {
            val current = EqStateHolder.state.value
            if (!current.eqEnabled || current.isContextLocked) return@setOnClickListener
            val maxGain = current.proOffsets.maxOrNull() ?: 0f
            if (maxGain <= 0f) {
                Toast.makeText(requireContext(), R.string.tab2_toast_auto_neg_already, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            EqStateHolder.update { it.withAutoNegativeEq() }
            Toast.makeText(
                requireContext(),
                getString(R.string.tab2_toast_auto_neg_applied, maxGain),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupTurn3DummyButtons() {
        binding.tab2BtnAbTest.setOnClickListener {
            startActivity(Intent(requireContext(), SoundTestActivity::class.java))
        }
        binding.tab2BtnAiPreset.setOnClickListener {
            AiPresetDialog().show(parentFragmentManager, "ai_preset")
        }
    }

    private fun setupAudioSourceControls() {
        binding.tab2BtnPlaySample.setOnClickListener {
            requestAudioPermissionIfNeeded()
            audioEngine.togglePlayPauseSample()
        }

        binding.tab2BtnNextSample.setOnClickListener {
            requestAudioPermissionIfNeeded()
            audioEngine.nextSample()
        }

        binding.tab2BtnPickMp3.setOnClickListener {
            pickAudioLauncher.launch("audio/*")
        }

        binding.tab2SwitchExternal.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingExternalSwitch) return@setOnCheckedChangeListener
            if (isChecked) {
                requestNotificationPermissionIfNeeded()
                EqForegroundService.start(requireContext())
            } else {
                EqForegroundService.stop(requireContext())
            }
        }
    }

    private fun setupPlaybackSeekBar() {
        binding.tab2SeekPlayback.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val dur = audioEngine.durationMs()
                    binding.tab2TvPlaybackTime.text = "${formatMs(progress)} / ${formatMs(dur)}"
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isSeekingPlayback = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val targetMs = seekBar?.progress ?: 0
                audioEngine.seekTo(targetMs)
                isSeekingPlayback = false
            }
        })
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
                        val st = EqStateHolder.state.value
                        renderAudioStatus(st.isPlaying, st.externalAppsEnabled, engineStatus)
                        val reason = engineStatus.session0BlockedReason
                        if (reason != null && reason != lastShownBlockedReason) {
                            lastShownBlockedReason = reason
                            Toast.makeText(requireContext(), reason, Toast.LENGTH_LONG).show()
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
                launch {
                    while (isActive) {
                        if (!isSeekingPlayback) {
                            updatePlaybackProgress()
                        }
                        delay(300L)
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

        if (binding.tab2SwitchExternal.isChecked != st.externalAppsEnabled) {
            isSyncingExternalSwitch = true
            binding.tab2SwitchExternal.isChecked = st.externalAppsEnabled
            isSyncingExternalSwitch = false
        }

        binding.tab2BtnPlaySample.setText(
            if (st.isPlaying) R.string.tab2_btn_pause_sample else R.string.tab2_btn_play_sample
        )
        binding.tab2BtnPlaySample.setIconResource(
            if (st.isPlaying) R.drawable.ic_tab2_pause else R.drawable.ic_tab2_play
        )
        renderAudioStatus(st.isPlaying, st.externalAppsEnabled, audioEngine.status.value)

        // Show warning when playback routes through phone speaker instead of headphones
        val showSpeakerWarn = st.speakerWarning && (st.isPlaying || st.externalAppsEnabled)
        binding.tab2TvSpeakerWarning.visibility = if (showSpeakerWarn) View.VISIBLE else View.GONE

        // Update 5-band smooth curve monitor
        binding.tab2CurveView.setCurveData(
            bands5Db = st.effective5BandsDb(),
            enabled = st.eqEnabled,
            highlighted = highlightedBands
        )

        // Auto profile lock banner (Night / Street / FPS)
        val slidersEditable = st.eqEnabled && !st.isContextLocked
        if (st.eqEnabled && st.isContextLocked) {
            binding.tab2ContextBanner.visibility = View.VISIBLE
            binding.tab2TvContextBannerTitle.text = getString(R.string.tab2_context_banner_title_fmt, ctxLabel)
        } else {
            binding.tab2ContextBanner.visibility = View.GONE
        }

        binding.tab2EqBody.alpha = if (st.eqEnabled) 1.0f else 0.45f
        binding.tab2SlidersContainer.alpha = if (!st.eqEnabled || slidersEditable) 1.0f else 0.48f
        val allSliders = listOf(
            binding.tab2SeekBass, binding.tab2SeekMid, binding.tab2SeekTreble,
            binding.tab2SeekP60, binding.tab2SeekP230, binding.tab2SeekP910,
            binding.tab2SeekP3k6, binding.tab2SeekP14k,
            binding.tab2SeekBassBoost, binding.tab2SeekVirtualizer
        )
        allSliders.forEach { it.isEnabled = slidersEditable }
        binding.tab2BtnAutoNeg.isEnabled = slidersEditable
        binding.tab2BtnAutoNeg.alpha = if (slidersEditable) 1f else 0.55f

        // Toggle Basic <-> Pro group + style Segmented Pill
        binding.tab2BasicGroup.visibility = if (st.isProMode) View.GONE else View.VISIBLE
        binding.tab2ProGroup.visibility = if (st.isProMode) View.VISIBLE else View.GONE
        styleModeSegment(!st.isProMode)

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
        binding.tab2TvBigDb.text = String.format("%+.1f dB", displayDb)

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
        val elev = 2f * resources.displayMetrics.density

        binding.tab2BtnBasic.apply {
            backgroundTintList = ColorStateList.valueOf(if (isBasicActive) cardColor else Color.TRANSPARENT)
            setTextColor(if (isBasicActive) activeText else mutedText)
            elevation = if (isBasicActive) elev else 0f
        }
        binding.tab2BtnPro.apply {
            backgroundTintList = ColorStateList.valueOf(if (!isBasicActive) cardColor else Color.TRANSPARENT)
            setTextColor(if (!isBasicActive) activeText else mutedText)
            elevation = if (!isBasicActive) elev else 0f
        }
    }

    private fun renderAudioStatus(
        isPlaying: Boolean,
        externalOn: Boolean,
        engineStatus: AudioEngineStatus
    ) {
        val trackTitle = engineStatus.trackTitle
        val sid = engineStatus.activeAudioSessionId
        val bands = engineStatus.equalizerBandCount
        val extPkg = engineStatus.externalPackageName

        val statusText = when {
            externalOn && !extPkg.isNullOrBlank() && sid > 0 ->
                getString(R.string.tab2_audio_external_app, extPkg.substringAfterLast('.'), sid, bands)
            externalOn && sid == 0 ->
                getString(R.string.tab2_audio_session0_on, bands)
            externalOn ->
                getString(R.string.tab2_audio_waiting_external)
            isPlaying && trackTitle.isNotBlank() ->
                getString(R.string.tab2_audio_playing, trackTitle, sid)
            trackTitle.isNotBlank() ->
                getString(R.string.tab2_audio_paused, trackTitle)
            else ->
                getString(R.string.tab2_audio_idle)
        }
        binding.tab2TvAudioStatus.text = statusText
    }

    private fun updatePlaybackProgress() {
        val dur = audioEngine.durationMs()
        val pos = audioEngine.currentPositionMs().coerceIn(0, dur.coerceAtLeast(0))
        if (dur > 0) {
            binding.tab2SeekPlayback.isEnabled = true
            if (binding.tab2SeekPlayback.max != dur) {
                binding.tab2SeekPlayback.max = dur
            }
            binding.tab2SeekPlayback.progress = pos
            binding.tab2TvPlaybackTime.text = "${formatMs(pos)} / ${formatMs(dur)}"
        } else {
            binding.tab2SeekPlayback.isEnabled = false
            binding.tab2SeekPlayback.progress = 0
            binding.tab2TvPlaybackTime.text = "00:00 / 00:00"
        }
    }

    private fun formatMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format("%02d:%02d", min, sec)
    }

    private fun requestAudioPermissionIfNeeded() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.RECORD_AUDIO
        }
        if (needed.isNotEmpty()) {
            audioPermissionsLauncher.launch(needed.toTypedArray())
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                audioPermissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            requireContext().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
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
        super.onDestroyView()
        _binding = null
    }
}
