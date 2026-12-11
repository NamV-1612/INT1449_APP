package com.soundiff.app.ui.presets

import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import java.text.Normalizer

/** Fully offline keyword recommender. This class has no network or API-key dependency. */
object AiEqAdvisor {
    data class Recommendation(
        val presetId: String,
        val adjustmentsDb: List<Float>,
        val finalGainsDb: List<Float>,
        val matchedTraits: Set<PresetTrait>
    )

    private data class Signal(
        val trait: PresetTrait,
        val keywords: List<String>,
        val delta: List<Float>
    )

    private val signals = listOf(
        Signal(PresetTrait.BASS, listOf("bass mạnh", "tăng bass", "nhiều bass", "nhạc điện tử", "beat mạnh", "deep bass", "strong bass", "more bass", "electronic", "hip hop"), listOf(1.5f, 1f, 0f, 0f, 0f)),
        Signal(PresetTrait.VOCAL, listOf("rõ giọng", "giọng hát", "vocal", "lời bài hát", "clear voice", "clear vocal", "dialogue", "podcast"), listOf(0f, -0.5f, 1f, 1f, 0f)),
        Signal(PresetTrait.V_SHAPE, listOf("v-shape", "v shape", "chữ v", "sôi động", "năng động", "energetic", "exciting"), listOf(1f, 0.5f, -1f, 1f, 1f)),
        Signal(PresetTrait.ACOUSTIC, listOf("acoustic", "bolero", "nhạc cụ", "guitar", "piano", "live music"), listOf(0f, 0f, 0.5f, 0.5f, 0f)),
        Signal(PresetTrait.COMFORT, listOf("êm tai", "nghe lâu", "dễ nghe", "bớt chói", "fatigue", "comfortable", "less harsh", "soft"), listOf(-0.5f, -0.5f, 0f, -0.5f, -1f)),
        Signal(PresetTrait.DETAIL, listOf("sáng chi tiết", "chi tiết", "treble", "sáng hơn", "clarity", "brighter", "detail", "air"), listOf(0f, -0.5f, 0f, 1f, 1.5f)),
        Signal(PresetTrait.FPS, listOf("fps", "game", "gaming", "bước chân", "footstep", "định vị", "positional"), listOf(-1f, 0f, 0f, 1f, 1f)),
        Signal(PresetTrait.NEUTRAL, listOf("mặc định", "phẳng", "flat", "neutral", "tự nhiên", "natural", "cân bằng", "balanced"), List(5) { 0f })
    )

    private val presetForTrait = mapOf(
        PresetTrait.NEUTRAL to "flat", PresetTrait.BASS to "bass", PresetTrait.VOCAL to "vocal",
        PresetTrait.V_SHAPE to "v_shape", PresetTrait.ACOUSTIC to "acoustic", PresetTrait.COMFORT to "comfort",
        PresetTrait.DETAIL to "detail", PresetTrait.FPS to "fps"
    )

    fun recommend(description: String, excludedPresetIds: Set<String> = emptySet()): Recommendation {
        val normalized = normalize(description)
        val matchedSignals = signals.filter { signal ->
            signal.keywords.any { normalize(it).let(normalized::contains) }
        }.ifEmpty { listOf(signals.last()) }

        val scores: Map<String, Int> = PresetCatalog.all.associate { preset ->
            preset.id to matchedSignals.fold(0) { total, signal ->
                total + if (presetForTrait[signal.trait] == preset.id) 3 else 0
            }
        }

        val ranked = PresetCatalog.all.sortedWith(
            compareByDescending<CatalogPreset> { scores[it.id] ?: 0 }
                .thenBy { PresetCatalog.all.indexOf(it) }
        )
        val selected = ranked.firstOrNull { it.id !in excludedPresetIds } ?: ranked.first()
        val traits = matchedSignals.map { it.trait }.toSet()
        val adjustment = List(PresetCatalog.bandsHz.size) { band ->
            matchedSignals.sumOf { it.delta[band].toDouble() }.toFloat()
                .coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
        }
        val finalGains = selected.gainsDb.indices.map { index ->
            (selected.gainsDb[index] + adjustment[index])
                .coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
        }
        return Recommendation(selected.id, adjustment, finalGains, traits)
    }

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')
        .replace(Regex("[^a-z0-9+.-]+"), " ")
        .trim()
}
