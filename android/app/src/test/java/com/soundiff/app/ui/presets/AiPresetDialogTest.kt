package com.soundiff.app.ui.presets

import com.soundiff.app.R
import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.HardwareModTag
import com.soundiff.app.data.PresetCatalog
import com.soundiff.app.data.PresetTrait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AiPresetDialogTest {

    @Test
    fun bandComparisonsComputeBeforeAfterDeltaAndClampAfterSafely() {
        val before = floatArrayOf(1.5f, -2.0f, 0.0f, 3.0f, 10.0f)
        val after = listOf(4.0f, -2.0f, -1.5f, 12.0f, -12.0f)

        val comparisons = AiPresetUiMapper.buildBandComparisons(before, after)
        assertEquals(5, comparisons.size)

        assertEquals(1.5f, comparisons[0].beforeDb, 0.001f)
        assertEquals(4.0f, comparisons[0].afterDb, 0.001f)
        assertEquals(2.5f, comparisons[0].deltaDb, 0.001f)

        assertEquals(0.0f, comparisons[1].deltaDb, 0.001f)

        assertEquals(3.0f, comparisons[3].beforeDb, 0.001f)
        assertEquals(8.0f, comparisons[3].afterDb, 0.001f)
        assertEquals(5.0f, comparisons[3].deltaDb, 0.001f)

        assertEquals(10.0f, comparisons[4].beforeDb, 0.001f)
        assertEquals(-8.0f, comparisons[4].afterDb, 0.001f)
        assertEquals(-18.0f, comparisons[4].deltaDb, 0.001f)
    }

    @Test
    fun bandComparisonsHandleShortOrNonFiniteInputs() {
        val comparisons = AiPresetUiMapper.buildBandComparisons(
            before5Bands = floatArrayOf(Float.NaN, 1.0f),
            afterGains = listOf(2.0f, Float.POSITIVE_INFINITY)
        )
        assertEquals(5, comparisons.size)
        assertEquals(0.0f, comparisons[0].beforeDb, 0.001f)
        assertEquals(2.0f, comparisons[0].afterDb, 0.001f)
        assertEquals(0.0f, comparisons[1].afterDb, 0.001f)
        assertEquals(-1.0f, comparisons[1].deltaDb, 0.001f)
        assertEquals(0.0f, comparisons[4].deltaDb, 0.001f)
    }

    @Test
    fun formatSignedDbNormalizesNegativeZeroAndFormatsSigns() {
        assertEquals("+0.0", AiPresetUiMapper.formatSignedDb(-0.0f))
        assertEquals("+0.0", AiPresetUiMapper.formatSignedDb(-0.03f))
        assertEquals("+0.0", AiPresetUiMapper.formatSignedDb(0.04f))
        assertEquals("+2.5", AiPresetUiMapper.formatSignedDb(2.5f))
        assertEquals("-3.5", AiPresetUiMapper.formatSignedDb(-3.5f))
    }

    @Test
    fun advisorMapperHandlesGeminiCurrentModeOfflineFallbackAndCatalogSelection() {
        val geminiCurrent = AiEqAdvisor.Recommendation(
            presetId = GeminiEqClient.CURRENT_BASE_PRESET_ID,
            adjustmentsDb = listOf(0f, -2f, 0f, -1f, 0f),
            finalGainsDb = listOf(2f, -1f, 0f, -1f, 1f),
            matchedTraits = setOf(PresetTrait.COMFORT),
            isFromGemini = true,
            explanation = "Giảm 230Hz cho đỡ ù nhưng giữ sub-bass.",
            isCurrentMode = true,
            fallbackReason = null
        )
        val geminiUi = AiPresetUiMapper.fromAdvisorRecommendation(geminiCurrent, showFallbackNotice = true)
        assertTrue(geminiUi.isFromGemini)
        assertTrue(geminiUi.isCurrentMode)
        assertFalse(geminiUi.showFallbackNotice)
        assertEquals("Giảm 230Hz cho đỡ ù nhưng giữ sub-bass.", geminiUi.customExplanation)

        val offlineFallback = AiEqAdvisor.recommend("bass mạnh").copy(
            isFromGemini = false,
            fallbackReason = "network_error"
        )
        val fallbackUi = AiPresetUiMapper.fromAdvisorRecommendation(offlineFallback, showFallbackNotice = true)
        assertFalse(fallbackUi.isFromGemini)
        assertFalse(fallbackUi.isCurrentMode)
        assertTrue(fallbackUi.showFallbackNotice)
        assertEquals("network_error", fallbackUi.fallbackReason)
        assertNull(fallbackUi.customExplanation)
        assertEquals(PresetCatalog.get("bass")!!.gainsDb, fallbackUi.baselineGainsDb)

        val vocalPreset = PresetCatalog.get("vocal") ?: error("Missing vocal preset")
        val manualUi = AiPresetUiMapper.fromCatalogPreset(vocalPreset, floatArrayOf(1f, 2f, 3f, -1f, -2f))
        assertEquals("vocal", manualUi.presetId)
        assertFalse(manualUi.isFromGemini)
        assertFalse(manualUi.isCurrentMode)
        assertFalse(manualUi.showFallbackNotice)
        assertTrue(manualUi.isManualCatalog)
        assertEquals(listOf(1f, 2f, 3f, -1f, -2f), manualUi.baselineGainsDb)
        assertEquals(setOf(PresetTrait.VOCAL), manualUi.matchedTraits)
    }

    @Test
    fun advisorUsesSelectedCatalogBaselineAndAppliesNoFilterModAttenuation() {
        val snapshot = AiListeningSnapshot(
            headphoneName = "KZ EDX Pro",
            headphoneType = "IEM",
            contextName = "CUSTOM",
            current5BandsDb = floatArrayOf(3.5f, 2.5f, 1.0f, -1.0f, -1.0f),
            hardwareMod = HardwareModTag.NO_FILTER_MOD
        )
        val offlineRec = AiEqAdvisor.recommend("cân bằng", emptySet(), HardwareModTag.NO_FILTER_MOD)
        assertEquals("flat", offlineRec.presetId)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f), offlineRec.baselineGainsDb)
        assertEquals(listOf(0f, 0f, 0f, -2.0f, -3.0f), offlineRec.finalGainsDb)

        val ui = AiPresetUiMapper.fromAdvisorRecommendation(offlineRec, showFallbackNotice = true)
        assertEquals(listOf(0f, 0f, 0f, 0f, 0f), ui.baselineGainsDb)
        assertTrue(snapshot.hardwareMod == HardwareModTag.NO_FILTER_MOD)
    }

    @Test
    fun fallbackNoticeResMapsGeminiFailureReasonsAccurately() {
        assertEquals(R.string.tab1_ai_fallback_missing_key, AiPresetUiMapper.fallbackNoticeRes("missing_api_key"))
        assertEquals(R.string.tab1_ai_fallback_network, AiPresetUiMapper.fallbackNoticeRes("network_error"))
        assertEquals(R.string.tab1_ai_fallback_network, AiPresetUiMapper.fallbackNoticeRes("timeout"))
        assertEquals(R.string.tab1_ai_fallback_empty_prompt, AiPresetUiMapper.fallbackNoticeRes("empty_prompt"))
        assertEquals(R.string.tab1_ai_fallback_quota, AiPresetUiMapper.fallbackNoticeRes("http_429"))
        assertEquals(R.string.tab1_ai_fallback_notice, AiPresetUiMapper.fallbackNoticeRes("invalid_json"))
        assertEquals(R.string.tab1_ai_fallback_notice, AiPresetUiMapper.fallbackNoticeRes(null))
    }

    @Test
    fun dialogLayoutAndBilingualTurn32StringsExist() {
        val layoutFile = resolveResFile("layout/dialog_ai_preset.xml")
        val layoutText = layoutFile.readText()
        val requiredIds = listOf(
            "etAiDescription", "btnAiSend", "chipGroupAiSuggestions",
            "chipGroupAiHardware", "chipAiModStock", "chipAiModNoFilter", "chipAiModFoam",
            "chipAiBass", "chipAiVocal", "chipAiComfort", "chipAiGaming",
            "llAiLoading", "progressAiLoading", "tvAiSourceBadge",
            "tvAiContextSummary", "tvAiFallbackNotice", "rvAiPresets",
            "tvAiMatchedPreset", "tvAiMatchedGains", "tvAiExplanation",
            "tvAiBand60Before", "tvAiBand60After", "tvAiBand60Delta",
            "tvAiBand230Before", "tvAiBand230After", "tvAiBand230Delta",
            "tvAiBand910Before", "tvAiBand910After", "tvAiBand910Delta",
            "tvAiBand3k6Before", "tvAiBand3k6After", "tvAiBand3k6Delta",
            "tvAiBand14kBefore", "tvAiBand14kAfter", "tvAiBand14kDelta",
            "btnAiAnotherSuggestion", "btnAiApply"
        )
        requiredIds.forEach { id ->
            assertTrue("Missing id @+id/$id in dialog_ai_preset.xml", layoutText.contains("@+id/$id"))
        }

        val viKeys = parseStringNames(resolveResFile("values/strings.xml"))
        val enKeys = parseStringNames(resolveResFile("values-en/strings.xml"))
        val requiredStrings = listOf(
            "tab1_ai_context_fmt", "tab1_ai_badge_gemini", "tab1_ai_badge_offline",
            "tab1_ai_loading", "tab1_ai_current_eq_label", "tab1_ai_compare_heading",
            "tab1_ai_col_band", "tab1_ai_col_before", "tab1_ai_col_after", "tab1_ai_col_delta",
            "tab1_ai_freq_60", "tab1_ai_freq_230", "tab1_ai_freq_910", "tab1_ai_freq_3k6", "tab1_ai_freq_14k",
            "tab1_ai_db_value", "tab1_ai_delta_value",
            "tab1_ai_fallback_notice", "tab1_ai_fallback_missing_key",
            "tab1_ai_fallback_network", "tab1_ai_fallback_quota",
            "tab1_ai_fallback_empty_prompt", "tab1_ai_current_mode_hint",
            "tab1_ai_mod_label", "tab1_ai_mod_stock", "tab1_ai_mod_nofilter", "tab1_ai_mod_foam",
            "tab1_ai_compare_heading_base", "tab1_ai_compare_heading_current"
        )
        requiredStrings.forEach { key ->
            assertTrue("Missing $key in values/strings.xml", key in viKeys)
            assertTrue("Missing $key in values-en/strings.xml", key in enKeys)
        }
    }

    private fun resolveResFile(relativePath: String): File = listOf(
        File("src/main/res/$relativePath"),
        File("app/src/main/res/$relativePath")
    ).firstOrNull { it.isFile }
        ?: error("Could not locate $relativePath from ${File(".").absolutePath}")

    private fun parseStringNames(xmlFile: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        return buildSet {
            for (i in 0 until nodes.length) {
                nodes.item(i).attributes?.getNamedItem("name")?.nodeValue?.let(::add)
            }
        }
    }
}
