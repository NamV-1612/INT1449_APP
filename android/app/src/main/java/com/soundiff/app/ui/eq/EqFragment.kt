package com.soundiff.app.ui.eq

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.databinding.FragmentEqBinding
import kotlinx.coroutines.launch

class EqFragment : Fragment() {

    private var _binding: FragmentEqBinding? = null
    private val binding get() = _binding!!

    private var activeBandLabel: String = "60–250Hz"
    private var activeBandDb: Float = 3.5f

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

        setupMasterToggle()
        setupModeButtons()
        setupDummyButtons()
        setupBasicSeekBars()
        setupProSeekBars()
        observeUiState()
    }

    private fun setupMasterToggle() {
        binding.tab2SwitchMasterEq.setOnCheckedChangeListener { _, isChecked ->
            if (EqStateHolder.state.value.eqEnabled != isChecked) {
                EqStateHolder.update { it.copy(eqEnabled = isChecked) }
            }
        }
    }

    private fun setupModeButtons() {
        binding.tab2BtnBasic.setOnClickListener {
            EqStateHolder.update { it.copy(isProMode = false) }
        }
        binding.tab2BtnPro.setOnClickListener {
            EqStateHolder.update { it.copy(isProMode = true) }
        }
    }

    private fun setupDummyButtons() {
        binding.tab2BtnAbTest.setOnClickListener {
            Toast.makeText(requireContext(), R.string.tab2_dummy_turn3, Toast.LENGTH_SHORT).show()
        }
        binding.tab2BtnAiPreset.setOnClickListener {
            Toast.makeText(requireContext(), R.string.tab2_dummy_turn3, Toast.LENGTH_SHORT).show()
        }
        binding.tab2BtnPickMp3.setOnClickListener {
            Toast.makeText(requireContext(), R.string.tab2_dummy_turn2, Toast.LENGTH_SHORT).show()
        }
        binding.tab2SwitchExternal.setOnCheckedChangeListener { buttonView, isChecked ->
            if (isChecked) {
                Toast.makeText(requireContext(), R.string.tab2_dummy_turn2, Toast.LENGTH_SHORT).show()
                buttonView.isChecked = false
            }
        }
    }

    private fun setupBasicSeekBars() {
        val seekList = listOf(binding.tab2SeekBass, binding.tab2SeekMid, binding.tab2SeekTreble)
        val labels = listOf("60–250Hz", "500Hz–2k", "4–8kHz")

        seekList.forEachIndexed { idx, sb ->
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val db = progressToDb(progress)
                    activeBandLabel = labels[idx]
                    activeBandDb = db
                    EqStateHolder.update { st ->
                        val next = st.basicOffsets.copyOf()
                        next[idx] = db
                        st.copy(basicOffsets = next)
                    }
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
                    EqStateHolder.update { st ->
                        val next = st.proOffsets.copyOf()
                        next[idx] = db
                        st.copy(proOffsets = next)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        binding.tab2SeekBassBoost.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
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

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            EqStateHolder.state.collect { st ->
                binding.tab2TvHeadphone.text = st.selectedHeadphone?.name ?: getString(R.string.tab2_default_hp)
                binding.tab2TvStatus.setText(
                    if (st.eqEnabled) R.string.tab2_mode_active else R.string.tab2_mode_original
                )
                if (binding.tab2SwitchMasterEq.isChecked != st.eqEnabled) {
                    binding.tab2SwitchMasterEq.isChecked = st.eqEnabled
                }

                // Khi tat cong tac EQ -> mo di & khoa cac SeekBar
                binding.tab2EqBody.alpha = if (st.eqEnabled) 1.0f else 0.45f
                val allSliders = listOf(
                    binding.tab2SeekBass, binding.tab2SeekMid, binding.tab2SeekTreble,
                    binding.tab2SeekP60, binding.tab2SeekP230, binding.tab2SeekP910,
                    binding.tab2SeekP3k6, binding.tab2SeekP14k,
                    binding.tab2SeekBassBoost, binding.tab2SeekVirtualizer
                )
                allSliders.forEach { it.isEnabled = st.eqEnabled }

                // Chuyen giao dien Co ban <-> Nang cao
                binding.tab2BasicGroup.visibility = if (st.isProMode) View.GONE else View.VISIBLE
                binding.tab2ProGroup.visibility = if (st.isProMode) View.VISIBLE else View.GONE
                binding.tab2BtnBasic.alpha = if (!st.isProMode) 1.0f else 0.6f
                binding.tab2BtnPro.alpha = if (st.isProMode) 1.0f else 0.6f

                binding.tab2TvBigDb.text = String.format("%+.1f dB (%s)", activeBandDb, activeBandLabel)

                // Cap nhat 3 thanh Co ban
                updateBandRow(binding.tab2TvBass, binding.tab2SeekBass, getString(R.string.tab2_band_bass), st.basicOffsets[0])
                updateBandRow(binding.tab2TvMid, binding.tab2SeekMid, getString(R.string.tab2_band_mid), st.basicOffsets[1])
                updateBandRow(binding.tab2TvTreble, binding.tab2SeekTreble, getString(R.string.tab2_band_treble), st.basicOffsets[2])

                // Cap nhat 5 thanh Nang cao + Effect
                updateBandRow(binding.tab2TvP60, binding.tab2SeekP60, "60 Hz", st.proOffsets[0])
                updateBandRow(binding.tab2TvP230, binding.tab2SeekP230, "230 Hz", st.proOffsets[1])
                updateBandRow(binding.tab2TvP910, binding.tab2SeekP910, "910 Hz", st.proOffsets[2])
                updateBandRow(binding.tab2TvP3k6, binding.tab2SeekP3k6, "3.6 kHz", st.proOffsets[3])
                updateBandRow(binding.tab2TvP14k, binding.tab2SeekP14k, "14 kHz", st.proOffsets[4])

                binding.tab2TvBassBoost.text = "${getString(R.string.tab2_bass_boost)}: ${st.bassBoostPercent}%"
                binding.tab2SeekBassBoost.progress = st.bassBoostPercent
                binding.tab2TvVirtualizer.text = "${getString(R.string.tab2_virtualizer)}: ${st.virtualizerPercent}%"
                binding.tab2SeekVirtualizer.progress = st.virtualizerPercent
            }
        }
    }

    private fun updateBandRow(label: TextView, seekBar: SeekBar, title: String, db: Float) {
        label.text = "$title: ${String.format("%+.1f dB", db)}"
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
