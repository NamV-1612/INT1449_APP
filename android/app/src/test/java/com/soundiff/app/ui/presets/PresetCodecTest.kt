package com.soundiff.app.ui.presets

import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.EqBand
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.ListeningContext
import org.junit.Assert.*
import org.junit.Test

class PresetCodecTest {
    private val headphone = HeadphoneProfile(
        "sony-xm4", "Sony WH-1000XM4", "over-ear", "AutoEq", -3.0,
        List(10) { EqBand(30.0 * (it + 1), it.toDouble() / 2) }
    )

    private fun state() = EqUiState(
        headphones = listOf(headphone), selectedHeadphone = headphone,
        context = ListeningContext.NIGHT, eqEnabled = true, isProMode = true,
        basicOffsets = floatArrayOf(-2f, 0.5f, 4f),
        proOffsets = floatArrayOf(1f, -2f, 3f, -4f, 5f),
        bassBoostPercent = 70, virtualizerPercent = 20
    )

    @Test fun roundTripRestoresAllAudioSettingsWithoutDoubleApplyingAutoEq() {
        val original = state()
        val saved = SavedPreset.capture("Êm tai ban đêm", original)
        val restored = PresetCodec.decode(PresetCodec.encode(listOf(saved))).single()
        val applied = restored.settings.applyTo(EqUiState())
        assertEquals(saved, restored)
        assertTrue(restored.settings.matches(applied))
        assertArrayEquals(original.effective5BandsDb(), applied.effective5BandsDb(), 0f)
    }

    @Test fun basicModeAndDisabledEqSurviveRoundTrip() {
        val original = state().copy(isProMode = false, eqEnabled = false)
        val saved = SavedPreset.capture("Âm gốc", original)
        val applied = PresetCodec.decode(PresetCodec.encode(listOf(saved))).single()
            .settings.applyTo(state())
        assertFalse(applied.eqEnabled)
        assertFalse(applied.isProMode)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f, 0f), applied.effective5BandsDb(), 0f)
        assertArrayEquals(original.basicOffsets, applied.basicOffsets, 0f)
    }

    @Test fun captureAndApplyDoNotShareMutableGainArrays() {
        val original = state()
        val saved = SavedPreset.capture("Snapshot", original)
        original.basicOffsets[0] = 12f
        original.proOffsets[0] = 12f
        assertEquals(-2f, saved.settings.basicOffsets[0], 0f)
        assertEquals(1f, saved.settings.proOffsets[0], 0f)
        val applied = saved.settings.applyTo(EqUiState())
        applied.proOffsets[0] = -12f
        assertEquals(1f, saved.settings.proOffsets[0], 0f)
    }

    @Test fun applyPreservesPlaybackSyncAndRegistryAndUsesCurrentHeadphoneEntry() {
        val updatedHeadphone = headphone.copy(name = "Updated catalog name")
        val current = EqUiState(
            headphones = listOf(updatedHeadphone),
            isPlaying = true, externalAppsEnabled = true, syncCode = "KEEP-ME"
        )
        val applied = PresetSettings.capture(state()).applyTo(current)
        assertTrue(applied.isPlaying)
        assertTrue(applied.externalAppsEnabled)
        assertEquals("KEEP-ME", applied.syncCode)
        assertSame(current.headphones, applied.headphones)
        assertSame(updatedHeadphone, applied.selectedHeadphone)
    }

    @Test fun noHeadphoneSelectionHasItsOwnFolderAndCanBeRestored() {
        val saved = SavedPreset.capture("Default", EqUiState())
        assertEquals(SavedPreset.DEFAULT_FOLDER, saved.folderKey)
        assertNull(saved.settings.applyTo(state()).selectedHeadphone)
    }

    @Test fun foldersUseHeadphoneIdAndKeepNewestPresetsFirst() {
        val first = SavedPreset.capture("First", state()).copy(createdAt = 1)
        val second = SavedPreset.capture("Second", state()).copy(createdAt = 2)
        val otherHeadphone = headphone.copy(id = "different-id")
        val third = SavedPreset.capture("Third", state().copy(selectedHeadphone = otherHeadphone))
            .copy(createdAt = 3)
        val folders = groupPresets(listOf(first, second, third))
        assertEquals(2, folders.size)
        assertEquals("different-id", folders.first().key)
        assertEquals(listOf(second.id, first.id), folders.last().presets.map { it.id })
    }

    @Test fun sharedModelReceivesIndependentBasicOffsets() {
        val saved = SavedPreset.capture("Share state", state())
        val shared = saved.toEqPreset("Default")
        assertEquals(saved.id, shared.id)
        assertFalse(shared.isCloud)
        assertNull(shared.shareCode)
        shared.basicOffsets[0] = 12f
        assertEquals(-2f, saved.settings.basicOffsets[0], 0f)
    }

    @Test fun emptyVaultIsValid() {
        assertTrue(PresetCodec.decode(PresetCodec.encode(emptyList())).isEmpty())
    }

    @Test fun malformedAndUnsupportedVaultsAreRejected() {
        listOf("not json", "{}", """{"version":2,"presets":[]}""").forEach { invalid ->
            assertTrue(runCatching { PresetCodec.decode(invalid) }.isFailure)
        }
    }

    @Test fun incompleteSettingsAndUnknownContextsAreRejected() {
        val json = PresetCodec.encode(listOf(SavedPreset.capture("Test", state())))
        assertTrue(runCatching {
            PresetCodec.decode(json.replace("\"NIGHT\"", "\"UNKNOWN\""))
        }.isFailure)
        assertTrue(runCatching {
            PresetCodec.decode(json.replace("\"proOffsets\"", "\"missingOffsets\""))
        }.isFailure)
    }

    @Test fun invalidGainArraysNamesAndDuplicateIdsAreRejected() {
        val preset = SavedPreset.capture("Test", state())
        assertTrue(runCatching {
            PresetCodec.encode(listOf(preset.copy(settings =
                preset.settings.copy(proOffsets = listOf(1f)))))
        }.isFailure)
        assertTrue(runCatching {
            PresetCodec.encode(listOf(preset.copy(settings =
                preset.settings.copy(basicOffsets = listOf(Float.NaN, 0f, 0f)))))
        }.isFailure)
        assertTrue(runCatching { PresetCodec.encode(listOf(preset.copy(name = " "))) }.isFailure)
        assertTrue(runCatching { PresetCodec.encode(listOf(preset, preset)) }.isFailure)
    }
}
