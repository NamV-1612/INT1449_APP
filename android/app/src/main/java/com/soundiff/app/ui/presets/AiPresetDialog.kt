package com.soundiff.app.ui.presets

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.AiPromptContext
import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.HardwareModTag
import com.soundiff.app.data.ListeningContext
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import com.soundiff.app.databinding.DialogAiPresetBinding
import com.soundiff.app.databinding.ItemAiPresetBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

internal data class AiBandComparison(
    val beforeDb: Float,
    val afterDb: Float,
    val deltaDb: Float
)

internal data class AiRecommendationUiState(
    val presetId: String,
    val isCurrentMode: Boolean,
    val isFromGemini: Boolean,
    val showFallbackNotice: Boolean,
    val fallbackReason: String?,
    val finalGainsDb: List<Float>,
    val matchedTraits: Set<PresetTrait>,
    val customExplanation: String? = null,
    val baselineGainsDb: List<Float> = emptyList(),
    val isManualCatalog: Boolean = false
)

internal object AiPresetUiMapper {
    private const val DELTA_EPSILON = 0.05f

    fun buildBandComparisons(before5Bands: FloatArray, afterGains: List<Float>): List<AiBandComparison> =
        List(CatalogPreset.BAND_COUNT) { index ->
            val rawBefore = before5Bands.getOrElse(index) { 0f }
            val before = if (rawBefore.isFinite()) rawBefore else 0f
            val rawAfter = afterGains.getOrElse(index) { 0f }
            val safeAfter = if (rawAfter.isFinite()) rawAfter else 0f
            val after = safeAfter.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
            AiBandComparison(beforeDb = before, afterDb = after, deltaDb = after - before)
        }

    fun formatSignedDb(value: Float): String {
        val clean = if (abs(value) < DELTA_EPSILON) 0f else value
        return String.format(Locale.US, "%+.1f", clean)
    }

    fun fromAdvisorRecommendation(
        recommendation: AiEqAdvisor.Recommendation,
        showFallbackNotice: Boolean
    ): AiRecommendationUiState = AiRecommendationUiState(
        presetId = recommendation.presetId,
        isCurrentMode = recommendation.isCurrentMode,
        isFromGemini = recommendation.isFromGemini,
        showFallbackNotice = showFallbackNotice && !recommendation.isFromGemini,
        fallbackReason = recommendation.fallbackReason,
        finalGainsDb = recommendation.finalGainsDb,
        matchedTraits = recommendation.matchedTraits,
        customExplanation = recommendation.explanation.takeIf { it.isNotBlank() },
        baselineGainsDb = recommendation.baselineGainsDb.ifEmpty {
            List(CatalogPreset.BAND_COUNT) { 0f }
        },
        isManualCatalog = false
    )

    fun fromCatalogPreset(
        preset: CatalogPreset,
        current5Bands: FloatArray = FloatArray(CatalogPreset.BAND_COUNT)
    ): AiRecommendationUiState = AiRecommendationUiState(
        presetId = preset.id,
        isCurrentMode = false,
        isFromGemini = false,
        showFallbackNotice = false,
        fallbackReason = null,
        finalGainsDb = preset.gainsDb,
        matchedTraits = preset.traits,
        customExplanation = null,
        baselineGainsDb = List(CatalogPreset.BAND_COUNT) { idx ->
            current5Bands.getOrElse(idx) { 0f }
        },
        isManualCatalog = true
    )

    @StringRes
    fun fallbackNoticeRes(reason: String?): Int = when {
        reason == "missing_api_key" -> R.string.tab1_ai_fallback_missing_key
        reason == "network_error" || reason == "timeout" -> R.string.tab1_ai_fallback_network
        reason == "empty_prompt" -> R.string.tab1_ai_fallback_empty_prompt
        reason == "http_429" || reason == "http_503" || reason == "http_500" -> R.string.tab1_ai_fallback_quota
        else -> R.string.tab1_ai_fallback_notice
    }
}

