package com.soundiff.app.ui.presets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundiff.app.databinding.FragmentPresetsBinding

class PresetsFragment : Fragment() {

    private var _binding: FragmentPresetsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPresetsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tab3RvPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.tab3RvPresets.adapter = StaticPresetsAdapter()

        // Lượt 1: các nút chỉ thông báo, chưa tải hoặc lưu dữ liệu thật.
        binding.tab3BtnDownload.setOnClickListener {
            Toast.makeText(requireContext(), "Chức năng tải cấu hình sẽ có ở Lượt 2.", Toast.LENGTH_SHORT).show()
        }
        binding.tab3BtnSave.setOnClickListener {
            Toast.makeText(requireContext(), "Chức năng lưu cấu hình sẽ có ở Lượt 2.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
