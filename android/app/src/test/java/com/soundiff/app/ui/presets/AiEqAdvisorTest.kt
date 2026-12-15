package com.soundiff.app.ui.presets

import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEqAdvisorTest {
    @Test
    fun catalogContainsEightFiveBandPresetsWithinSafeRange() {
        assertEquals(8, PresetCatalog.all.size)
        assertEquals(listOf(60, 230, 910, 3600, 14000), PresetCatalog.bandsHz)
        assertTrue(PresetCatalog.all.all { preset ->
            preset.gainsDb.size == 5 && preset.gainsDb.all { it in -8f..8f }
        })
    }

    @Test
    fun accentedVietnameseAndEnglishKeywordsMatchOffline() {
        val vietnamese = AiEqAdvisor.recommend("Rõ giọng hát, nghe êm tai lâu")
        assertTrue(PresetTrait.VOCAL in vietnamese.matchedTraits)
        assertTrue(PresetTrait.COMFORT in vietnamese.matchedTraits)
        assertEquals(5, vietnamese.finalGainsDb.size)
        assertTrue(vietnamese.finalGainsDb.all { it in -8f..8f })

        val english = AiEqAdvisor.recommend("strong bass for electronic music")
        assertEquals("bass", english.presetId)
        assertTrue(PresetTrait.BASS in english.matchedTraits)
    }

    @Test
    fun multipleDimensionsCombineAdjustmentsAndAnotherSuggestionChangesPreset() {
        val first = AiEqAdvisor.recommend("bass mạnh và rõ giọng")
        assertTrue(PresetTrait.BASS in first.matchedTraits)
        assertTrue(PresetTrait.VOCAL in first.matchedTraits)
        assertEquals(listOf(1.5f, 0.5f, 1f, 1f, 0f), first.adjustmentsDb)

        val next = AiEqAdvisor.recommend("bass mạnh và rõ giọng", setOf(first.presetId))
        assertTrue(next.presetId != first.presetId)
        assertTrue(next.adjustmentsDb.all { it in -8f..8f })
        assertTrue(next.finalGainsDb.all { it in -8f..8f })
    }

    @Test
    fun noRecognizedKeywordsFallsBackToFlatWithoutAnyService() {
        val result = AiEqAdvisor.recommend("xyz qwerty")
        assertEquals("flat", result.presetId)
        assertEquals(List(CatalogPreset.BAND_COUNT) { 0f }, result.finalGainsDb)
        assertEquals(setOf(PresetTrait.NEUTRAL), result.matchedTraits)
    }

    @Test
    fun recommendWithAiAppliesCatalogPresetAndGeminiExplanation() = runBlocking {
        val snapshot = AiListeningSnapshot("Sony WH-1000XM5", "Chụp tai", "CUSTOM", floatArrayOf(0f, 0f, 0f, 0f, 0f))
        val result = AiEqAdvisor.recommendWithAiInternal(
            description = "Rõ giọng hát",
            snapshot = snapshot,
            languageTag = "vi"
        ) { _, _, _, _ ->
            GeminiEqClient.Result.Success(
                basePresetId = "vocal",
                adjustmentsDb = listOf(0f, -0.5f, 1.5f, 0.5f, 0f),
                explanation = "Tăng dải trung giúp giọng hát nổi rõ hơn trên Sony WH-1000XM5."
            )
        }

        assertTrue(result.isFromGemini)
        assertFalse(result.isCurrentMode)
        assertNull(result.fallbackReason)
        assertEquals("vocal", result.presetId)
        assertEquals(listOf(-1f, -0.5f, 4.5f, 1.5f, 0f), result.finalGainsDb)
        assertEquals(setOf(PresetTrait.VOCAL), result.matchedTraits)
        assertTrue(result.explanation.contains("Sony WH-1000XM5"))
    }

    @Test
    fun recommendWithAiSupportsCurrentModeAndClampsToSafeRange() = runBlocking {
        val snapshot = AiListeningSnapshot("Anker Q20i", "Chụp tai", "NIGHT", floatArrayOf(5f, 2f, 0f, 6f, 4f))
        val result = AiEqAdvisor.recommendWithAiInternal(
            description = "Sửa EQ hiện tại đỡ ù và bớt chói",
            snapshot = snapshot,
            languageTag = "vi"
        ) { _, _, _, _ ->
            GeminiEqClient.Result.Success(
                basePresetId = GeminiEqClient.CURRENT_BASE_PRESET_ID,
                adjustmentsDb = listOf(4f, -1f, 0f, 3f, -2f),
                explanation = "Giảm bớt chói 14kHz và tinh chỉnh dựa trên EQ đang nghe."
            )
        }

        assertTrue(result.isFromGemini)
        assertTrue(result.isCurrentMode)
        assertNull(result.fallbackReason)
        assertEquals("current", result.presetId)
        assertEquals(listOf(8f, 1f, 0f, 8f, 2f), result.finalGainsDb)
    }

    @Test
    fun recommendWithAiFallsBackToOfflineAdvisorWhenGeminiFails() = runBlocking {
        val snapshot = AiListeningSnapshot("Moondrop Chu II", "IEM", "STREET", floatArrayOf(0f, 0f, 0f, 0f, 0f))
        val result = AiEqAdvisor.recommendWithAiInternal(
            description = "Bass mạnh hơn cho nhạc điện tử",
            snapshot = snapshot,
            languageTag = "vi"
        ) { _, _, _, _ ->
            GeminiEqClient.Result.Failure("network_error")
        }

        assertFalse(result.isFromGemini)
        assertFalse(result.isCurrentMode)
        assertEquals("network_error", result.fallbackReason)
        assertEquals("bass", result.presetId)
        assertTrue(PresetTrait.BASS in result.matchedTraits)
    }
}
