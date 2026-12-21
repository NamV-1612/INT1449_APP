package com.soundiff.app.ui.presets

import com.soundiff.app.audio.EqUiState
import org.junit.Assert.*
import org.junit.Test

class CloudPresetTest {
    private fun preset() = SavedPreset.capture("Test", EqUiState())
    private fun cloudPreset(code: String) =
        preset().copy(cloud = CloudIdentity("owner", code, "ABC123"))

    @Test fun codesHaveSeparateFormatsAndNormalizeWithRootLocale() {
        repeat(100) {
            assertTrue(CloudCodes.isShare(CloudCodes.share()))
            val generated = CloudCodes.sync()
            assertTrue(CloudCodes.isSync(generated))
            assertTrue(generated.startsWith("SND-"))
        }
        val devA = CloudCodes.forDevice("9774d56d682e549c")
        val devB = CloudCodes.forDevice("9774d56d682e549c")
        assertTrue(CloudCodes.isSync(devA))
        assertEquals(devA, devB)
        assertTrue(devA.startsWith("SND-"))
        assertEquals(12, devA.length)
        assertTrue(CloudCodes.forDevice(null).startsWith("SND-"))
        assertEquals("ABC123", CloudCodes.normalize("  abc123  "))
        assertFalse(CloudCodes.isSync("ABC123"))
        assertFalse(CloudCodes.isShare("SND-ABC123"))
        assertFalse(CloudCodes.isSync("../secrets"))
        assertFalse(CloudCodes.isShare("A B123"))
    }

    @Test fun legacyLocalVaultWithoutCloudFieldStillLoads() {
        val saved = preset()
        val legacy = PresetCodec.encode(listOf(saved)).replace(",\"cloud\":null", "")
        val loaded = PresetCodec.decode(legacy).single()
        assertEquals(saved, loaded)
        assertNull(loaded.cloud)
    }

    @Test fun cloudIdentitySurvivesStorageAndSharedStateHasCloudFlag() {
        val saved = cloudPreset("SYNC-ABCDEFGH12345678")
        val loaded = PresetCodec.decode(PresetCodec.encode(listOf(saved))).single()
        assertEquals(saved, loaded)
        assertTrue(loaded.toEqPreset("Default").isCloud)
        assertEquals("ABC123", loaded.toEqPreset("Default").shareCode)
    }

    @Test fun invalidCloudIdentityIsRejected() {
        val invalid = preset().copy(cloud = CloudIdentity("owner", "../path", "bad"))
        assertTrue(runCatching { PresetCodec.encode(listOf(invalid)) }.isFailure)
    }

    @Test fun snapshotReplacementPreservesLocalAndOtherVaultsAndRemovesRemoteDeletions() {
        val local = preset()
        val old = cloudPreset("SYNC-AAAAAAAAAAAAAAAA")
        val other = cloudPreset("SYNC-BBBBBBBBBBBBBBBB")
        val incoming = cloudPreset("SYNC-AAAAAAAAAAAAAAAA")
        val merged = replaceCloudVault(listOf(local, old, other),
            "SYNC-AAAAAAAAAAAAAAAA", listOf(incoming))
        assertEquals(listOf(local, other, incoming), merged)
        assertFalse(merged.any { it.id == old.id })
        assertEquals(listOf(local, other),
            replaceCloudVault(merged, "SYNC-AAAAAAAAAAAAAAAA", emptyList()))
    }

    @Test fun crossVaultIdsCannotOverwriteLocalData() {
        val local = preset()
        val conflicting = cloudPreset("SYNC-AAAAAAAAAAAAAAAA").copy(id = local.id)
        assertTrue(runCatching {
            replaceCloudVault(listOf(local), "SYNC-AAAAAAAAAAAAAAAA", listOf(conflicting))
        }.isFailure)
    }

    @Test fun mergeImportedPresetsAppendsUniquePresetsWithoutModifyingExistingOnes() {
        val existing = preset().copy(name = "Existing Warm")
        val duplicate = preset().copy(name = "existing warm")
        val incomingNew = SavedPreset.capture("Fresh Vocal", EqUiState(bassBoostPercent = 55))

        val (merged, added) = mergeImportedPresets(
            current = listOf(existing),
            incoming = listOf(duplicate, incomingNew)
        )
        assertEquals(2, merged.size)
        assertEquals(listOf(existing, incomingNew), merged)
        assertEquals(listOf(incomingNew), added)
    }

    @Test fun presetSettingsMatchesWithSignedZeroAndMarksUserEditedOnApply() {
        val saved = SavedPreset.capture(
            "Clean Vocal",
            EqUiState(
                basicOffsets = floatArrayOf(0.0f, 2.0f, -1.5f),
                proOffsets = floatArrayOf(0.0f, 0.0f, 2.0f, -1.5f, -1.5f),
                hasUserEditedCustomEq = true
            )
        )
        val liveWithNegZero = EqUiState(
            basicOffsets = floatArrayOf(-0.0f, 2.0f, -1.5f),
            proOffsets = floatArrayOf(-0.0f, -0.0f, 2.0f, -1.5f, -1.5f),
            hasUserEditedCustomEq = false
        )
        assertTrue(saved.settings.matches(liveWithNegZero))
        val applied = saved.settings.applyTo(EqUiState())
        assertTrue(applied.hasUserEditedCustomEq)
        assertTrue(saved.settings.matches(applied))
    }
}
