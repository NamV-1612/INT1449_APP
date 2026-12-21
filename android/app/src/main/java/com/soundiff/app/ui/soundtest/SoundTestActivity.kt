package com.soundiff.app.ui.soundtest

import android.content.res.ColorStateList
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.databinding.ActivitySoundTestBinding
import com.soundiff.app.ui.common.SoundiffFonts
import kotlinx.coroutines.launch

/**
 * Man hinh 4 — Trac nghiem Do gu A/B 10 buoc chuyen sau (-12..+12 dB) theo Soft Stone Studio UI.
 * Chay tren SoundTestAudioPlayer doc lap hoan toan voi Tab 2; chi ghi de sach vao EqStateHolder khi bam Ap dung.
 */
class SoundTestActivity : AppCompatActivity() {

    private data class StepMeta(
        @StringRes val titleRes: Int,
        @StringRes val trackRes: Int,
        @StringRes val optionARes: Int,
        @StringRes val optionBRes: Int,
        @StringRes val freqRes: Int,
        @RawRes val sampleResId: Int
    )

    private lateinit var binding: ActivitySoundTestBinding
    private lateinit var audioPlayer: SoundTestAudioPlayer
    private lateinit var segmentViews: List<View>

    private var currentStep = 0
    private var isSyncingSeekBar = false
    private val choices = MutableList(SoundTestCalculator.STEP_COUNT) { AbChoice.A }
    private val deltas = SoundTestCalculator.DEFAULT_B_DELTAS_DB.copyOf()

