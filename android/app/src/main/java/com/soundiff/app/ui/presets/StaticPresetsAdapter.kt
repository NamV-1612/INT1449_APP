package com.soundiff.app.ui.presets

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

// Dữ liệu tĩnh để dựng giao diện Lượt 1, chưa đọc kho lưu hoặc cập nhật EQ.
internal class StaticPresetsAdapter : RecyclerView.Adapter<StaticPresetsAdapter.PresetViewHolder>() {

    private val presets = listOf(
        "Nghe hằng ngày" to "Sony WH-1000XM4",
        "Nghe ban đêm" to "AirPods Pro 2",
        "Chơi game FPS" to "Sennheiser HD 560S"
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PresetViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_2, parent, false)
        return PresetViewHolder(view)
    }

    override fun onBindViewHolder(holder: PresetViewHolder, position: Int) {
        val (name, headphone) = presets[position]
        holder.bind(name, headphone)
    }

    override fun getItemCount(): Int = presets.size

    class PresetViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val name: TextView = view.findViewById(android.R.id.text1)
        private val headphone: TextView = view.findViewById(android.R.id.text2)

        fun bind(presetName: String, headphoneName: String) {
            name.text = presetName
            headphone.text = headphoneName
        }
    }
}
