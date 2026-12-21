package com.soundiff.app.ui.device

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class DeviceUiContractsTest {

    @Test
    fun shellAndTab1LayoutsPreserveRequiredViewBindingIds() {
        val mainLayout = resolveResFile("layout/activity_main.xml").readText()
        listOf(
            "topoBgView", "topBar", "brandWaveBox", "tvBrand", "btnLang", "btnTheme",
            "viewPager", "bottomNav", "navDeviceItem", "navEqItem", "navPresetsItem"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in activity_main.xml", mainLayout.contains("@+id/$id"))
        }

        val deviceLayout = resolveResFile("layout/fragment_device.xml").readText()
        listOf(
            "tab1_header_row", "tab1_status_dot", "tab1_tv_status", "tab1_tv_headphone_name",
            "tab1_switch_eq", "tab1_photo_section", "tab1_hero_ring_outer", "tab1_hero_ring_inner",
            "tab1_photo_slot", "tab1_iv_photo", "tab1_btn_pick_photo", "tab1_btn_reset_photo",
            "tab1_tv_env_label", "tab1_profile_row", "tab1_btn_profile_custom",
            "tab1_btn_profile_night", "tab1_btn_profile_street", "tab1_btn_profile_fps",
            "tab1_drawer_peek", "tab1_peek_search_box", "tab1_tv_peek_hint", "tab1_btn_open_finder",
            "tab1_finder_scrim", "tab1_finder_sheet", "tab1_btn_close_finder",
            "tab1_search_row", "tab1_et_search", "tab1_btn_sort",
            "tab1_filter_row", "tab1_btn_filter_all", "tab1_btn_filter_iem",
            "tab1_btn_filter_tws", "tab1_btn_filter_overear",
            "tab1_list_container", "tab1_rv_headphones", "tab1_tv_empty_list"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in fragment_device.xml", deviceLayout.contains("@+id/$id"))
        }

        val itemLayout = resolveResFile("layout/item_headphone.xml").readText()
        listOf(
            "tab1_item_root", "tab1_item_icon_box", "tab1_item_type_icon",
            "tab1_item_name", "tab1_item_meta", "tab1_item_status_pill",
            "tab1_item_mini_wave", "tab1_item_status"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in item_headphone.xml", itemLayout.contains("@+id/$id"))
        }
    }

    @Test
    fun stage1ReusableDrawablesAndStudioColorsExistForLightAndDarkModes() {
        listOf(
            "drawable/bg_studio_gradient.xml",
            "drawable/bg_selected_bronze.xml",
            "drawable/bg_studio_card.xml",
            "drawable/bg_btn_slate.xml",
            "drawable/bg_floating_island.xml",
            "drawable/bg_island_active_pill.xml",
            "drawable/seekbar_tactile_track.xml",
            "drawable/seekbar_tactile_thumb.xml",
            "drawable/ic_brand_wave.xml",
            "drawable/ic_mini_wave.xml",
            "drawable/bg_wave_cap.xml"
        ).forEach { path ->
            assertTrue("Missing required Stage 1 drawable res/$path", resolveResFile(path).isFile)
        }

        val lightColors = parseResourceNames(resolveResFile("values/colors.xml"), "color")
        val darkColors = parseResourceNames(resolveResFile("values-night/colors.xml"), "color")
        listOf(
            "studio_bg_top", "studio_bg_mid", "studio_bg_bottom",
            "studio_sheet_bg", "studio_sheet_stroke", "studio_card", "studio_card_soft",
            "studio_text", "studio_text_muted", "studio_accent", "studio_accent_dark",
            "studio_sel_start", "studio_sel_end", "studio_slate",
            "studio_island_bg", "studio_island_border", "studio_island_active_pill",
            "studio_topo_stroke", "studio_dot_green", "studio_dot_warn"
        ).forEach { token ->
            assertTrue("Missing light color $token", token in lightColors)
            assertTrue("Missing dark color $token", token in darkColors)
        }
    }

    @Test
    fun stage1BilingualStringsMatchBetweenVietnameseAndEnglish() {
        val viKeys = parseResourceNames(resolveResFile("values/strings.xml"), "string")
        val enKeys = parseResourceNames(resolveResFile("values-en/strings.xml"), "string")
        listOf(
            "tab1_status_auto_eq", "tab1_status_original",
            "tab1_status_disconnected_auto_eq", "tab1_status_disconnected_original",
            "tab1_find_peek_fmt", "tab1_finder_title", "tab1_finder_sub_fmt",
            "tab1_loading_catalog", "tab1_cd_wave", "tab1_cd_theme",
            "tab1_cd_pick_photo", "tab1_cd_reset_photo",
            "tab1_cd_open_finder", "tab1_cd_close_finder"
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

    private fun parseResourceNames(xmlFile: File, tagName: String): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName(tagName)
        return buildSet {
            for (i in 0 until nodes.length) {
                nodes.item(i).attributes?.getNamedItem("name")?.nodeValue?.let(::add)
            }
        }
    }
}
