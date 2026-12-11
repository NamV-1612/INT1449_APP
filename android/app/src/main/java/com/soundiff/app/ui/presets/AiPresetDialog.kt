package com.soundiff.app.ui.presets

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import com.soundiff.app.databinding.DialogAiPresetBinding
import com.soundiff.app.databinding.ItemAiPresetBinding
import java.util.Locale

class AiPresetDialog : DialogFragment() {
    private var _binding: DialogAiPresetBinding? = null
    private val binding get() = requireNotNull(_binding)
    private var prompt = ""
    private var recommendation = AiEqAdvisor.recommend("")
    private lateinit var presetAdapter: AiPresetAdapter

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogAiPresetBinding.inflate(LayoutInflater.from(requireContext()))
        presetAdapter = AiPresetAdapter(PresetCatalog.all) { selected ->
            recommendation = AiEqAdvisor.Recommendation(
                presetId = selected.id,
                adjustmentsDb = List(5) { 0f },
                finalGainsDb = selected.gainsDb,
                matchedTraits = selected.traits
            )
            presetAdapter.setSelected(selected.id)
            renderRecommendation()
        }
        binding.rvAiPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAiPresets.adapter = presetAdapter
        presetAdapter.setSelected(recommendation.presetId)

        binding.btnAiSend.setOnClickListener { analyze(binding.etAiDescription.text?.toString().orEmpty()) }
        binding.etAiDescription.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                analyze(binding.etAiDescription.text?.toString().orEmpty())
                true
            } else false
        }
        binding.chipAiBass.setOnClickListener { analyze(getString(R.string.tab3_ai_prompt_bass)) }
        binding.chipAiVocal.setOnClickListener { analyze(getString(R.string.tab3_ai_prompt_vocal)) }
        binding.chipAiComfort.setOnClickListener { analyze(getString(R.string.tab3_ai_prompt_comfort)) }
        binding.chipAiGaming.setOnClickListener { analyze(getString(R.string.tab3_ai_prompt_gaming)) }
        binding.btnAiAnotherSuggestion.setOnClickListener {
            recommendation = AiEqAdvisor.recommend(prompt, setOf(recommendation.presetId))
            presetAdapter.setSelected(recommendation.presetId)
            renderRecommendation()
        }
        binding.btnAiApply.setOnClickListener {
            val gains = recommendation.finalGainsDb.map { it.coerceIn(-8f, 8f) }.toFloatArray()
            EqStateHolder.update { state -> state.copy(eqEnabled = true, isProMode = true, proOffsets = gains) }
            dismiss()
        }
        renderRecommendation()

        return AlertDialog.Builder(requireContext()).setView(binding.root).create()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.let { window ->
            window.setLayout((resources.displayMetrics.widthPixels * 0.94f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun analyze(input: String) {
        prompt = input.trim()
        binding.etAiDescription.setText(prompt)
        binding.etAiDescription.setSelection(binding.etAiDescription.text?.length ?: 0)
        val keyboard = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(binding.etAiDescription.windowToken, 0)
        recommendation = AiEqAdvisor.recommend(prompt)
        presetAdapter.setSelected(recommendation.presetId)
        renderRecommendation()
    }

    private fun renderRecommendation() {
        val preset = PresetCatalog.get(recommendation.presetId) ?: PresetCatalog.all.first()
        binding.tvAiMatchedPreset.text = getString(preset.nameRes)
        binding.tvAiMatchedGains.text = gainBadge(recommendation.finalGainsDb)
        binding.tvAiExplanation.text = explain(recommendation.matchedTraits)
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
        *gains.map { String.format(Locale.getDefault(), "%+.1f", it) }.toTypedArray()
    )

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}

private class AiPresetAdapter(
    private val presets: List<CatalogPreset>,
    private val onClick: (CatalogPreset) -> Unit
) : RecyclerView.Adapter<AiPresetAdapter.PresetViewHolder>() {
    private var selectedId: String? = null

    fun setSelected(id: String) {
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
            row.tvAiPresetName.text = context.getString(preset.nameRes)
            row.tvAiPresetDescription.text = context.getString(preset.descriptionRes)
            row.tvAiPresetGains.text = context.getString(
                R.string.tab3_ai_gain_badge,
                *preset.gainsDb.map { String.format(Locale.getDefault(), "%+.1f", it) }.toTypedArray()
            )
            row.tvAiPresetSelected.visibility = if (preset.id == selectedId) TextView.VISIBLE else TextView.GONE
            row.root.isSelected = preset.id == selectedId
            row.root.setOnClickListener { onClick(preset) }
        }
    }
}