    private val steps = listOf(
        StepMeta(
            titleRes = R.string.tab2_ab_step1_title,
            trackRes = R.string.tab2_ab_step1_track,
            optionARes = R.string.tab2_ab_step1_a,
            optionBRes = R.string.tab2_ab_step1_b,
            freqRes = R.string.tab2_ab_step1_freq,
            sampleResId = R.raw.sample_step1_bass
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step2_title,
            trackRes = R.string.tab2_ab_step2_track,
            optionARes = R.string.tab2_ab_step2_a,
            optionBRes = R.string.tab2_ab_step2_b,
            freqRes = R.string.tab2_ab_step2_freq,
            sampleResId = R.raw.sample_step1_bass
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step3_title,
            trackRes = R.string.tab2_ab_step3_track,
            optionARes = R.string.tab2_ab_step3_a,
            optionBRes = R.string.tab2_ab_step3_b,
            freqRes = R.string.tab2_ab_step3_freq,
            sampleResId = R.raw.sample_step2_vocal
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step4_title,
            trackRes = R.string.tab2_ab_step4_track,
            optionARes = R.string.tab2_ab_step4_a,
            optionBRes = R.string.tab2_ab_step4_b,
            freqRes = R.string.tab2_ab_step4_freq,
            sampleResId = R.raw.sample_step2_vocal
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step5_title,
            trackRes = R.string.tab2_ab_step5_track,
            optionARes = R.string.tab2_ab_step5_a,
            optionBRes = R.string.tab2_ab_step5_b,
            freqRes = R.string.tab2_ab_step5_freq,
            sampleResId = R.raw.sample_step3_treble
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step6_title,
            trackRes = R.string.tab2_ab_step6_track,
            optionARes = R.string.tab2_ab_step6_a,
            optionBRes = R.string.tab2_ab_step6_b,
            freqRes = R.string.tab2_ab_step6_freq,
            sampleResId = R.raw.sample_step3_treble
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step7_title,
            trackRes = R.string.tab2_ab_step7_track,
            optionARes = R.string.tab2_ab_step7_a,
            optionBRes = R.string.tab2_ab_step7_b,
            freqRes = R.string.tab2_ab_step7_freq,
            sampleResId = R.raw.sample_step4_air
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step8_title,
            trackRes = R.string.tab2_ab_step8_track,
            optionARes = R.string.tab2_ab_step8_a,
            optionBRes = R.string.tab2_ab_step8_b,
            freqRes = R.string.tab2_ab_step8_freq,
            sampleResId = R.raw.sample_step4_air
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step9_title,
            trackRes = R.string.tab2_ab_step9_track,
            optionARes = R.string.tab2_ab_step9_a,
            optionBRes = R.string.tab2_ab_step9_b,
            freqRes = R.string.tab2_ab_step9_freq,
            sampleResId = R.raw.sample_step5_vshape
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step10_title,
            trackRes = R.string.tab2_ab_step10_track,
            optionARes = R.string.tab2_ab_step10_a,
            optionBRes = R.string.tab2_ab_step10_b,
            freqRes = R.string.tab2_ab_step10_freq,
            sampleResId = R.raw.sample_demo_beat
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySoundTestBinding.inflate(layoutInflater)
        setContentView(binding.root)
        volumeControlStream = AudioManager.STREAM_MUSIC

        segmentViews = listOf(
            binding.tab2AbSeg1, binding.tab2AbSeg2, binding.tab2AbSeg3, binding.tab2AbSeg4, binding.tab2AbSeg5,
            binding.tab2AbSeg6, binding.tab2AbSeg7, binding.tab2AbSeg8, binding.tab2AbSeg9, binding.tab2AbSeg10
        )

        // Tam bypass Session 0 truoc khi tam dung nhac Tab 2 de khong khoi dong nham ForegroundService
        val engine = AudioEngine.getInstance(this)
        engine.setAbTestBypass(true)
        engine.pauseIfPlaying()
        audioPlayer = SoundTestAudioPlayer(this)

        setupListeners()
        observePlaybackState()
        renderStep()
        pushPreviewToIsolatedPlayer()
    }

    private fun setupListeners() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                cancelAndFinish()
            }
        })

        binding.tab2AbBtnClose.setOnClickListener { cancelAndFinish() }

        binding.tab2AbBtnPlayPause.setOnClickListener {
            if (audioPlayer.isPlaying.value) {
                audioPlayer.pause()
            } else {
                ensureAuditionPlaying()
            }
        }

        binding.tab2AbCardA.setOnClickListener {
            choices[currentStep] = AbChoice.A
            ensureAuditionIfIdle()
            renderStep()
            pushPreviewToIsolatedPlayer()
        }

        binding.tab2AbCardB.setOnClickListener {
            choices[currentStep] = AbChoice.B
            ensureAuditionIfIdle()
            renderStep()
            pushPreviewToIsolatedPlayer()
        }

        binding.tab2AbSeekB.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || isSyncingSeekBar) return
                choices[currentStep] = AbChoice.B
                deltas[currentStep] = (progress / 2f) - 12f
                renderStep()
                pushPreviewToIsolatedPlayer()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                ensureAuditionIfIdle()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.tab2AbBtnMinus.setOnClickListener {
            nudgeCurrentDelta(-1)
        }

        binding.tab2AbBtnPlus.setOnClickListener {
            nudgeCurrentDelta(1)
        }

        binding.tab2AbBtnPrev.setOnClickListener {
            if (currentStep > 0) {
                currentStep--
                switchStepTrackIfPlaying()
                renderStep()
                pushPreviewToIsolatedPlayer()
            } else {
                cancelAndFinish()
            }
        }

        binding.tab2AbBtnNext.setOnClickListener {
            if (currentStep < SoundTestCalculator.STEP_COUNT - 1) {
                currentStep++
                switchStepTrackIfPlaying()
                renderStep()
                pushPreviewToIsolatedPlayer()
            } else {
                applyAndFinish()
            }
        }
    }

    private fun observePlaybackState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                audioPlayer.isPlaying.collect { playing ->
                    renderPlaybackStatus(playing)
                }
            }
        }
    }

    private fun nudgeCurrentDelta(dir: Int) {
        choices[currentStep] = AbChoice.B
        deltas[currentStep] = SoundTestCalculator.nudgeDelta(deltas[currentStep], dir)
        ensureAuditionIfIdle()
        renderStep()
        pushPreviewToIsolatedPlayer()
    }

    private fun ensureAuditionIfIdle() {
        if (!audioPlayer.isPlaying.value) {
            ensureAuditionPlaying()
        }
    }

    private fun ensureAuditionPlaying() {
        audioPlayer.playRaw(steps[currentStep].sampleResId)
        pushPreviewToIsolatedPlayer()
    }

    private fun switchStepTrackIfPlaying() {
        if (audioPlayer.isPlaying.value) {
            ensureAuditionPlaying()
        }
    }

    private fun pushPreviewToIsolatedPlayer() {
        val preview = SoundTestCalculator.previewForStep(
            stepIndex = currentStep,
            choice = choices[currentStep],
            bDeltaDb = deltas[currentStep]
        )
        audioPlayer.updatePreview(
            bands5Db = preview.bands5Db,
            bassBoostPercent = preview.bassBoostPercent,
            virtualizerPercent = preview.virtualizerPercent
        )
    }

    private fun applyAndFinish() {
        audioPlayer.release()
        EqStateHolder.update { current ->
            SoundTestCalculator.applyResultCleanly(current, choices, deltas)
        }
        Toast.makeText(this, R.string.tab2_ab_applied_toast, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun cancelAndFinish() {
        audioPlayer.release()
        finish()
    }

    override fun onDestroy() {
        audioPlayer.release()
        AudioEngine.getInstance(this).setAbTestBypass(false)
        super.onDestroy()
    }

    private fun renderStep() {
        val meta = steps[currentStep]
        val chosen = choices[currentStep]
        val deltaB = deltas[currentStep]
        val aDb = SoundTestCalculator.aLabelDb(currentStep)

        val accent = ContextCompat.getColor(this, R.color.studio_accent)
        val trackColor = ContextCompat.getColor(this, R.color.studio_track)
        val cardColor = ContextCompat.getColor(this, R.color.studio_card)
        val softColor = ContextCompat.getColor(this, R.color.studio_card_soft)
        val sheetStroke = ContextCompat.getColor(this, R.color.studio_sheet_stroke)
        val textPrimary = ContextCompat.getColor(this, R.color.studio_text)
        val textMuted = ContextCompat.getColor(this, R.color.studio_text_muted)
        val selMuted = ContextCompat.getColor(this, R.color.studio_sel_muted)
        val white = ContextCompat.getColor(this, R.color.white)
        val slate = ContextCompat.getColor(this, R.color.studio_slate)
        val density = resources.displayMetrics.density
        val stroke1dp = (1f * density).toInt().coerceAtLeast(1)

        binding.tab2AbTvStepCount.text = "${currentStep + 1}/${SoundTestCalculator.STEP_COUNT}"
        binding.tab2AbProgressBar.max = SoundTestCalculator.STEP_COUNT
        binding.tab2AbProgressBar.progress = currentStep + 1
        segmentViews.forEachIndexed { idx, seg ->
            seg.backgroundTintList = ColorStateList.valueOf(
                if (idx <= currentStep) accent else trackColor
            )
        }

        binding.tab2AbTvStepTitle.setText(meta.titleRes)
        binding.tab2AbTvTrackFreq.setText(meta.trackRes)
        binding.tab2AbTvTitleA.setText(meta.optionARes)
        binding.tab2AbTvSubA.text = String.format("%+.1f dB", aDb)

        binding.tab2AbTvTitleB.setText(meta.optionBRes)
        val freqText = getString(meta.freqRes)
        binding.tab2AbTvSubB.text = String.format("%+.1f dB @ %s", deltaB, freqText)

        val selectedTag = getString(R.string.tab2_ab_active_tag)
        val tagA = getString(R.string.tab2_ab_sample_a_tag)
        val tagB = getString(R.string.tab2_ab_sample_b_tag)
        val isA = chosen == AbChoice.A

        // Card A styling (Bronze gradient when selected)
        if (isA) {
            binding.tab2AbCardA.setCardBackgroundColor(Color.TRANSPARENT)
            binding.tab2AbCardA.strokeWidth = 0
            binding.tab2AbInnerA.setBackgroundResource(R.drawable.bg_tab2_selected_bronze_20)
            binding.tab2AbBadgeA.setBackgroundResource(R.drawable.bg_item_icon_box_selected)
            binding.tab2AbBadgeA.setTextColor(white)
            binding.tab2AbTvTagA.text = "$tagA · $selectedTag"
            binding.tab2AbTvTagA.setTextColor(selMuted)
            binding.tab2AbTvTitleA.setTextColor(white)
            binding.tab2AbTvSubA.setTextColor(selMuted)
            binding.tab2AbWavePillA.visibility = View.VISIBLE
        } else {
            binding.tab2AbCardA.setCardBackgroundColor(cardColor)
            binding.tab2AbCardA.strokeColor = sheetStroke
            binding.tab2AbCardA.strokeWidth = stroke1dp
            binding.tab2AbInnerA.background = null
            binding.tab2AbBadgeA.setBackgroundResource(R.drawable.bg_search_box)
            binding.tab2AbBadgeA.setTextColor(textPrimary)
            binding.tab2AbTvTagA.text = tagA
            binding.tab2AbTvTagA.setTextColor(textMuted)
            binding.tab2AbTvTitleA.setTextColor(textPrimary)
            binding.tab2AbTvSubA.setTextColor(textMuted)
            binding.tab2AbWavePillA.visibility = View.GONE
        }

        // Card B styling (Bronze gradient when selected)
        val isB = !isA
        binding.tab2AbSeekB.progressTintList = ColorStateList.valueOf(if (isB) white else accent)
        binding.tab2AbSeekB.progressBackgroundTintList = ColorStateList.valueOf(
            if (isB) Color.argb(78, 255, 255, 255) else trackColor
        )
        isSyncingSeekBar = true
        binding.tab2AbSeekB.progress = ((deltaB + 12f) * 2f).toInt().coerceIn(0, 48)
        isSyncingSeekBar = false

        if (isB) {
            binding.tab2AbCardB.setCardBackgroundColor(Color.TRANSPARENT)
            binding.tab2AbCardB.strokeWidth = 0
            binding.tab2AbInnerB.setBackgroundResource(R.drawable.bg_tab2_selected_bronze_20)
            binding.tab2AbBadgeB.setBackgroundResource(R.drawable.bg_item_icon_box_selected)
            binding.tab2AbBadgeB.setTextColor(white)
            binding.tab2AbTvTagB.text = "$tagB · $selectedTag"
            binding.tab2AbTvTagB.setTextColor(selMuted)
            binding.tab2AbTvTitleB.setTextColor(white)
            binding.tab2AbTvSubB.setTextColor(selMuted)
            binding.tab2AbWavePillB.visibility = View.VISIBLE

            val glassBtnColor = Color.argb(56, 255, 255, 255)
            binding.tab2AbBtnMinus.backgroundTintList = ColorStateList.valueOf(glassBtnColor)
            binding.tab2AbBtnMinus.setTextColor(white)
            binding.tab2AbBtnPlus.backgroundTintList = ColorStateList.valueOf(glassBtnColor)
            binding.tab2AbBtnPlus.setTextColor(white)
        } else {
            binding.tab2AbCardB.setCardBackgroundColor(cardColor)
            binding.tab2AbCardB.strokeColor = sheetStroke
            binding.tab2AbCardB.strokeWidth = stroke1dp
            binding.tab2AbInnerB.background = null
            binding.tab2AbBadgeB.setBackgroundResource(R.drawable.bg_search_box)
            binding.tab2AbBadgeB.setTextColor(accent)
            binding.tab2AbTvTagB.text = tagB
            binding.tab2AbTvTagB.setTextColor(accent)
            binding.tab2AbTvTitleB.setTextColor(textPrimary)
            binding.tab2AbTvSubB.setTextColor(textMuted)
            binding.tab2AbWavePillB.visibility = View.GONE

            binding.tab2AbBtnMinus.backgroundTintList = ColorStateList.valueOf(softColor)
            binding.tab2AbBtnMinus.setTextColor(textPrimary)
            binding.tab2AbBtnPlus.backgroundTintList = ColorStateList.valueOf(softColor)
            binding.tab2AbBtnPlus.setTextColor(textPrimary)
        }

        val displayDelta = if (isA) aDb else deltaB
        binding.tab2AbTvDeltaBig.text = SoundiffFonts.formatDbWithUnit(
            context = this,
            db = displayDelta,
            unitColor = accent,
            unitSizeSp = 11
        )
        binding.tab2AbTvHeadphone.text =
            (EqStateHolder.state.value.selectedHeadphone?.name ?: getString(R.string.tab2_default_hp)).uppercase()

        val previewResult = SoundTestCalculator.buildFinalResult(choices, deltas)
        binding.tab2AbTvSummary.text = getString(
            R.string.tab2_ab_summary_fmt,
            previewResult.proOffsets[0],
            previewResult.proOffsets[1],
            previewResult.proOffsets[2],
            previewResult.proOffsets[3],
            previewResult.proOffsets[4]
        )

        binding.tab2AbBtnPrev.setText(
            if (currentStep == 0) R.string.tab2_ab_cancel else R.string.tab2_ab_prev
        )
        if (currentStep == SoundTestCalculator.STEP_COUNT - 1) {
            binding.tab2AbBtnNext.setText(R.string.tab2_ab_apply)
            binding.tab2AbBtnNext.backgroundTintList = ColorStateList.valueOf(accent)
        } else {
            binding.tab2AbBtnNext.text = getString(
                R.string.tab2_ab_next_step_fmt,
                currentStep + 2,
                SoundTestCalculator.STEP_COUNT
            )
            binding.tab2AbBtnNext.backgroundTintList = ColorStateList.valueOf(slate)
        }

        renderPlaybackStatus(audioPlayer.isPlaying.value)
    }

    private fun renderPlaybackStatus(isPlaying: Boolean) {
        val white = ContextCompat.getColor(this, R.color.white)
        binding.tab2AbBtnPlayPause.setText(
            if (isPlaying) R.string.tab2_ab_pause else R.string.tab2_ab_play
        )
        binding.tab2AbBtnPlayPause.setIconResource(
            if (isPlaying) R.drawable.ic_tab2_pause else R.drawable.ic_tab2_play
        )

        val chosen = choices[currentStep]
        binding.tab2AbWaveA.setWaveColor(white)
        binding.tab2AbWaveB.setWaveColor(white)
        binding.tab2AbWaveA.setAnimated(isPlaying && chosen == AbChoice.A)
        binding.tab2AbWaveB.setAnimated(isPlaying && chosen == AbChoice.B)

        val activeDb = if (chosen == AbChoice.B) deltas[currentStep] else SoundTestCalculator.aLabelDb(currentStep)
        val deltaText = String.format("%+.1f", activeDb)
        binding.tab2AbTvPreviewStatus.text = if (isPlaying) {
            getString(R.string.tab2_ab_previewing_fmt, chosen.name, deltaText)
        } else {
            getString(R.string.tab2_ab_preview_paused)
        }
    }
}
