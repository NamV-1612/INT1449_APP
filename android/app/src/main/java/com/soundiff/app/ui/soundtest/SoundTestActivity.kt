package com.soundiff.app.ui.soundtest

import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.databinding.ActivitySoundTestBinding
import kotlinx.coroutines.launch

/**
 * Màn hình 4 — Trắc nghiệm Đo gu A/B 5 bước (`1/5 -> 5/5`) cho phép nghe thử trực tiếp qua AudioEngine.
 * Đọc snapshot ban đầu từ EqStateHolder: nếu Hủy/Back sẽ hoàn tác thông số cũ; bấm Áp dụng ở bước 5/5 sẽ cộng dồn vào EqStateHolder.
 */
class SoundTestActivity : AppCompatActivity() {

    private data class StepMeta(
        @StringRes val titleRes: Int,
        @StringRes val trackRes: Int,
        @StringRes val optionARes: Int,
        @StringRes val optionBRes: Int,
        @StringRes val freqRes: Int
    )

    private lateinit var binding: ActivitySoundTestBinding
    private lateinit var audioEngine: AudioEngine
    private lateinit var initialState: EqUiState

    private var wasPlayingOnOpen = false
    private var startedPlaybackHere = false
    private var hasApplied = false
    private var isCancelled = false

    private var currentStep = 0
    private val choices = MutableList(SoundTestCalculator.STEP_COUNT) { AbChoice.A }
    private val deltas = SoundTestCalculator.DEFAULT_DELTAS_DB.copyOf()

