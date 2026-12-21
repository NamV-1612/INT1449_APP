package com.soundiff.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HeadphoneCatalogTest {

    private fun sampleBands10(gain: Double = 2.0): List<EqBand> =
        listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
            .map { freq -> EqBand(freqHz = freq, gainDb = gain) }

    @Test
    fun bandsForContextReturnsPrecomputedProfilesAndNullForCustom() {
        val profile = HeadphoneProfile(
            id = "test-hp",
            name = "Test Headphone",
            type = "In-ear",
            measurementSource = "oratory1990",
            preampDb = -3.0,
            bands10 = sampleBands10(1.0),
            nightBands = listOf(-1.5f, -0.5f, 1.0f, -2.5f, -4.0f),
            streetBands = listOf(3.5f, 1.5f, 1.0f, 1.5f, 0.5f),
            fpsBands = listOf(-3.0f, -2.0f, 3.0f, 4.5f, 2.0f)
        )

        assertNull(profile.bandsForContext(ListeningContext.CUSTOM))
        assertArrayEquals(
            floatArrayOf(-1.5f, -0.5f, 1.0f, -2.5f, -4.0f),
            profile.bandsForContext(ListeningContext.NIGHT),
            0.001f
        )
        assertArrayEquals(
            floatArrayOf(3.5f, 1.5f, 1.0f, 1.5f, 0.5f),
            profile.bandsForContext(ListeningContext.STREET),
            0.001f
        )
        assertArrayEquals(
            floatArrayOf(-3.0f, -2.0f, 3.0f, 4.5f, 2.0f),
            profile.bandsForContext(ListeningContext.FPS),
            0.001f
        )
    }

    @Test
    fun bandsForContextFallsBackTo5BandGainsPlusContextDeltaAndClampsRange() {
        val legacyProfile = HeadphoneProfile(
            id = "legacy",
            name = "Legacy Profile",
            type = "Chụp tai",
            measurementSource = "oratory1990",
            preampDb = -2.0,
            bands10 = sampleBands10(11.0)
        )

        assertNull(legacyProfile.nightBands)
        assertNull(legacyProfile.bandsForContext(ListeningContext.CUSTOM))
        assertArrayEquals(
            floatArrayOf(9.5f, 9.5f, 11.5f, 9.0f, 9.0f),
            legacyProfile.bandsForContext(ListeningContext.NIGHT),
            0.001f
        )
        assertArrayEquals(
            floatArrayOf(12.0f, 12.0f, 11.5f, 12.0f, 12.0f),
            legacyProfile.bandsForContext(ListeningContext.STREET),
            0.001f
        )
        assertArrayEquals(
            floatArrayOf(9.0f, 9.0f, 12.0f, 12.0f, 12.0f),
            legacyProfile.bandsForContext(ListeningContext.FPS),
            0.001f
        )
    }

    @Test
    fun expandedAssetsCatalogIsMinifiedValidAndSupportsFilterAndSort() {
        val assetsFile = locateFile("src/main/assets/autoeq_headphones.json", "app/src/main/assets/autoeq_headphones.json")
        val dataFile = locateFile("../data/autoeq_headphones.json", "../../data/autoeq_headphones.json")

        val rawAssets = assetsFile.readText(Charsets.UTF_8)
        assertFalseNewlines(rawAssets)
        assertEquals(rawAssets, dataFile.readText(Charsets.UTF_8))

        val profiles = assetsFile.bufferedReader(Charsets.UTF_8).use { reader ->
            HeadphoneRepository.parseHeadphonesJson(reader)
        }
        assertTrue("Expected >= 5000 AutoEq profiles, got ${profiles.size}", profiles.size >= 5000)

        val allowedTypes = setOf("In-ear", "TWS", "Chụp tai")
        val ids = HashSet<String>(profiles.size * 2)
        profiles.forEach { hp ->
            assertTrue("Duplicate or blank id: ${hp.id}", hp.id.isNotBlank() && ids.add(hp.id))
            assertTrue("Blank name for ${hp.id}", hp.name.isNotBlank())
            assertTrue("Invalid type '${hp.type}' for ${hp.id}", hp.type in allowedTypes)
            assertTrue("Blank source for ${hp.id}", hp.measurementSource.isNotBlank())
            assertEquals("Expected 10 bands for ${hp.id}", 10, hp.bands10.size)

            listOf(ListeningContext.NIGHT, ListeningContext.STREET, ListeningContext.FPS).forEach { ctx ->
                val rawList = when (ctx) {
                    ListeningContext.NIGHT -> hp.nightBands
                    ListeningContext.STREET -> hp.streetBands
                    ListeningContext.FPS -> hp.fpsBands
                    ListeningContext.CUSTOM -> null
                }
                assertNotNull("Missing $ctx bands for ${hp.id}", rawList)
                assertEquals("Expected 5 $ctx bands for ${hp.id}", 5, rawList!!.size)
                assertTrue(
                    "Out of range $ctx bands for ${hp.id}: $rawList",
                    rawList.all { it.isFinite() && it in -12f..12f }
                )
            }
        }

        // Preserve original curated IDs
        val idSet = ids
        listOf("kz_zsn_pro_x", "apple_airpods_pro_2", "sony_wh_1000xm4", "sennheiser_hd_560s").forEach {
            assertTrue("Missing curated profile $it", it in idSet)
        }

        val iemList = HeadphoneRepository.filterAndSort(profiles, "", HeadphoneFilter.IN_EAR, HeadphoneSort.DEFAULT)
        val twsList = HeadphoneRepository.filterAndSort(profiles, "", HeadphoneFilter.TWS, HeadphoneSort.DEFAULT)
        val overList = HeadphoneRepository.filterAndSort(profiles, "", HeadphoneFilter.OVER_EAR, HeadphoneSort.DEFAULT)
        assertTrue(iemList.isNotEmpty())
        assertTrue(twsList.isNotEmpty())
        assertTrue(overList.isNotEmpty())
        assertEquals(profiles.size, iemList.size + twsList.size + overList.size)

        val sortedAz = HeadphoneRepository.filterAndSort(profiles, "sony", HeadphoneFilter.ALL, HeadphoneSort.NAME_AZ)
        assertTrue(sortedAz.size >= 10)
        assertTrue(sortedAz.zipWithNext().all { (a, b) -> a.name.lowercase() <= b.name.lowercase() })

        val sortedZa = HeadphoneRepository.filterAndSort(profiles, "sony", HeadphoneFilter.ALL, HeadphoneSort.NAME_ZA)
        assertTrue(sortedZa.zipWithNext().all { (a, b) -> a.name.lowercase() >= b.name.lowercase() })
    }

    @Test
    fun defaultDrawableMapsAllThreeHeadphoneCategoriesToStudioPhotos() {
        assertEquals(
            com.soundiff.app.R.drawable.hp_iem,
            HeadphoneRepository.defaultDrawableForType("In-ear")
        )
        assertEquals(
            com.soundiff.app.R.drawable.hp_tws,
            HeadphoneRepository.defaultDrawableForType("TWS")
        )
        assertEquals(
            com.soundiff.app.R.drawable.hp_overear,
            HeadphoneRepository.defaultDrawableForType("Chụp tai")
        )
    }

    private fun assertFalseNewlines(text: String) {
        assertTrue("Expected single-line minified JSON", !text.contains('\n') && !text.contains('\r'))
    }

    private fun locateFile(vararg candidates: String): File =
        candidates.map(::File).firstOrNull { it.isFile }
            ?: error("Could not locate any of: ${candidates.joinToString()} from ${File(".").absolutePath}")

    private fun locateDir(vararg candidates: String): File =
        candidates.map(::File).firstOrNull { it.isDirectory }
            ?: error("Could not locate dir among: ${candidates.joinToString()} from ${File(".").absolutePath}")
}
