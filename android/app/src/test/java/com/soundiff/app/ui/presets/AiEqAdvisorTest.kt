package com.soundiff.app.ui.presets

import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import org.junit.Assert.assertEquals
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
}