    private val steps = listOf(
        StepMeta(
            titleRes = R.string.tab2_ab_step1_title,
            trackRes = R.string.tab2_ab_step1_track,
            optionARes = R.string.tab2_ab_step1_a,
            optionBRes = R.string.tab2_ab_step1_b,
            freqRes = R.string.tab2_ab_step1_freq
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step2_title,
            trackRes = R.string.tab2_ab_step2_track,
            optionARes = R.string.tab2_ab_step2_a,
            optionBRes = R.string.tab2_ab_step2_b,
            freqRes = R.string.tab2_ab_step2_freq
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step3_title,
            trackRes = R.string.tab2_ab_step3_track,
            optionARes = R.string.tab2_ab_step3_a,
            optionBRes = R.string.tab2_ab_step3_b,
            freqRes = R.string.tab2_ab_step3_freq
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step4_title,
            trackRes = R.string.tab2_ab_step4_track,
            optionARes = R.string.tab2_ab_step4_a,
            optionBRes = R.string.tab2_ab_step4_b,
            freqRes = R.string.tab2_ab_step4_freq
        ),
        StepMeta(
            titleRes = R.string.tab2_ab_step5_title,
            trackRes = R.string.tab2_ab_step5_track,
            optionARes = R.string.tab2_ab_step5_a,
            optionBRes = R.string.tab2_ab_step5_b,
            freqRes = R.string.tab2_ab_step5_freq
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySoundTestBinding.inflate(layoutInflater)
        setContentView(binding.root)

        audioEngine = AudioEngine.getInstance(this)
        val currentSnapshot = EqStateHolder.state.value
        initialState = currentSnapshot.copy(
            basicOffsets = currentSnapshot.basicOffsets.copyOf(),
            proOffsets = currentSnapshot.proOffsets.copyOf()
        )
        wasPlayingOnOpen = currentSnapshot.isPlaying

        setupListeners()
        observePlaybackState()
        renderStep()
        pushPreviewStateToHolder()
    }

    private fun setupListeners() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                cancelAndFinish()
            }
        })

        binding.tab2AbBtnClose.setOnClickListener { cancelAndFinish() }

        binding.tab2AbBtnPlayPause.setOnClickListener {
            if (EqStateHolder.state.value.isPlaying) {
                audioEngine.pauseIfPlaying()
            } else {
                ensureAuditionPlaying()
            }
            pushPreviewStateToHolder()
        }

        binding.tab2AbCardA.setOnClickListener {
            choices[currentStep] = AbChoice.A
            ensureAuditionIfIdle()
            renderStep()
            pushPreviewStateToHolder()
        }

        binding.tab2AbCardB.setOnClickListener {
            choices[currentStep] = AbChoice.B
            ensureAuditionIfIdle()
            renderStep()
            pushPreviewStateToHolder()
        }

        binding.tab2AbBtnMinus.setOnClickListener {
            nudgeCurrentDelta(-1)
        }

        binding.tab2AbBtnPlus.setOnClickListener {
            nudgeCurrentDelta(1)
        }

        binding.tab2AbBtnPrev.setOnClickListener {
            if (currentStep > 0) {
                currentStep--
                renderStep()
                pushPreviewStateToHolder()
            } else {
                cancelAndFinish()
            }
        }

        binding.tab2AbBtnNext.setOnClickListener {
            if (currentStep < SoundTestCalculator.STEP_COUNT - 1) {
                currentStep++
                renderStep()
                pushPreviewStateToHolder()
            } else {
                applyAndFinish()
            }
        }
    }

    private fun observePlaybackState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                EqStateHolder.state.collect { st ->
                    renderPlaybackStatus(st.isPlaying)
                }
            }
        }
    }

    private fun nudgeCurrentDelta(dir: Int) {
        choices[currentStep] = AbChoice.B
        deltas[currentStep] = SoundTestCalculator.nudgeDelta(deltas[currentStep], dir)
        ensureAuditionIfIdle()
        renderStep()
        pushPreviewStateToHolder()
    }

    private fun ensureAuditionIfIdle() {
        val st = EqStateHolder.state.value
        if (!st.isPlaying && !st.externalAppsEnabled) {
            ensureAuditionPlaying()
        }
    }

    private fun ensureAuditionPlaying() {
        audioEngine.togglePlayPauseSample()
        if (!wasPlayingOnOpen) {
            startedPlaybackHere = true
        }
    }

    private fun pushPreviewStateToHolder() {
        val preview = SoundTestCalculator.applyStepPreview(
            baseline = initialState,
            stepIndex = currentStep,
            choice = choices[currentStep],
            deltaDb = deltas[currentStep]
        )
        EqStateHolder.update { current ->
            current.copy(
                eqEnabled = preview.eqEnabled,
                isProMode = preview.isProMode,
                basicOffsets = preview.basicOffsets,
                proOffsets = preview.proOffsets,
                virtualizerPercent = preview.virtualizerPercent
            )
        }
    }

    private fun applyAndFinish() {
        val applied = SoundTestCalculator.applyAllSteps(initialState, choices, deltas)
        hasApplied = true
        EqStateHolder.update { current ->
            current.copy(
                eqEnabled = applied.eqEnabled,
                isProMode = initialState.isProMode,
                basicOffsets = applied.basicOffsets,
                proOffsets = applied.proOffsets,
                virtualizerPercent = applied.virtualizerPercent
            )
        }
        if (startedPlaybackHere && !wasPlayingOnOpen) {
            audioEngine.pauseIfPlaying()
        }
        Toast.makeText(this, R.string.tab2_ab_applied_toast, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun cancelAndFinish() {
        restoreBaselineIfNeeded()
        if (startedPlaybackHere && !wasPlayingOnOpen) {
            audioEngine.pauseIfPlaying()
        }
        finish()
    }

    private fun restoreBaselineIfNeeded() {
        if (hasApplied || isCancelled) return
        isCancelled = true
        EqStateHolder.update { current ->
            current.copy(
                eqEnabled = initialState.eqEnabled,
                isProMode = initialState.isProMode,
                basicOffsets = initialState.basicOffsets.copyOf(),
                proOffsets = initialState.proOffsets.copyOf(),
                virtualizerPercent = initialState.virtualizerPercent
            )
        }
    }

    override fun onDestroy() {
        if (isFinishing && !hasApplied) {
            restoreBaselineIfNeeded()
            if (startedPlaybackHere && !wasPlayingOnOpen) {
                audioEngine.pauseIfPlaying()
            }
        }
        super.onDestroy()
    }

    private fun renderStep() {
        val meta = steps[currentStep]
        val chosen = choices[currentStep]
        val deltaB = deltas[currentStep]
        val activeColor = ContextCompat.getColor(this, R.color.studio_accent)
        val mutedColor = ContextCompat.getColor(this, R.color.studio_text_muted)
        val trackColor = ContextCompat.getColor(this, R.color.studio_track)
        val hairlineColor = ContextCompat.getColor(this, R.color.studio_hairline)
        val density = resources.displayMetrics.density

        binding.tab2AbTvStepCount.text = "${currentStep + 1}/5"
        listOf(
            binding.tab2AbStepBar1,
            binding.tab2AbStepBar2,
            binding.tab2AbStepBar3,
            binding.tab2AbStepBar4,
            binding.tab2AbStepBar5
        ).forEachIndexed { idx, bar ->
            bar.setBackgroundColor(if (idx <= currentStep) activeColor else trackColor)
        }

        binding.tab2AbTvStepTitle.setText(meta.titleRes)
        binding.tab2AbTvTrackFreq.setText(meta.trackRes)
        binding.tab2AbTvTitleA.setText(meta.optionARes)
        binding.tab2AbTvSubA.text = "+0.0 dB"

        binding.tab2AbTvTitleB.setText(meta.optionBRes)
        val freqText = getString(meta.freqRes)
        binding.tab2AbTvSubB.text = String.format("+%.1f dB @ %s", deltaB, freqText)

        val selectedTag = getString(R.string.tab2_ab_active_tag)
        val tagA = getString(R.string.tab2_ab_sample_a_tag)
        val tagB = getString(R.string.tab2_ab_sample_b_tag)

        val isA = chosen == AbChoice.A
        binding.tab2AbTvTagA.text = if (isA) "$tagA · $selectedTag" else tagA
        binding.tab2AbTvTagA.setTextColor(if (isA) activeColor else mutedColor)
        binding.tab2AbCardA.strokeColor = if (isA) activeColor else hairlineColor
        binding.tab2AbCardA.strokeWidth = ((if (isA) 2f else 1f) * density).toInt()

        binding.tab2AbTvTagB.text = if (!isA) "$tagB · $selectedTag" else tagB
        binding.tab2AbTvTagB.setTextColor(if (!isA) activeColor else mutedColor)
        binding.tab2AbCardB.strokeColor = if (!isA) activeColor else hairlineColor
        binding.tab2AbCardB.strokeWidth = ((if (!isA) 2f else 1f) * density).toInt()

        val displayDelta = if (isA) 0.0f else deltaB
        binding.tab2AbTvDeltaBig.text = String.format("+%.1f dB", displayDelta)
        binding.tab2AbTvHeadphone.text =
            initialState.selectedHeadphone?.name ?: getString(R.string.tab2_default_hp)

        binding.tab2AbBtnPrev.setText(
            if (currentStep == 0) R.string.tab2_ab_cancel else R.string.tab2_ab_prev
        )
        binding.tab2AbBtnNext.setText(
            if (currentStep == SoundTestCalculator.STEP_COUNT - 1) R.string.tab2_ab_apply else R.string.tab2_ab_next
        )

        renderPlaybackStatus(EqStateHolder.state.value.isPlaying)
    }

    private fun renderPlaybackStatus(isPlaying: Boolean) {
        binding.tab2AbBtnPlayPause.setText(
            if (isPlaying) R.string.tab2_ab_pause else R.string.tab2_ab_play
        )
        val chosen = choices[currentStep]
        val deltaText = if (chosen == AbChoice.B) {
            String.format("+%.1f", deltas[currentStep])
        } else {
            "+0.0"
        }
        binding.tab2AbTvPreviewStatus.text = if (isPlaying) {
            getString(R.string.tab2_ab_previewing_fmt, chosen.name, deltaText)
        } else {
            getString(R.string.tab2_ab_preview_paused)
        }
    }
}
