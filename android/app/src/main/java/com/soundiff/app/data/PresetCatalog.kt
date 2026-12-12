package com.soundiff.app.data

import androidx.annotation.StringRes
import com.soundiff.app.R

data class CatalogPreset(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    val gainsDb: List<Float>,
    val traits: Set<PresetTrait>
) {
    init {
        require(gainsDb.size == BAND_COUNT)
        require(gainsDb.all { it.isFinite() && it in MIN_GAIN_DB..MAX_GAIN_DB })
    }

    companion object {
        const val BAND_COUNT = 5
        const val MIN_GAIN_DB = -8f
        const val MAX_GAIN_DB = 8f
    }
}

enum class PresetTrait { NEUTRAL, BASS, VOCAL, V_SHAPE, ACOUSTIC, COMFORT, DETAIL, FPS }

object PresetCatalog {
    val bandsHz = listOf(60, 230, 910, 3600, 14000)

    val all: List<CatalogPreset> = listOf(
        preset("flat", R.string.tab3_ai_preset_flat, R.string.tab3_ai_desc_flat, listOf(0f, 0f, 0f, 0f, 0f), PresetTrait.NEUTRAL),
        preset("bass", R.string.tab3_ai_preset_bass, R.string.tab3_ai_desc_bass, listOf(4f, 3f, 1f, 0f, 0f), PresetTrait.BASS),
        preset("vocal", R.string.tab3_ai_preset_vocal, R.string.tab3_ai_desc_vocal, listOf(-1f, 0f, 3f, 1f, 0f), PresetTrait.VOCAL),
        preset("v_shape", R.string.tab3_ai_preset_vshape, R.string.tab3_ai_desc_vshape, listOf(3f, 2f, -1f, 2f, 3f), PresetTrait.V_SHAPE),
        preset("acoustic", R.string.tab3_ai_preset_acoustic, R.string.tab3_ai_desc_acoustic, listOf(1f, 0f, 2f, 1f, -1f), PresetTrait.ACOUSTIC),
        preset("comfort", R.string.tab3_ai_preset_comfort, R.string.tab3_ai_desc_comfort, listOf(-2f, -1f, 1f, -1f, -2f), PresetTrait.COMFORT),
        preset("detail", R.string.tab3_ai_preset_detail, R.string.tab3_ai_desc_detail, listOf(0f, -1f, 0f, 2f, 3f), PresetTrait.DETAIL),
        preset("fps", R.string.tab3_ai_preset_fps, R.string.tab3_ai_desc_fps, listOf(-2f, 2f, 2f, 3f, 2f), PresetTrait.FPS)
    )

    fun get(id: String): CatalogPreset? = all.firstOrNull { it.id == id }

    private fun preset(id: String, @StringRes name: Int, @StringRes description: Int, gains: List<Float>, trait: PresetTrait) =
        CatalogPreset(id, name, description, gains, setOf(trait))
}
