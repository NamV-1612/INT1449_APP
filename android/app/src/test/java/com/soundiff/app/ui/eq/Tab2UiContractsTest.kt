package com.soundiff.app.ui.eq

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class Tab2UiContractsTest {

    @Test
    fun tab2EqLayoutPreservesAllRequiredViewBindingIds() {
        val eqLayout = resolveResFile("layout/fragment_eq.xml").readText()
        listOf(
            "tab2_header_row", "tab2_status_dot", "tab2_tv_status", "tab2_tv_headphone",
            "tab2_switch_master_eq", "tab2_btn_ab_test", "tab2_btn_ai_preset",
            "tab2_eq_card", "tab2_eq_body", "tab2_curve_view",
            "tab2_tv_adjusting_lbl", "tab2_tv_big_db", "tab2_btn_basic", "tab2_btn_pro",
            "tab2_context_banner", "tab2_tv_context_banner_title",
            "tab2_tv_context_banner_desc", "tab2_btn_switch_custom",
            "tab2_sliders_container", "tab2_btn_auto_neg",
            "tab2_basic_group", "tab2_tv_bass", "tab2_chip_bass", "tab2_seek_bass",
            "tab2_tv_mid", "tab2_chip_mid", "tab2_seek_mid",
            "tab2_tv_treble", "tab2_chip_treble", "tab2_seek_treble",
            "tab2_pro_group", "tab2_tv_p60", "tab2_seek_p60",
            "tab2_tv_p230", "tab2_seek_p230", "tab2_tv_p910", "tab2_seek_p910",
            "tab2_tv_p3k6", "tab2_seek_p3k6", "tab2_tv_p14k", "tab2_seek_p14k",
            "tab2_tv_bass_boost", "tab2_chip_bass_boost", "tab2_seek_bass_boost",
            "tab2_tv_virtualizer", "tab2_chip_virtualizer", "tab2_seek_virtualizer"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in fragment_eq.xml", eqLayout.contains("@+id/$id"))
        }
        assertTrue(
            "tab2_tv_speaker_warning should be removed from fragment_eq.xml",
            !eqLayout.contains("@+id/tab2_tv_speaker_warning")
        )
        assertTrue(
            "tab2_mini_player_card should be replaced by globalMiniPlayer in activity_main.xml",
            !eqLayout.contains("@+id/tab2_mini_player_card")
        )
        val mainLayout = resolveResFile("layout/activity_main.xml").readText()
        assertTrue("Missing @+id/globalMiniPlayer in activity_main.xml", mainLayout.contains("@+id/globalMiniPlayer"))
    }

    @Test
    fun soundTestLayoutPreservesAllIdsAndTenProgressSegments() {
        val abLayout = resolveResFile("layout/activity_sound_test.xml").readText()
        listOf(
            "tab2_ab_btn_close", "tab2_ab_tv_title", "tab2_ab_tv_step_count",
            "tab2_ab_progress_segments", "tab2_ab_progress_bar",
            "tab2_ab_tv_step_title", "tab2_ab_tv_step_hint",
            "tab2_ab_tv_track_freq", "tab2_ab_tv_preview_status", "tab2_ab_btn_play_pause",
            "tab2_ab_card_a", "tab2_ab_inner_a", "tab2_ab_badge_a", "tab2_ab_tv_tag_a",
            "tab2_ab_tv_title_a", "tab2_ab_tv_sub_a", "tab2_ab_wave_pill_a", "tab2_ab_wave_a",
            "tab2_ab_card_b", "tab2_ab_inner_b", "tab2_ab_badge_b", "tab2_ab_tv_tag_b",
            "tab2_ab_tv_title_b", "tab2_ab_tv_sub_b", "tab2_ab_wave_pill_b", "tab2_ab_wave_b",
            "tab2_ab_seek_b", "tab2_ab_btn_minus", "tab2_ab_btn_plus",
            "tab2_ab_tv_delta_big", "tab2_ab_tv_headphone", "tab2_ab_tv_summary",
            "tab2_ab_btn_prev", "tab2_ab_btn_next"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in activity_sound_test.xml", abLayout.contains("@+id/$id"))
        }
        (1..10).forEach { seg ->
            assertTrue(
                "Missing @+id/tab2_ab_seg_$seg in activity_sound_test.xml",
                abLayout.contains("@+id/tab2_ab_seg_$seg")
            )
        }
    }

    @Test
    fun stage2ABilingualStringsExistInViAndEn() {
        val viKeys = parseStringNames(resolveResFile("values/strings.xml"))
        val enKeys = parseStringNames(resolveResFile("values-en/strings.xml"))
        listOf(
            "tab2_adjusting_fmt", "tab2_band_bass_short", "tab2_band_bass_hz",
            "tab2_band_mid_short", "tab2_band_mid_hz",
            "tab2_band_treble_short", "tab2_band_treble_hz",
            "tab2_ab_next_step_fmt"
        ).forEach { key ->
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
