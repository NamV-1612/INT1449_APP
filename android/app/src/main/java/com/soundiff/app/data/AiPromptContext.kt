package com.soundiff.app.data

import android.content.Context
import androidx.annotation.StringRes
import com.soundiff.app.R
import com.soundiff.app.audio.EqUiState
import java.util.Locale

/**
 * Một chip gợi ý nhanh để điền prompt mẫu cho hộp thoại AI & Preset.
 */
data class AiQuickPrompt(
    val label: String,
    val query: String
)

/**
 * Tinh trang phan cung / mod tai nghe de AI tinh chinh dai tan sat thuc te hon.
 */
enum class HardwareModTag(
    val id: String,
    @StringRes val labelResId: Int,
    val promptInstruction: String,
    val offlineDeltaDb: List<Float>
) {
    STOCK(
        id = "stock",
        labelResId = R.string.tab1_ai_mod_stock,
        promptInstruction = "Stock (unmodified nozzle filters and stock earpads/eartips).",
        offlineDeltaDb = listOf(0f, 0f, 0f, 0f, 0f)
    ),
    NO_FILTER_MOD(
        id = "no_filter_mod",
        labelResId = R.string.tab1_ai_mod_nofilter,
        promptInstruction = "Nozzle filter removed / open filter mod: upper mids and treble (3.6kHz-14kHz, especially 6kHz-9kHz peak) are noticeably brighter and harsher, so cut 3.6kHz and 14kHz an extra 2.0-4.0 dB to prevent piercing sibilance.",
        offlineDeltaDb = listOf(0f, 0f, 0f, -2.0f, -3.0f)
    ),
    FOAM_TIPS(
        id = "foam_tips",
        labelResId = R.string.tab1_ai_mod_foam,
        promptInstruction = "Foam eartips installed: foam already damps upper-treble spikes and adds slight mid-bass warmth, so avoid over-cutting 14kHz or bloating 230Hz.",
        offlineDeltaDb = listOf(0f, -0.5f, 0.5f, 0f, 0.5f)
    )
}

/**
 * Ảnh chụp ngữ cảnh nghe hiện tại (tai nghe, môi trường, mod phần cứng, 5 dải dB hiệu dụng) gửi cho bộ tư vấn AI.
 */
data class AiListeningSnapshot(
    val headphoneName: String,
    val headphoneType: String,
    val contextName: String,
    val current5BandsDb: FloatArray,
    val hardwareMod: HardwareModTag = HardwareModTag.STOCK
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiListeningSnapshot) return false
        return headphoneName == other.headphoneName &&
            headphoneType == other.headphoneType &&
            contextName == other.contextName &&
            hardwareMod == other.hardwareMod &&
            current5BandsDb.contentEquals(other.current5BandsDb)
    }

    override fun hashCode(): Int {
        var result = headphoneName.hashCode()
        result = 31 * result + headphoneType.hashCode()
        result = 31 * result + contextName.hashCode()
        result = 31 * result + hardwareMod.hashCode()
        result = 31 * result + current5BandsDb.contentHashCode()
        return result
    }
}

/**
 * Đóng gói ngữ cảnh tai nghe / môi trường từ [EqUiState] và cung cấp 4 chip gợi ý song ngữ VI/EN.
 */
object AiPromptContext {

    private const val DEFAULT_HEADPHONE_NAME = "Default"
    private const val GENERAL_HEADPHONE_TYPE = "General"

    private enum class HeadphoneCategory(val canonicalType: String) {
        IEM("IEM"),
        TWS("TWS"),
        OVER_EAR("Chụp tai"),
        GENERAL(GENERAL_HEADPHONE_TYPE)
    }

    private data class PromptSpec(
        @StringRes val labelResId: Int,
        @StringRes val queryResId: Int
    )

