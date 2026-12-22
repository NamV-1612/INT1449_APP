package com.soundiff.app.ui.presets

import com.soundiff.app.audio.EqUiState
import kotlinx.coroutines.runBlocking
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

        val secretA = CloudCodes.deviceSecret("9774d56d682e549c")
        val secretB = CloudCodes.deviceSecret("9774d56d682e549c")
        val secretOther = CloudCodes.deviceSecret("1111111111111111")
        assertNotNull(secretA)
        assertEquals(secretA, secretB)
        assertNotEquals(secretA, secretOther)
        assertEquals(64, secretA!!.length)
        assertNull(CloudCodes.deviceSecret(null))
        assertNull(CloudCodes.deviceSecret("   "))
        assertNotEquals(devA, secretA)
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

    @Test fun reinstallWithCustomCodeRecoversActiveCodeReadOnlyViaDeviceVault() = runBlocking {
        val deviceCode = CloudCodes.forDevice("9774d56d682e549c")
        assertTrue(CloudCodes.isDevice(deviceCode))

        val oldUid = "uid-before-clear-data"
        val newUid = "uid-after-clear-data"
        val customCode = "NAM-1612"

        val aliases = mapOf(
            deviceCode to CloudVaultConnection(oldUid, deviceCode),
            customCode to CloudVaultConnection(oldUid, deviceCode)
        )
        val vaults = mapOf(
            deviceCode to VaultLookupRecord(
                ownerUid = oldUid,
                vaultId = deviceCode,
                hasActiveSyncCode = true,
                activeSyncCode = customCode
            )
        )
        val registeredReaders = mutableMapOf<String, String>()
        suspend fun simulatedOpenVault(
            code: String,
            uid: String,
            create: Boolean,
            allowDeviceRecovery: Boolean = CloudCodes.isDevice(code)
        ): CloudVaultConnection = resolveOpenVault(
            code = code,
            owner = uid,
            create = create,
            allowDeviceRecovery = allowDeviceRecovery,
            findAlias = { aliases[it] },
            fetchVault = { vaults[it] },
            registerReader = { vaultId, grantCode ->
                val active = vaults[vaultId]?.activeSyncCode
                if (active != grantCode) throw VaultNotFoundException()
                registeredReaders[uid] = grantCode
            },
            createOrOpenDirect = { error("Should not create new vault when alias already exists") }
        )

        // Sau Clear Data / Reinstall: SharedPreferences trống -> tính lại deviceCode = SND-XXXXXXXX.
        var savedOwn = deviceCode
        var savedActive = deviceCode
        val session = resolveVaultConnection(
            uid = newUid,
            deviceCode = deviceCode,
            codes = VaultCodes(own = savedOwn, active = savedActive),
            requested = null,
            own = false,
            openVault = { targetCode, shouldCreate ->
                simulatedOpenVault(targetCode, newUid, create = shouldCreate)
            },
            saveOwnCode = { newOwn ->
                savedOwn = newOwn
                savedActive = newOwn
            },
            saveActiveCode = { newActive ->
                savedActive = newActive
            }
        )

        // Khôi phục thành công NAM-1612, watch đúng vaultId gốc SND-XXXXXXXX và giữ chế độ chỉ đọc.
        assertEquals(customCode, session.syncCode)
        assertEquals(customCode, session.ownCode)
        assertEquals(customCode, savedOwn)
        assertEquals(customCode, savedActive)
        assertEquals(deviceCode, session.connection.vaultId)
        assertEquals(oldUid, session.connection.ownerUid)
        assertFalse(session.writable)
        assertEquals(customCode, registeredReaders[newUid])

        // Nếu người khác nhập tay mã cũ SND-XXXXXXXX ở mục Tải về (allowDeviceRecovery = false), vẫn bị chặn.
        val manualLookupFailure = runCatching {
            simulatedOpenVault(deviceCode, newUid, create = false, allowDeviceRecovery = false)
        }
        assertTrue(manualLookupFailure.exceptionOrNull() is VaultNotFoundException)
    }

    @Test fun recoveredDeviceFallsBackToDeviceCodeWhenCustomCodeRotatesAgain() = runBlocking {
        val deviceCode = CloudCodes.forDevice("9774d56d682e549c")
        val oldUid = "uid-before-clear-data"
        val newUid = "uid-after-clear-data"
        val latestCode = "NAM-2027"

        val aliases = mapOf(
            deviceCode to CloudVaultConnection(oldUid, deviceCode),
            "NAM-1612" to CloudVaultConnection(oldUid, deviceCode),
            latestCode to CloudVaultConnection(oldUid, deviceCode)
        )
        val vaults = mapOf(
            deviceCode to VaultLookupRecord(
                ownerUid = oldUid,
                vaultId = deviceCode,
                hasActiveSyncCode = true,
                activeSyncCode = latestCode
            )
        )
        var savedOwn = "NAM-1612"
        var savedActive = "NAM-1612"

        val session = resolveVaultConnection(
            uid = newUid,
            deviceCode = deviceCode,
            codes = VaultCodes(own = savedOwn, active = savedActive),
            requested = null,
            own = true,
            openVault = { targetCode, shouldCreate ->
                resolveOpenVault(
                    code = targetCode,
                    owner = newUid,
                    create = shouldCreate,
                    allowDeviceRecovery = CloudCodes.isDevice(targetCode),
                    findAlias = { aliases[it] },
                    fetchVault = { vaults[it] },
                    registerReader = { vaultId, grantCode ->
                        if (vaults[vaultId]?.activeSyncCode != grantCode) throw VaultNotFoundException()
                    },
                    createOrOpenDirect = { error("Should not recreate") }
                )
            },
            saveOwnCode = { newOwn ->
                savedOwn = newOwn
                savedActive = newOwn
            },
            saveActiveCode = { newActive ->
                savedActive = newActive
            }
        )

        assertEquals(latestCode, session.syncCode)
        assertEquals(latestCode, session.ownCode)
        assertEquals(latestCode, savedOwn)
        assertEquals(deviceCode, session.connection.vaultId)
        assertFalse(session.writable)
    }

    @Test fun reinstallWithMatchingDeviceSecretReclaimsWriteOwnershipAndPreservesCustomCode() = runBlocking {
        val androidId = "9774d56d682e549c"
        val deviceCode = CloudCodes.forDevice(androidId)
        val deviceSecret = CloudCodes.deviceSecret(androidId)!!
        val deviceSecretHash = CloudCodes.sha256Hex(deviceSecret)
        val wrongSecret = CloudCodes.deviceSecret("different-device-id")!!

        val oldUid = "uid-before-clear-data"
        val newUid = "uid-after-clear-data"
        val attackerUid = "uid-other-device"
        val customCode = "NAM-1612"

        val aliases = mapOf(
            deviceCode to CloudVaultConnection(oldUid, deviceCode),
            customCode to CloudVaultConnection(oldUid, deviceCode)
        )
        val vaults = mutableMapOf(
            deviceCode to VaultLookupRecord(
                ownerUid = oldUid,
                vaultId = deviceCode,
                hasActiveSyncCode = true,
                activeSyncCode = customCode,
                deviceSecretHash = deviceSecretHash
            )
        )

        suspend fun openSimulated(
            code: String,
            uid: String,
            create: Boolean,
            secret: String?
        ): CloudVaultConnection = resolveOpenVault(
            code = code,
            owner = uid,
            create = create,
            allowDeviceRecovery = CloudCodes.isDevice(code),
            deviceSecret = secret,
            expectedDeviceVaultId = deviceCode,
            findAlias = { aliases[it] },
            fetchVault = { vaults[it] },
            registerReader = { vaultId, grantCode ->
                if (vaults[vaultId]?.activeSyncCode != grantCode) throw VaultNotFoundException()
            },
            claimDeviceVault = { vaultId, candidateSecret ->
                val current = vaults[vaultId] ?: return@resolveOpenVault null
                if (CloudCodes.sha256Hex(candidateSecret) == current.deviceSecretHash) {
                    vaults[vaultId] = current.copy(ownerUid = uid)
                    CloudVaultConnection(uid, vaultId, current.activeSyncCode)
                } else {
                    null
                }
            },
            createOrOpenDirect = { error("Vault already exists") }
        )

        // Thiết bị khác dùng wrongSecret không thể chiếm quyền chủ kho.
        val attackerSession = resolveVaultConnection(
            uid = attackerUid,
            deviceCode = deviceCode,
            codes = VaultCodes(own = deviceCode, active = deviceCode),
            requested = null,
            own = false,
            openVault = { targetCode, shouldCreate ->
                openSimulated(targetCode, attackerUid, shouldCreate, if (shouldCreate) wrongSecret else null)
            },
            saveOwnCode = {},
            saveActiveCode = {}
        )
        assertFalse(attackerSession.writable)
        assertEquals(oldUid, vaults[deviceCode]?.ownerUid)

        // Chính thiết bị cũ cài lại với UID mới + đúng deviceSecret -> nhận lại quyền chủ (writable = true).
        var savedOwn = deviceCode
        var savedActive = deviceCode
        val ownerSession = resolveVaultConnection(
            uid = newUid,
            deviceCode = deviceCode,
            codes = VaultCodes(own = savedOwn, active = savedActive),
            requested = null,
            own = false,
            openVault = { targetCode, shouldCreate ->
                openSimulated(targetCode, newUid, shouldCreate, if (shouldCreate) deviceSecret else null)
            },
            saveOwnCode = { newOwn ->
                savedOwn = newOwn
                savedActive = newOwn
            },
            saveActiveCode = { newActive ->
                savedActive = newActive
            }
        )

        assertTrue(ownerSession.writable)
        assertEquals(newUid, ownerSession.connection.ownerUid)
        assertEquals(newUid, vaults[deviceCode]?.ownerUid)
        assertEquals(customCode, ownerSession.syncCode)
        assertEquals(customCode, ownerSession.ownCode)
        assertEquals(customCode, savedOwn)
        assertEquals(deviceCode, ownerSession.connection.vaultId)
    }
}
