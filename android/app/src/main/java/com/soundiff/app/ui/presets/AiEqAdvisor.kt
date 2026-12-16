package com.soundiff.app.ui.presets

import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.HardwareModTag
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import kotlinx.coroutines.CancellationException
import java.text.Normalizer

/** Bộ gợi ý EQ: ưu tiên Gemini REST API khi có mạng/API key và tự động fallback offline. */
object AiEqAdvisor {
    data class Recommendation(
        val presetId: String,
        val adjustmentsDb: List<Float>,
        val finalGainsDb: List<Float>,
        val matchedTraits: Set<PresetTrait>,
        val isFromGemini: Boolean = false,
        val explanation: String = "",
        val isCurrentMode: Boolean = false,
        val fallbackReason: String? = null,
        val baselineGainsDb: List<Float> = emptyList()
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

    suspend fun recommendWithAi(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String> = emptySet()
    ): Recommendation = recommendWithAiInternal(
        description = description,
        snapshot = snapshot,
        languageTag = languageTag,
        excludedPresetIds = excludedPresetIds,
        geminiRequester = { prompt, snap, lang, excluded ->
            GeminiEqClient.suggestEq(prompt, snap, lang, excluded)
        }
    )

    internal suspend fun recommendWithAiInternal(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String> = emptySet(),
        geminiRequester: suspend (String, AiListeningSnapshot, String, Set<String>) -> GeminiEqClient.Result
    ): Recommendation {
        if (description.isBlank()) {
            return recommend(description, excludedPresetIds, snapshot.hardwareMod).copy(
                isFromGemini = false,
                fallbackReason = "empty_prompt"
            )
        }

        val geminiResult = try {
            geminiRequester(description, snapshot, languageTag, excludedPresetIds)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            GeminiEqClient.Result.Failure("unexpected_error")
        }

        return when (geminiResult) {
            is GeminiEqClient.Result.Success -> buildGeminiRecommendation(
                description = description,
                snapshot = snapshot,
                excludedPresetIds = excludedPresetIds,
                result = geminiResult
            )
            is GeminiEqClient.Result.Failure -> recommend(
                description = description,
                excludedPresetIds = excludedPresetIds,
                hardwareMod = snapshot.hardwareMod
            ).copy(
                isFromGemini = false,
                fallbackReason = geminiResult.reason
            )
        }
    }

    fun recommend(
        description: String,
        excludedPresetIds: Set<String> = emptySet(),
        hardwareMod: HardwareModTag = HardwareModTag.STOCK
    ): Recommendation {
        val matchedSignals = matchSignals(description)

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
            val raw = matchedSignals.sumOf { it.delta[band].toDouble() }.toFloat() +
                hardwareMod.offlineDeltaDb.getOrElse(band) { 0f }
            raw.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
        }
        val finalGains = combineAndClamp(selected.gainsDb, adjustment)
        return Recommendation(
            presetId = selected.id,
            adjustmentsDb = adjustment,
            finalGainsDb = finalGains,
            matchedTraits = traits,
            baselineGainsDb = selected.gainsDb
        )
    }

    private fun buildGeminiRecommendation(
        description: String,
        snapshot: AiListeningSnapshot,
        excludedPresetIds: Set<String>,
        result: GeminiEqClient.Result.Success
    ): Recommendation {
        val clampedAdjustments = List(CatalogPreset.BAND_COUNT) { idx ->
            result.adjustmentsDb.getOrElse(idx) { 0f }
                .takeIf { it.isFinite() }
                ?.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
                ?: 0f
        }

        if (result.basePresetId == GeminiEqClient.CURRENT_BASE_PRESET_ID) {
            val baseBands = List(CatalogPreset.BAND_COUNT) { idx ->
                snapshot.current5BandsDb.getOrElse(idx) { 0f }
                    .takeIf { it.isFinite() }
                    ?.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
                    ?: 0f
            }
            val finalGains = combineAndClamp(baseBands, clampedAdjustments)
            val traits = matchSignals(description).map { it.trait }.toSet()
            return Recommendation(
                presetId = GeminiEqClient.CURRENT_BASE_PRESET_ID,
                adjustmentsDb = clampedAdjustments,
                finalGainsDb = finalGains,
                matchedTraits = traits,
                isFromGemini = true,
                explanation = result.explanation,
                isCurrentMode = true,
                fallbackReason = null,
                baselineGainsDb = baseBands
            )
        }

        val preset = PresetCatalog.get(result.basePresetId)
            ?: return recommend(description, excludedPresetIds, snapshot.hardwareMod).copy(
                isFromGemini = false,
                fallbackReason = "invalid_preset_id"
            )

        val finalGains = combineAndClamp(preset.gainsDb, clampedAdjustments)
        return Recommendation(
            presetId = preset.id,
            adjustmentsDb = clampedAdjustments,
            finalGainsDb = finalGains,
            matchedTraits = preset.traits,
            isFromGemini = true,
            explanation = result.explanation,
            isCurrentMode = false,
            fallbackReason = null,
            baselineGainsDb = preset.gainsDb
        )
    }

    private fun combineAndClamp(baseGains: List<Float>, adjustments: List<Float>): List<Float> =
        List(CatalogPreset.BAND_COUNT) { index ->
            (baseGains.getOrElse(index) { 0f } + adjustments.getOrElse(index) { 0f })
                .coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
        }

    private fun matchSignals(description: String): List<Signal> {
        val normalized = normalize(description)
        return signals.filter { signal ->
            signal.keywords.any { normalize(it).let(normalized::contains) }
        }.ifEmpty { listOf(signals.last()) }
    }

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')
        .replace(Regex("[^a-z0-9+.-]+"), " ")
        .trim()
}