    private val contextSpecs: Map<ListeningContext, List<PromptSpec>> = mapOf(
        ListeningContext.CUSTOM to listOf(
            PromptSpec(R.string.tab1_ai_custom_bass_label, R.string.tab1_ai_custom_bass_query),
            PromptSpec(R.string.tab1_ai_custom_vocal_label, R.string.tab1_ai_custom_vocal_query),
            PromptSpec(R.string.tab1_ai_custom_fix_label, R.string.tab1_ai_custom_fix_query)
        ),
        ListeningContext.NIGHT to listOf(
            PromptSpec(R.string.tab1_ai_night_warm_label, R.string.tab1_ai_night_warm_query),
            PromptSpec(R.string.tab1_ai_night_lofi_label, R.string.tab1_ai_night_lofi_query),
            PromptSpec(R.string.tab1_ai_night_peaks_label, R.string.tab1_ai_night_peaks_query)
        ),
        ListeningContext.STREET to listOf(
            PromptSpec(R.string.tab1_ai_street_energy_label, R.string.tab1_ai_street_energy_query),
            PromptSpec(R.string.tab1_ai_street_podcast_label, R.string.tab1_ai_street_podcast_query),
            PromptSpec(R.string.tab1_ai_street_wind_label, R.string.tab1_ai_street_wind_query)
        ),
        ListeningContext.FPS to listOf(
            PromptSpec(R.string.tab1_ai_fps_footsteps_label, R.string.tab1_ai_fps_footsteps_query),
            PromptSpec(R.string.tab1_ai_fps_boom_label, R.string.tab1_ai_fps_boom_query),
            PromptSpec(R.string.tab1_ai_fps_comms_label, R.string.tab1_ai_fps_comms_query)
        )
    )

    private val leadSpecs: Map<Pair<ListeningContext, HeadphoneCategory>, PromptSpec> = mapOf(
        (ListeningContext.CUSTOM to HeadphoneCategory.IEM) to
            PromptSpec(R.string.tab1_ai_custom_iem_label, R.string.tab1_ai_custom_iem_query),
        (ListeningContext.CUSTOM to HeadphoneCategory.TWS) to
            PromptSpec(R.string.tab1_ai_custom_tws_label, R.string.tab1_ai_custom_tws_query),
        (ListeningContext.CUSTOM to HeadphoneCategory.OVER_EAR) to
            PromptSpec(R.string.tab1_ai_custom_overear_label, R.string.tab1_ai_custom_overear_query),
        (ListeningContext.CUSTOM to HeadphoneCategory.GENERAL) to
            PromptSpec(R.string.tab1_ai_custom_general_label, R.string.tab1_ai_custom_general_query),

        (ListeningContext.NIGHT to HeadphoneCategory.IEM) to
            PromptSpec(R.string.tab1_ai_night_iem_label, R.string.tab1_ai_night_iem_query),
        (ListeningContext.NIGHT to HeadphoneCategory.TWS) to
            PromptSpec(R.string.tab1_ai_night_tws_label, R.string.tab1_ai_night_tws_query),
        (ListeningContext.NIGHT to HeadphoneCategory.OVER_EAR) to
            PromptSpec(R.string.tab1_ai_night_overear_label, R.string.tab1_ai_night_overear_query),
        (ListeningContext.NIGHT to HeadphoneCategory.GENERAL) to
            PromptSpec(R.string.tab1_ai_night_general_label, R.string.tab1_ai_night_general_query),

        (ListeningContext.STREET to HeadphoneCategory.IEM) to
            PromptSpec(R.string.tab1_ai_street_iem_label, R.string.tab1_ai_street_iem_query),
        (ListeningContext.STREET to HeadphoneCategory.TWS) to
            PromptSpec(R.string.tab1_ai_street_tws_label, R.string.tab1_ai_street_tws_query),
        (ListeningContext.STREET to HeadphoneCategory.OVER_EAR) to
            PromptSpec(R.string.tab1_ai_street_overear_label, R.string.tab1_ai_street_overear_query),
        (ListeningContext.STREET to HeadphoneCategory.GENERAL) to
            PromptSpec(R.string.tab1_ai_street_general_label, R.string.tab1_ai_street_general_query),

        (ListeningContext.FPS to HeadphoneCategory.IEM) to
            PromptSpec(R.string.tab1_ai_fps_iem_label, R.string.tab1_ai_fps_iem_query),
        (ListeningContext.FPS to HeadphoneCategory.TWS) to
            PromptSpec(R.string.tab1_ai_fps_tws_label, R.string.tab1_ai_fps_tws_query),
        (ListeningContext.FPS to HeadphoneCategory.OVER_EAR) to
            PromptSpec(R.string.tab1_ai_fps_overear_label, R.string.tab1_ai_fps_overear_query),
        (ListeningContext.FPS to HeadphoneCategory.GENERAL) to
            PromptSpec(R.string.tab1_ai_fps_general_label, R.string.tab1_ai_fps_general_query)
    )