class AiPresetDialog : DialogFragment() {
    private var _binding: DialogAiPresetBinding? = null
    private val binding get() = requireNotNull(_binding)

    private var prompt = ""
    private var selectedHardwareMod: HardwareModTag = HardwareModTag.STOCK
    private val excludedPresetIds = mutableSetOf<String>()
    private lateinit var baselineSnapshot: AiListeningSnapshot
    private var uiState = AiPresetUiMapper.fromAdvisorRecommendation(
        recommendation = AiEqAdvisor.recommend(""),
        showFallbackNotice = false
    )
    private lateinit var presetAdapter: AiPresetAdapter
    private var requestJob: Job? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogAiPresetBinding.inflate(LayoutInflater.from(requireContext()))

        val initialState = EqStateHolder.state.value
        baselineSnapshot = AiPromptContext.buildSnapshot(initialState, selectedHardwareMod)
        bindContextSummary(initialState.context)
        bindHardwareModChips()
        bindDynamicQuickChips(initialState)

        presetAdapter = AiPresetAdapter(PresetCatalog.all) { selected ->
            requestJob?.cancel()
            setLoading(false)
            excludedPresetIds.clear()
            uiState = AiPresetUiMapper.fromCatalogPreset(selected, baselineSnapshot.current5BandsDb)
            renderRecommendation()
        }
        binding.rvAiPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAiPresets.adapter = presetAdapter

