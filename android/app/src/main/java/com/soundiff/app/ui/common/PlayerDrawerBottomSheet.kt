package com.soundiff.app.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.soundiff.app.R
import com.soundiff.app.audio.AudioEngine
import com.soundiff.app.audio.AudioEngineStatus
import com.soundiff.app.ui.common.WaveBottomSheetHelper
import com.soundiff.app.ui.common.WaveModalHandle

/**
 * Ngăn kéo trình phát âm thanh dùng chung cho cả 3 tab (mở từ Global Mini-Player Pill).
 * Mang chuẩn mũ sóng 34dp và liệt kê các bản nhạc mẫu, chọn MP3/WAV, trạng thái EQ ứng dụng ngoài.
 */
object PlayerDrawerBottomSheet {

    fun show(
        context: Context,
        onPickLocalAudio: () -> Unit
    ): WaveModalHandle {
        val inflater = LayoutInflater.from(context)
        val body = inflater.inflate(R.layout.bottom_sheet_player_drawer, null, false)
        val audioEngine = AudioEngine.getInstance(context)
        val status = audioEngine.status.value

        val sheet = WaveBottomSheetHelper.showModal(context, body)

        body.findViewById<View>(R.id.btnPlayerCollapse).setOnClickListener {
            sheet.dismiss()
        }

        body.findViewById<View>(R.id.btnPlayerPickLocal).setOnClickListener {
            sheet.dismiss()
            onPickLocalAudio()
        }

        val trackContainer = body.findViewById<LinearLayout>(R.id.playerTrackListContainer)
        renderSampleTracks(
            context = context,
            inflater = inflater,
            container = trackContainer,
            audioEngine = audioEngine,
            status = status
        ) {
            sheet.dismiss()
        }

        return sheet
    }

    private fun renderSampleTracks(
        context: Context,
        inflater: LayoutInflater,
        container: LinearLayout,
        audioEngine: AudioEngine,
        status: AudioEngineStatus,
        onPicked: () -> Unit
    ) {
        container.removeAllViews()
        val tracks = audioEngine.sampleTracks
        val dividerColor = ContextCompat.getColor(context, R.color.studio_hairline)
        val density = context.resources.displayMetrics.density

        tracks.forEachIndexed { idx, track ->
            val row = inflater.inflate(R.layout.item_player_track, container, false)
            val iconBox = row.findViewById<View>(R.id.playerTrackIconBox)
            val icon = row.findViewById<ImageView>(R.id.playerTrackIcon)
            val title = row.findViewById<TextView>(R.id.playerTrackTitle)
            val sub = row.findViewById<TextView>(R.id.playerTrackSub)
            val check = row.findViewById<ImageView>(R.id.playerTrackCheck)

            val isCurrent = status.trackTitle == track.title
            title.text = track.title
            sub.text = context.getString(R.string.player_drawer_sample_sub)

            if (isCurrent) {
                iconBox.setBackgroundResource(R.drawable.bg_accent_square)
                icon.setColorFilter(ContextCompat.getColor(context, R.color.white))
                check.visibility = View.VISIBLE
            } else {
                iconBox.setBackgroundResource(R.drawable.bg_top_circle)
                icon.setColorFilter(ContextCompat.getColor(context, R.color.studio_accent))
                check.visibility = View.GONE
            }

            row.setOnClickListener {
                audioEngine.playSample(idx)
                onPicked()
            }
            container.addView(row)

            if (idx < tracks.lastIndex) {
                val divider = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (1f * density).toInt().coerceAtLeast(1)
                    )
                    setBackgroundColor(dividerColor)
                }
                container.addView(divider)
            }
        }
    }
}