    /**
     * Trích xuất tên tai nghe, loại (IEM / TWS / Chụp tai), môi trường, tình trạng mod và 5 dải `effective5BandsDb()`.
     */
    fun buildSnapshot(
        state: EqUiState,
        hardwareMod: HardwareModTag = HardwareModTag.STOCK
    ): AiListeningSnapshot {
        val headphone = state.selectedHeadphone
        val rawName = headphone?.name?.trim().orEmpty()
        val headphoneName = rawName.ifEmpty { DEFAULT_HEADPHONE_NAME }
        val category = classifyCategory(headphone?.type)
        val rawType = headphone?.type?.trim().orEmpty()
        val headphoneType = when {
            category != HeadphoneCategory.GENERAL -> category.canonicalType
            rawType.isNotEmpty() -> rawType
            else -> GENERAL_HEADPHONE_TYPE
        }
        return AiListeningSnapshot(
            headphoneName = headphoneName,
            headphoneType = headphoneType,
            contextName = state.context.name,
            current5BandsDb = state.effective5BandsDb().copyOf(),
            hardwareMod = hardwareMod
        )
    }

    /**
     * Trả về đúng 4 chip gợi ý thông minh thích ứng theo loại tai nghe và [ListeningContext] hiện tại.
     */
    fun quickPromptsFor(context: Context, state: EqUiState): List<AiQuickPrompt> =
        quickPromptsFor(state) { resId, formatArgs ->
            if (formatArgs.isEmpty()) {
                context.getString(resId)
            } else {
                context.getString(resId, *formatArgs)
            }
        }

    internal fun quickPromptsFor(
        state: EqUiState,
        resolveString: (resId: Int, formatArgs: Array<out Any>) -> String
    ): List<AiQuickPrompt> {
        val category = classifyCategory(state.selectedHeadphone?.type)
        val headphoneLabel = state.selectedHeadphone?.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: resolveString(R.string.tab1_ai_default_headphone, emptyArray())

        val leadSpec = leadSpecs.getValue(state.context to category)
        val specs = buildList(capacity = 4) {
            add(leadSpec)
            addAll(contextSpecs.getValue(state.context))
        }
        return specs.map { spec ->
            AiQuickPrompt(
                label = resolveString(spec.labelResId, emptyArray()),
                query = resolveString(spec.queryResId, arrayOf(headphoneLabel))
            )
        }
    }

    private fun classifyCategory(rawType: String?): HeadphoneCategory {
        val normalized = rawType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return HeadphoneCategory.GENERAL
        // Check TWS before In-ear so "True Wireless In-ear (TWS)" maps to TWS.
        return when {
            normalized.contains("tws") || normalized.contains("true wireless") -> HeadphoneCategory.TWS
            normalized.contains("in-ear") ||
                normalized.contains("in ear") ||
                normalized.contains("iem") ||
                normalized.contains("nhét tai") -> HeadphoneCategory.IEM
            normalized.contains("chụp tai") ||
                normalized.contains("chup tai") ||
                normalized.contains("over-ear") ||
                normalized.contains("over ear") ||
                normalized.contains("on-ear") ||
                normalized.contains("headphone") -> HeadphoneCategory.OVER_EAR
            else -> HeadphoneCategory.GENERAL
        }
    }
}