        binding.btnAiClose.setOnClickListener { dismiss() }
        binding.btnAiSend.setOnClickListener { analyze(binding.etAiDescription.text?.toString().orEmpty()) }
        binding.etAiDescription.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND && binding.btnAiSend.isEnabled) {
                analyze(binding.etAiDescription.text?.toString().orEmpty())
                true
            } else {
                false
            }
        }
        binding.btnAiAnotherSuggestion.setOnClickListener { requestAnotherSuggestion() }
        binding.btnAiApply.setOnClickListener {
            val gains = uiState.finalGainsDb
                .map { it.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB) }
                .toFloatArray()
            EqStateHolder.update { state ->
                state.withSyncedProOffsets(gains).copy(eqEnabled = true, isProMode = true)
            }
            dismiss()
        }

        renderRecommendation()

        return Dialog(requireContext()).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(binding.root)
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.let { window ->
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            val dm = resources.displayMetrics
            val sheetWidth = (dm.widthPixels * 0.94f).toInt()
            val sheetHeight = (dm.heightPixels * 0.85f).toInt()
            window.setLayout(sheetWidth, sheetHeight)
            window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            window.attributes = window.attributes.apply {
                y = (12f * dm.density).toInt()
            }
        }
    }

    private fun bindContextSummary(listeningContext: ListeningContext) {
        val ctxLabel = when (listeningContext) {
            ListeningContext.CUSTOM -> getString(R.string.tab1_profile_custom)
            ListeningContext.NIGHT -> getString(R.string.tab1_profile_night)
            ListeningContext.STREET -> getString(R.string.tab1_profile_street)
            ListeningContext.FPS -> getString(R.string.tab1_profile_fps)
        }
        binding.tvAiContextSummary.text = getString(
            R.string.tab1_ai_context_fmt,
            baselineSnapshot.headphoneName,
            baselineSnapshot.headphoneType,
            ctxLabel
        )
    }

    private fun bindHardwareModChips() {
        binding.chipGroupAiHardware.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedHardwareMod = when (checkedId) {
                R.id.chipAiModNoFilter -> HardwareModTag.NO_FILTER_MOD
                R.id.chipAiModFoam -> HardwareModTag.FOAM_TIPS
                else -> HardwareModTag.STOCK
            }
            baselineSnapshot = AiPromptContext.buildSnapshot(EqStateHolder.state.value, selectedHardwareMod)
            bindContextSummary(EqStateHolder.state.value.context)
        }
    }

    private fun bindDynamicQuickChips(initialState: EqUiState) {
        val prompts = AiPromptContext.quickPromptsFor(requireContext(), initialState)
        quickChipViews().forEachIndexed { index, chip ->
            val quickPrompt = prompts.getOrNull(index)
            if (quickPrompt == null) {
                chip.visibility = View.GONE
            } else {
                chip.visibility = View.VISIBLE
                chip.text = quickPrompt.label
                chip.setOnClickListener { analyze(quickPrompt.query) }
            }
        }
    }

    private fun quickChipViews(): List<Chip> = listOf(
        binding.chipAiBass,
        binding.chipAiVocal,
        binding.chipAiComfort,
        binding.chipAiGaming
    )

    private fun analyze(input: String) {
        prompt = input.trim()
        excludedPresetIds.clear()
        baselineSnapshot = AiPromptContext.buildSnapshot(EqStateHolder.state.value, selectedHardwareMod)
        binding.etAiDescription.setText(prompt)
        binding.etAiDescription.setSelection(binding.etAiDescription.text?.length ?: 0)
        val keyboard = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(binding.etAiDescription.windowToken, 0)
        launchRecommendation(prompt, emptySet())
    }

    private fun requestAnotherSuggestion() {
        if (excludedPresetIds.size >= PresetCatalog.all.size) {
            excludedPresetIds.clear()
        }
        val currentId = if (uiState.isCurrentMode) {
            GeminiEqClient.CURRENT_BASE_PRESET_ID
        } else {
            uiState.presetId
        }
        excludedPresetIds += currentId
        launchRecommendation(prompt, excludedPresetIds.toSet())
    }

    private fun launchRecommendation(query: String, excluded: Set<String>) {
        requestJob?.cancel()
        val languageTag = getString(R.string.lang_code)
        requestJob = lifecycleScope.launch {
            setLoading(true)
            try {
                val recommendation = withContext(Dispatchers.IO) {
                    AiEqAdvisor.recommendWithAi(
                        description = query,
                        snapshot = baselineSnapshot,
                        languageTag = languageTag,
                        excludedPresetIds = excluded
                    )
                }
                if (_binding == null) return@launch
                uiState = AiPresetUiMapper.fromAdvisorRecommendation(
                    recommendation = recommendation,
                    showFallbackNotice = !recommendation.isFromGemini
                )
                renderRecommendation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (_binding == null) return@launch
                val fallback = AiEqAdvisor.recommend(query, excluded)
                uiState = AiPresetUiMapper.fromAdvisorRecommendation(
                    recommendation = fallback.copy(
                        isFromGemini = false,
                        fallbackReason = "unexpected_error"
                    ),
                    showFallbackNotice = true
                )
                renderRecommendation()
            } finally {
                if (_binding != null) {
                    setLoading(false)
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.llAiLoading.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnAiSend.isEnabled = !loading
        binding.btnAiAnotherSuggestion.isEnabled = !loading
        binding.btnAiApply.isEnabled = !loading
        binding.etAiDescription.isEnabled = !loading
        quickChipViews().forEach { it.isEnabled = !loading }
        binding.chipAiModStock.isEnabled = !loading
        binding.chipAiModNoFilter.isEnabled = !loading
        binding.chipAiModFoam.isEnabled = !loading
    }

    private fun renderRecommendation() {
        val ctx = requireContext()
        if (uiState.isFromGemini) {
            binding.tvAiSourceBadge.text = getString(R.string.tab1_ai_badge_gemini)
            binding.tvAiSourceBadge.setTextColor(ContextCompat.getColor(ctx, R.color.studio_dot_green))
            binding.tvAiSourceBadge.setBackgroundResource(R.drawable.bg_pick_pill)
        } else {
            binding.tvAiSourceBadge.text = getString(R.string.tab1_ai_badge_offline)
            val textColorRes = if (uiState.showFallbackNotice) {
                R.color.studio_dot_warn
            } else {
                R.color.studio_text_muted
            }
            binding.tvAiSourceBadge.setTextColor(ContextCompat.getColor(ctx, textColorRes))
            binding.tvAiSourceBadge.setBackgroundResource(R.drawable.bg_search_box)
        }

        if (!uiState.isFromGemini && uiState.showFallbackNotice) {
            binding.tvAiFallbackNotice.setText(AiPresetUiMapper.fallbackNoticeRes(uiState.fallbackReason))
            binding.tvAiFallbackNotice.visibility = View.VISIBLE
        } else {
            binding.tvAiFallbackNotice.visibility = View.GONE
        }

        if (uiState.isCurrentMode) {
            binding.tvAiMatchedPreset.text = getString(R.string.tab1_ai_current_eq_label)
            presetAdapter.setSelected(null)
        } else {
            val preset = PresetCatalog.get(uiState.presetId) ?: PresetCatalog.all.first()
            binding.tvAiMatchedPreset.text = getString(preset.nameRes)
            presetAdapter.setSelected(preset.id)
        }

        binding.tvAiMatchedGains.text = gainBadge(uiState.finalGainsDb)
        renderBandComparisons(ctx)

        binding.tvAiExplanation.text = when {
            !uiState.customExplanation.isNullOrBlank() -> uiState.customExplanation
            uiState.isCurrentMode -> getString(R.string.tab1_ai_current_mode_hint)
            else -> explain(uiState.matchedTraits)
        }
    }

    private fun renderBandComparisons(context: Context) {
        val compareBefore = uiState.baselineGainsDb.let { list ->
            if (list.size == CatalogPreset.BAND_COUNT) list.toFloatArray() else baselineSnapshot.current5BandsDb
        }
        binding.tvAiCompareHeading.text = if (uiState.isCurrentMode || uiState.isManualCatalog) {
            getString(R.string.tab1_ai_compare_heading_current)
        } else {
            val basePreset = PresetCatalog.get(uiState.presetId) ?: PresetCatalog.all.first()
            getString(R.string.tab1_ai_compare_heading_base, getString(basePreset.nameRes))
        }
        val comparisons = AiPresetUiMapper.buildBandComparisons(
            compareBefore,
            uiState.finalGainsDb
        )
        val rows = listOf(
            Triple(binding.tvAiBand60Before, binding.tvAiBand60After, binding.tvAiBand60Delta),
            Triple(binding.tvAiBand230Before, binding.tvAiBand230After, binding.tvAiBand230Delta),
            Triple(binding.tvAiBand910Before, binding.tvAiBand910After, binding.tvAiBand910Delta),
            Triple(binding.tvAiBand3k6Before, binding.tvAiBand3k6After, binding.tvAiBand3k6Delta),
            Triple(binding.tvAiBand14kBefore, binding.tvAiBand14kAfter, binding.tvAiBand14kDelta)
        )
        val boostColor = ContextCompat.getColor(context, R.color.studio_dot_green)
        val cutColor = ContextCompat.getColor(context, R.color.studio_dot_warn)
        val flatColor = ContextCompat.getColor(context, R.color.studio_text_muted)

        rows.forEachIndexed { index, (beforeView, afterView, deltaView) ->
            val band = comparisons[index]
            beforeView.text = getString(R.string.tab1_ai_db_value, AiPresetUiMapper.formatSignedDb(band.beforeDb))
            afterView.text = getString(R.string.tab1_ai_db_value, AiPresetUiMapper.formatSignedDb(band.afterDb))
            deltaView.text = getString(R.string.tab1_ai_delta_value, AiPresetUiMapper.formatSignedDb(band.deltaDb))
            deltaView.setTextColor(
                when {
                    band.deltaDb > 0.05f -> boostColor
                    band.deltaDb < -0.05f -> cutColor
                    else -> flatColor
                }
            )
        }
    }

    private fun explain(traits: Set<PresetTrait>): String {
        val labels = traits.map { trait ->
            val res = when (trait) {
                PresetTrait.NEUTRAL -> R.string.tab3_ai_reason_neutral
                PresetTrait.BASS -> R.string.tab3_ai_reason_bass
                PresetTrait.VOCAL -> R.string.tab3_ai_reason_vocal
                PresetTrait.V_SHAPE -> R.string.tab3_ai_reason_vshape
                PresetTrait.ACOUSTIC -> R.string.tab3_ai_reason_acoustic
                PresetTrait.COMFORT -> R.string.tab3_ai_reason_comfort
                PresetTrait.DETAIL -> R.string.tab3_ai_reason_detail
                PresetTrait.FPS -> R.string.tab3_ai_reason_fps
            }
            getString(res)
        }
        return getString(R.string.tab3_ai_explanation, labels.joinToString())
    }

    private fun gainBadge(gains: List<Float>): String = getString(
        R.string.tab3_ai_gain_badge,
        *gains.map { String.format(Locale.US, "%+.1f", it) }.toTypedArray()
    )

    override fun onDestroyView() {
        requestJob?.cancel()
        requestJob = null
        _binding = null
        super.onDestroyView()
    }
}

private class AiPresetAdapter(
    private val presets: List<CatalogPreset>,
    private val onClick: (CatalogPreset) -> Unit
) : RecyclerView.Adapter<AiPresetAdapter.PresetViewHolder>() {
    private var selectedId: String? = null

    fun setSelected(id: String?) {
        selectedId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PresetViewHolder {
        val row = ItemAiPresetBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PresetViewHolder(row)
    }

    override fun onBindViewHolder(holder: PresetViewHolder, position: Int) = holder.bind(presets[position])
    override fun getItemCount(): Int = presets.size

    inner class PresetViewHolder(private val row: ItemAiPresetBinding) : RecyclerView.ViewHolder(row.root) {
        fun bind(preset: CatalogPreset) {
            val context = row.root.context
            val isSelected = preset.id == selectedId
            val basicGains = EqUiState.computeBasicFromPro(preset.gainsDb.toFloatArray())

            row.tvAiPresetName.text = context.getString(preset.nameRes)
            row.tvAiPresetDescription.text = context.getString(preset.descriptionRes)
            row.tvAiPresetGains.text = context.getString(
                R.string.tab3_preset_db_badge,
                basicGains[0],
                basicGains[1],
                basicGains[2]
            )

            val white = ContextCompat.getColor(context, R.color.white)
            val accent = ContextCompat.getColor(context, R.color.studio_accent)
            if (isSelected) {
                row.aiPresetRow.setBackgroundResource(R.drawable.bg_selected_bronze)
                row.tvAiPresetName.setTextColor(white)
                row.tvAiPresetDescription.setTextColor(ContextCompat.getColor(context, R.color.studio_sel_muted))
                row.tvAiPresetGains.setBackgroundResource(R.drawable.bg_sel_pill)
                row.tvAiPresetGains.setTextColor(white)
                row.tvAiPresetSelected.visibility = TextView.VISIBLE
            } else {
                row.aiPresetRow.setBackgroundResource(R.drawable.bg_tab3_preset_normal)
                row.tvAiPresetName.setTextColor(ContextCompat.getColor(context, R.color.studio_text))
                row.tvAiPresetDescription.setTextColor(ContextCompat.getColor(context, R.color.studio_text_muted))
                row.tvAiPresetGains.setBackgroundResource(R.drawable.bg_tab3_mini_act_normal)
                row.tvAiPresetGains.setTextColor(accent)
                row.tvAiPresetSelected.visibility = TextView.GONE
            }

            row.root.isSelected = isSelected
            row.root.setOnClickListener { onClick(preset) }
        }
    }
}
