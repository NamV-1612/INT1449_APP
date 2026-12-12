package com.soundiff.app.data

import com.soundiff.app.R
import com.soundiff.app.audio.EqUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class AiPromptContextTest {

    private val iemHeadphone = HeadphoneProfile(
        id = "kz-zsn-pro-x",
        name = "KZ ZSN Pro X",
        type = "In-ear",
        measurementSource = "AutoEq",
        preampDb = -4.2,
        bands10 = List(10) { EqBand(31.0 * (it + 1), 0.5) }
    )

    private val twsHeadphone = iemHeadphone.copy(
        id = "airpods-pro-2",
        name = "Apple AirPods Pro 2",
        type = "TWS"
    )

    private val overEarHeadphone = iemHeadphone.copy(
        id = "sony-wh-1000xm4",
        name = "Sony WH-1000XM4",
        type = "Chụp tai"
    )

    @Test
    fun buildSnapshotNormalizesHeadphoneTypesAndCopiesBands() {
        val iemSnapshot = AiPromptContext.buildSnapshot(
            EqUiState(selectedHeadphone = iemHeadphone, context = ListeningContext.CUSTOM)
        )
        assertEquals("KZ ZSN Pro X", iemSnapshot.headphoneName)
        assertEquals("IEM", iemSnapshot.headphoneType)
        assertEquals("CUSTOM", iemSnapshot.contextName)
        assertEquals(5, iemSnapshot.current5BandsDb.size)

        val twsSnapshot = AiPromptContext.buildSnapshot(
            EqUiState(selectedHeadphone = twsHeadphone, context = ListeningContext.STREET)
        )
        assertEquals("TWS", twsSnapshot.headphoneType)
        assertEquals("STREET", twsSnapshot.contextName)

        val overEarSnapshot = AiPromptContext.buildSnapshot(
            EqUiState(selectedHeadphone = overEarHeadphone, context = ListeningContext.FPS)
        )
        assertEquals("Chụp tai", overEarSnapshot.headphoneType)
        assertEquals("FPS", overEarSnapshot.contextName)

        val englishOverEar = AiPromptContext.buildSnapshot(
            EqUiState(selectedHeadphone = overEarHeadphone.copy(type = "over-ear"))
        )
        assertEquals("Chụp tai", englishOverEar.headphoneType)

        val defaultSnapshot = AiPromptContext.buildSnapshot(
            EqUiState(selectedHeadphone = null, eqEnabled = false, context = ListeningContext.NIGHT)
        )
        assertEquals("Default", defaultSnapshot.headphoneName)
        assertEquals("General", defaultSnapshot.headphoneType)
        assertEquals("NIGHT", defaultSnapshot.contextName)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f, 0f), defaultSnapshot.current5BandsDb, 0f)

        val state = EqUiState(selectedHeadphone = iemHeadphone, eqEnabled = true)
        val expectedBands = state.effective5BandsDb()
        val snapshot = AiPromptContext.buildSnapshot(state)
        assertArrayEquals(expectedBands, snapshot.current5BandsDb, 0f)
        snapshot.current5BandsDb[0] = 99f
        assertNotEquals(99f, state.effective5BandsDb()[0], 0.01f)
    }

    @Test
    fun quickPromptsReturnFourUniqueChipsAcrossAllContextsAndHeadphonesInViAndEn() {
        val viResolver = loadXmlResolver("values/strings.xml", Locale("vi", "VN"))
        val enResolver = loadXmlResolver("values-en/strings.xml", Locale.US)

        val profiles = listOf(iemHeadphone, twsHeadphone, overEarHeadphone, null)

        listOf("VI" to viResolver, "EN" to enResolver).forEach { (lang, resolver) ->
            ListeningContext.entries.forEach { context ->
                val labelsByCategory = mutableSetOf<List<String>>()
                profiles.forEach { profile ->
                    val state = EqUiState(selectedHeadphone = profile, context = context)
                    val prompts = AiPromptContext.quickPromptsFor(state, resolver)

                    assertEquals("$lang/$context/${profile?.type} must return 4 chips", 4, prompts.size)
                    assertEquals(
                        "$lang/$context/${profile?.type} chip labels must be unique",
                        4,
                        prompts.map { it.label }.distinct().size
                    )
                    assertEquals(
                        "$lang/$context/${profile?.type} chip queries must be unique",
                        4,
                        prompts.map { it.query }.distinct().size
                    )
                    prompts.forEach { chip ->
                        assertTrue("$lang blank label", chip.label.isNotBlank())
                        assertTrue("$lang blank query", chip.query.isNotBlank())
                        assertFalse("$lang unresolved format arg in ${chip.query}", chip.query.contains("%1\$s"))
                    }

                    val expectedTargetName = profile?.name
                        ?: if (lang == "VI") "tai nghe hiện tại" else "current headphones"
                    assertTrue(
                        "$lang/$context should reference $expectedTargetName",
                        prompts.any { it.query.contains(expectedTargetName) }
                    )

                    labelsByCategory += prompts.map { it.label }
                }

                assertEquals(
                    "$lang/$context must adapt chips for IEM, TWS, Chụp tai, and null headphone",
                    4,
                    labelsByCategory.size
                )
            }

            val contextSets = ListeningContext.entries.map { context ->
                AiPromptContext.quickPromptsFor(
                    EqUiState(selectedHeadphone = iemHeadphone, context = context),
                    resolver
                ).map { it.label }
            }.toSet()
            assertEquals("$lang must produce distinct chip sets per ListeningContext", 4, contextSets.size)
        }
    }

    private fun loadXmlResolver(
        relativePath: String,
        locale: Locale
    ): (Int, Array<out Any>) -> String {
        val resFile = listOf(
            File("src/main/res/$relativePath"),
            File("app/src/main/res/$relativePath")
        ).firstOrNull { it.isFile }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resFile)
        val nodes = doc.getElementsByTagName("string")
        val byName = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val item = nodes.item(i)
            val nameAttr = item.attributes?.getNamedItem("name")?.nodeValue ?: continue
            byName[nameAttr] = item.textContent
        }

        val byId = mutableMapOf<Int, String>()
        R.string::class.java.fields.forEach { field ->
            val id = field.getInt(null)
            byName[field.name]?.let { value -> byId[id] = value }
        }

        return { resId, args ->
            val template = byId[resId] ?: error("Missing string id $resId in $relativePath")
            if (args.isEmpty()) template else String.format(locale, template, *args)
        }
    }
}
