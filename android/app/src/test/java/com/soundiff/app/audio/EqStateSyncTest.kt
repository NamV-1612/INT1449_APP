package com.soundiff.app.audio

import com.soundiff.app.data.EqBand
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.ListeningContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqStateSyncTest {

    private fun sampleHeadphone() = HeadphoneProfile(
        id = "test_hp",
        name = "Test IEM",
        type = "In-ear",
        measurementSource = "oratory1990",
        preampDb = -2.0,
        bands10 = listOf(
            EqBand(31.0, 0.0),
            EqBand(62.0, 2.0),
            EqBand(125.0, 0.0),
            EqBand(250.0, -2.0),
            EqBand(500.0, 0.0),
            EqBand(1000.0, 1.0),
            EqBand(2000.0, 0.0),
            EqBand(4000.0, 4.0),
            EqBand(8000.0, 0.0),
            EqBand(16000.0, -2.0)
        )
    )

    @Test
    fun withProBand_updatesBasicOffsetsAverageAndKeepsSoundConsistentAcrossModes() {
        val initial = EqUiState(isProMode = true)
            .withProBand(0, 8.0f)
            .withProBand(1, 2.0f)
            .withProBand(2, -3.0f)
            .withProBand(3, 4.0f)
            .withProBand(4, 6.0f)

        assertArrayEquals(floatArrayOf(5.0f, -3.0f, 5.0f), initial.basicOffsets, 0.001f)
        assertArrayEquals(
            initial.effective5BandsDb(),
            initial.copy(isProMode = false).effective5BandsDb(),
            0.001f
        )
    }

    @Test
    fun withBasicBand_shiftsProBandsByDeltaAndPreservesTilt() {
        val start = EqUiState(isProMode = false)
            .withProBand(0, 6.0f)
            .withProBand(1, 2.0f) // basic bass = 4.0f

        val raised = start.withBasicBand(0, 7.0f) // +3.0 dB shift
        assertArrayEquals(floatArrayOf(9.0f, 5.0f, 1.5f, -1.0f, -1.0f), raised.proOffsets, 0.001f)
        assertArrayEquals(floatArrayOf(7.0f, 1.5f, -1.0f), raised.basicOffsets, 0.001f)
    }

    @Test
    fun autoContextProfiles_decoupleFromCustomUserOffsetsAndRestoreCleanly() {
        val hp = sampleHeadphone()
        val custom = EqUiState(
            selectedHeadphone = hp,
            context = ListeningContext.CUSTOM
        ).withProBand(0, 9.0f).withProBand(2, -4.0f)

        val night = custom.copy(context = ListeningContext.NIGHT)
        assertTrue(night.isContextLocked)
        // Profile Ban dem tinh theo graph goc cua tai nghe, khong cong proOffsets (+9.0 dB) cua Tuy chinh
        val expectedNight = ContextProfileResolver.resolve5Bands(hp, ListeningContext.NIGHT)!!
        assertArrayEquals(expectedNight, night.effective5BandsDb(), 0.001f)
        assertArrayEquals(expectedNight, night.displayedProOffsets(), 0.001f)
        // Khi khoa, chinh tay khong duoc sua proOffsets goc
        val lockedEditAttempt = night.withProBand(0, -11.0f).withBasicBand(1, 10.0f)
        assertArrayEquals(custom.proOffsets, lockedEditAttempt.proOffsets, 0.001f)

        // Quay lai Tuy chinh phai tra lai nguyen ven cau hinh tay
        val backToCustom = lockedEditAttempt.copy(context = ListeningContext.CUSTOM)
        assertFalse(backToCustom.isContextLocked)
        assertArrayEquals(custom.proOffsets, backToCustom.displayedProOffsets(), 0.001f)
        assertArrayEquals(custom.basicOffsets, backToCustom.displayedBasicOffsets(), 0.001f)
    }

    @Test
    fun withSyncedProOffsets_switchesContextBackToCustom() {
        val locked = EqUiState(context = ListeningContext.FPS)
        val synced = locked.withSyncedProOffsets(floatArrayOf(2.0f, 1.0f, 0.0f, -1.0f, -2.0f))

        assertEquals(ListeningContext.CUSTOM, synced.context)
        assertFalse(synced.isContextLocked)
    }

    @Test
    fun withAutoNegativeEq_normalizesPositivePeakToZeroAndSyncsBasic() {
        val boosted = EqUiState(context = ListeningContext.CUSTOM, bassBoostPercent = 100)
            .withProBand(0, 6.0f)
            .withProBand(1, 4.0f)
            .withProBand(2, 1.0f)
            .withProBand(3, -1.0f)
            .withProBand(4, -3.0f)

        val normalized = boosted.withAutoNegativeEq()
        assertArrayEquals(floatArrayOf(0.0f, -2.0f, -5.0f, -7.0f, -9.0f), normalized.proOffsets, 0.001f)
        assertArrayEquals(floatArrayOf(-1.0f, -5.0f, -8.0f), normalized.basicOffsets, 0.001f)
        assertEquals(EqUiState.SAFE_BASS_BOOST_TARGET, normalized.bassBoostPercent)

        // Already <= 0 dB and safe Bass Boost -> unchanged
        assertArrayEquals(normalized.proOffsets, normalized.withAutoNegativeEq().proOffsets, 0.001f)
        assertEquals(EqUiState.SAFE_BASS_BOOST_TARGET, normalized.withAutoNegativeEq().bassBoostPercent)

        // Only Bass Boost 100% with flat <= 0 dB EQ -> still lowers Bass Boost
        val bassOnly = EqUiState(context = ListeningContext.CUSTOM, bassBoostPercent = 100)
            .withProBand(0, 0.0f)
            .withProBand(1, 0.0f)
            .withProBand(2, -1.0f)
        assertEquals(EqUiState.SAFE_BASS_BOOST_TARGET, bassOnly.withAutoNegativeEq().bassBoostPercent)

        // Locked context -> unchanged
        val locked = boosted.copy(context = ListeningContext.NIGHT)
        assertArrayEquals(boosted.proOffsets, locked.withAutoNegativeEq().proOffsets, 0.001f)
        assertEquals(100, locked.withAutoNegativeEq().bassBoostPercent)
    }

    @Test
    fun withSelectedHeadphone_loadsCurveDirectlyIntoCustomSlidersWithoutDoubleOffset() {
        val hp = sampleHeadphone()
        val expected = hp.to5BandGains()
        val loaded = EqUiState(context = ListeningContext.CUSTOM).withSelectedHeadphone(hp)

        assertArrayEquals(expected, loaded.proOffsets, 0.001f)
        assertArrayEquals(expected, loaded.displayedProOffsets(), 0.001f)
        assertArrayEquals(expected, loaded.effective5BandsDb(), 0.001f)
        assertArrayEquals(EqUiState.computeBasicFromPro(expected), loaded.basicOffsets, 0.001f)
    }

    @Test
    fun withSelectedHeadphone_disabledApplyCurvePreservesUserOffsets() {
        val hp = sampleHeadphone()
        val custom = EqUiState(context = ListeningContext.CUSTOM, hasUserEditedCustomEq = true)
            .withProBand(0, -6.0f)
        val switched = custom.withSelectedHeadphone(hp, applyCurveToCustom = false)

        assertEquals(hp.id, switched.selectedHeadphone?.id)
        assertArrayEquals(custom.proOffsets, switched.proOffsets, 0.001f)
        assertTrue(switched.hasUserEditedCustomEq)
    }
}
