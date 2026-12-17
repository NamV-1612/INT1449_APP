package com.soundiff.app.ui.presets

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class Tab3UiContractsTest {

    @Test
    fun tab3LayoutsAndSyncDialogsPreserveAllRequiredIds() {
        val presetsLayout = resolveResFile("layout/fragment_presets.xml").readText()
        listOf(
            "tab3_tv_title", "tab3_tv_code_label", "tab3_status_dot", "tab3_tv_sync_label",
            "tab3_tv_sync_code", "tab3_btn_copy_sync", "tab3_btn_change_sync", "tab3_btn_own_vault",
            "tab3_tv_current_headphone", "tab3_tv_status", "tab3_edit_code", "tab3_btn_download",
            "tab3_btn_save", "tab3_tv_presets_label", "tab3_tv_empty", "tab3_rv_presets"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in fragment_presets.xml", presetsLayout.contains("@+id/$id"))
        }

        val folderLayout = resolveResFile("layout/item_preset_folder.xml").readText()
        listOf(
            "tab3_folder_card", "tab3_folder_icon_box", "tab3_iv_folder_icon",
            "tab3_folder_mini_wave", "tab3_tv_folder_name", "tab3_tv_folder_count",
            "tab3_iv_folder_chevron"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in item_preset_folder.xml", folderLayout.contains("@+id/$id"))
        }

        val presetLayout = resolveResFile("layout/item_preset.xml").readText()
        listOf(
            "tab3_preset_card", "tab3_tv_applied", "tab3_preset_icon_box",
            "tab3_iv_preset_source", "tab3_preset_mini_wave", "tab3_tv_preset_name",
            "tab3_tv_source", "tab3_tv_preset_mode", "tab3_tv_preset_values",
            "tab3_btn_apply", "tab3_btn_share", "tab3_btn_delete"
        ).forEach { id ->
            assertTrue("Missing @+id/$id in item_preset.xml", presetLayout.contains("@+id/$id"))
        }

        val saveDialogLayout = resolveResFile("layout/dialog_save_sync.xml").readText()
        listOf("tab3_tv_save_headphone", "tab3_edit_name", "tab3_switch_cloud", "tab3_tv_cloud_hint")
            .forEach { id ->
                assertTrue("Missing @+id/$id in dialog_save_sync.xml", saveDialogLayout.contains("@+id/$id"))
            }

        val syncDialogLayout = resolveResFile("layout/dialog_sync_code.xml").readText()
        assertTrue(
            "Missing @+id/tab3_edit_sync_code in dialog_sync_code.xml",
            syncDialogLayout.contains("@+id/tab3_edit_sync_code")
        )
    }

    @Test
    fun aiPresetDialogPinsBottomActionsOutsideNestedScrollView() {
        val aiLayout = resolveResFile("layout/dialog_ai_preset.xml").readText()
        val nestedEndIndex = aiLayout.lastIndexOf("</androidx.core.widget.NestedScrollView>")
        val anotherBtnIndex = aiLayout.indexOf("@+id/btnAiAnotherSuggestion")
        val applyBtnIndex = aiLayout.indexOf("@+id/btnAiApply")

        assertTrue("NestedScrollView missing from dialog_ai_preset.xml", nestedEndIndex > 0)
        assertTrue(
            "btnAiAnotherSuggestion must be pinned outside NestedScrollView",
            anotherBtnIndex > nestedEndIndex
        )
        assertTrue(
            "btnAiApply must be pinned outside NestedScrollView",
            applyBtnIndex > nestedEndIndex
        )

        val aiItemLayout = resolveResFile("layout/item_ai_preset.xml").readText()
        listOf("aiPresetRow", "tvAiPresetName", "tvAiPresetDescription", "tvAiPresetGains", "tvAiPresetSelected")
            .forEach { id ->
                assertTrue("Missing @+id/$id in item_ai_preset.xml", aiItemLayout.contains("@+id/$id"))
            }
    }

    @Test
    fun stage2BBilingualStringsExistInViAndEn() {
        val viKeys = parseStringNames(resolveResFile("values/strings.xml"))
        val enKeys = parseStringNames(resolveResFile("values-en/strings.xml"))
        listOf(
            "tab3_cloud_live", "tab3_own_vault_pill",
            "tab3_folder_count_fmt", "tab3_preset_db_badge", "tab3_ai_close_cd"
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
