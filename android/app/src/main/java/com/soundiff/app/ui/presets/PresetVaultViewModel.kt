package com.soundiff.app.ui.presets

import android.app.Application
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import com.soundiff.app.data.HeadphoneRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

internal data class VaultUiState(
    val presets: List<SavedPreset> = emptyList(),
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val appliedId: String? = null,
    val expanded: Set<String> = emptySet(),
    val headphoneName: String? = null,
    val syncCode: String = "",
    val ownCode: String = "",
    val uid: String? = null,
    val vaultId: String? = null,
    val writable: Boolean = false,
    val status: Int = R.string.tab3_loading
)

internal sealed interface VaultNotice {
    data class Message(val resource: Int) : VaultNotice
    data class Share(val code: String) : VaultNotice
}

internal data class ResolvedVaultSession(
    val syncCode: String,
    val ownCode: String,
    val uid: String,
    val connection: CloudVaultConnection
) {
    val writable: Boolean get() = connection.ownerUid == uid
}

internal suspend fun resolveVaultConnection(
    uid: String,
    deviceCode: String,
    codes: VaultCodes,
    requested: String?,
    own: Boolean,
    openVault: suspend (code: String, create: Boolean) -> CloudVaultConnection,
    saveOwnCode: suspend (String) -> Unit,
    saveActiveCode: suspend (String) -> Unit
): ResolvedVaultSession {
    val code = if (own) codes.own else requested ?: codes.active
    val isOwnCode = code == codes.own
    val connection = try {
        try {
            openVault(code, isOwnCode)
        } catch (_: SyncCodeTakenException) {
            if (!isOwnCode) throw SyncCodeTakenException()
            // Nếu mã theo máy đã thuộc UID cũ trước khi xóa dữ liệu, vẫn đọc lại kho cùng mã SND-.
            openVault(code, false)
        }
    } catch (notFound: VaultNotFoundException) {
        if (isOwnCode && code != deviceCode) {
            openVault(deviceCode, false)
        } else {
            throw notFound
        }
    }
    val actualCode = if (isOwnCode) connection.activeCode ?: code else code
    if (isOwnCode && actualCode != codes.own) {
        saveOwnCode(actualCode)
    } else {
        saveActiveCode(actualCode)
    }
    return ResolvedVaultSession(
        syncCode = actualCode,
        ownCode = if (isOwnCode) actualCode else codes.own,
        uid = uid,
        connection = connection
    )
}

internal class PresetVaultViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PresetStore(application)
    private val cloud = CloudPresetRepository.create(application)
    private val localMutex = Mutex()
    private var watchJob: Job? = null
    private var silentConnectJob: Job? = null
    private val mutableState = MutableStateFlow(VaultUiState())
    val state = mutableState.asStateFlow()
    private val noticesChannel = Channel<VaultNotice>(Channel.BUFFERED)
    val notices = noticesChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            try {
                val (presets, codes, savedAppliedId) = withContext(Dispatchers.IO) {
                    val deviceCode = deviceSyncCode()
                    Triple(store.load(), store.codes(deviceCode), store.loadAppliedId())
                }
                val audioNow = EqStateHolder.state.value
                val savedApplied = savedAppliedId?.let { id -> presets.firstOrNull { it.id == id } }
                val activeHeadphoneId = audioNow.selectedHeadphone?.id
                    ?: withContext(Dispatchers.IO) {
                        HeadphoneRepository.getSavedHeadphoneId(getApplication())
                    }
                val shouldRestoreSaved = savedApplied != null &&
                    !audioNow.hasUserEditedCustomEq &&
                    (savedApplied.settings.headphone == null ||
                        activeHeadphoneId == null ||
                        savedApplied.settings.headphone.id == activeHeadphoneId)
                if (shouldRestoreSaved && savedApplied != null) {
                    EqStateHolder.update { savedApplied.settings.applyTo(it) }
                } else if (savedApplied != null &&
                    !audioNow.hasUserEditedCustomEq &&
                    savedApplied.settings.headphone != null &&
                    activeHeadphoneId != null &&
                    savedApplied.settings.headphone.id != activeHeadphoneId
                ) {
                    store.saveAppliedId(null)
                }
                val latestAudio = EqStateHolder.state.value
                val initialApplied = resolveAppliedId(presets, savedAppliedId, latestAudio)
                val initialFolder = initialApplied?.let { id ->
                    presets.firstOrNull { it.id == id }?.folderKey
                }
                mutableState.update {
                    it.copy(
                        presets = presets,
                        loaded = true,
                        appliedId = initialApplied,
                        expanded = if (initialFolder != null) it.expanded + initialFolder else it.expanded,
                        headphoneName = latestAudio.selectedHeadphone?.name,
                        syncCode = codes.active,
                        ownCode = codes.own,
                        status = if (cloud != null) R.string.tab3_cloud_connecting else R.string.tab3_cloud_local_ready
                    )
                }
                publishPresets()
                // Luôn hiển thị mã SND- theo máy và tự âm thầm kết nối nếu có mạng.
                if (cloud != null) {
                    connectSilently()
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(status = R.string.tab3_load_failed) }
            }
        }
        viewModelScope.launch {
            EqStateHolder.state.collect { audio ->
                var changedAppliedTo: String? = null
                var appliedDidChange = false
                mutableState.update { current ->
                    val nextApplied = if (!current.loaded) {
                        current.appliedId
                    } else {
                        resolveAppliedId(current.presets, current.appliedId, audio)
                    }
                    if (current.loaded && nextApplied != current.appliedId) {
                        appliedDidChange = true
                        changedAppliedTo = nextApplied
                    }
                    current.copy(
                        headphoneName = audio.selectedHeadphone?.name,
                        appliedId = nextApplied
                    )
                }
                if (appliedDidChange) {
                    store.saveAppliedId(changedAppliedTo)
                }
            }
        }
    }

    fun toggleFolder(key: String) {
        mutableState.update { it.copy(expanded =
            if (key in it.expanded) it.expanded - key else it.expanded + key) }
    }

    fun apply(preset: SavedPreset) {
        if (state.value.busy) return
        store.saveAppliedId(preset.id)
        mutableState.update {
            it.copy(appliedId = preset.id, expanded = it.expanded + preset.folderKey)
        }
        EqStateHolder.update { preset.settings.applyTo(it) }
        notice(R.string.tab3_applied)
    }

    fun save(name: String, online: Boolean) = operation {
        val preset = try {
            SavedPreset.capture(name, EqStateHolder.state.value)
        } catch (error: IllegalArgumentException) {
            notice(R.string.tab3_invalid_settings)
            return@operation
        }
        val result = if (online) {
            if (!state.value.writable || cloud == null) {
                notice(R.string.tab3_cloud_read_only)
                return@operation
            }
            cloud.save(checkNotNull(state.value.vaultId), preset)
        } else preset
        mutateRecords { current -> current.filterNot { it.id == result.id } + result }
        store.saveAppliedId(result.id)
        mutableState.update {
            it.copy(appliedId = result.id, expanded = it.expanded + result.folderKey)
        }
        if (result.cloud != null) noticesChannel.send(VaultNotice.Share(result.cloud.shareCode))
        else notice(R.string.tab3_saved)
    }

    fun delete(preset: SavedPreset) = operation {
        if (preset.cloud != null) {
            val ownsVault = state.value.writable && preset.cloud.vaultCode == state.value.vaultId
            if ((preset.cloud.ownerUid != state.value.uid && !ownsVault) || cloud == null) {
                notice(R.string.tab3_delete_forbidden)
                return@operation
            }
            cloud.delete(preset)
        }
        mutateRecords { current -> current.filterNot { it.id == preset.id } }
        val cleared = state.value.appliedId == preset.id
        if (cleared) store.saveAppliedId(null)
        mutableState.update { it.copy(appliedId = it.appliedId.takeUnless { id -> id == preset.id }) }
        notice(R.string.tab3_deleted)
    }

    fun downloadOrConnect(input: String) {
        val code = CloudCodes.normalize(input)
        when {
            CloudCodes.isShare(code) -> operation {
                val repository = cloud ?: run {
                    notice(R.string.tab3_cloud_pending)
                    return@operation
                }
                repository.signIn()
                val preset = repository.downloadShare(code)
                var addedFolders = emptySet<String>()
                mutateRecords { current ->
                    val (merged, added) = mergeImportedPresets(current, listOf(preset))
                    addedFolders = added.mapTo(HashSet()) { it.folderKey }
                    merged
                }
                mutableState.update { it.copy(expanded = it.expanded + addedFolders + preset.folderKey) }
                notice(R.string.tab3_imported)
            }
            CloudCodes.isSync(code) -> operation {
                val repository = cloud ?: run {
                    notice(R.string.tab3_cloud_pending)
                    return@operation
                }
                repository.signIn()
                val imported = repository.downloadVaultPresets(code)
                if (imported.isEmpty()) {
                    notice(R.string.tab3_vault_empty)
                    return@operation
                }
                var addedFolders = emptySet<String>()
                mutateRecords { current ->
                    val (merged, added) = mergeImportedPresets(current, imported)
                    addedFolders = added.mapTo(HashSet()) { it.folderKey }
                    merged
                }
                mutableState.update { it.copy(expanded = it.expanded + addedFolders) }
                notice(R.string.tab3_vault_imported)
            }
            else -> notice(R.string.tab3_invalid_code)
        }
    }

    fun useOwnVault() = connect(own = true)

    fun customizeOwnSyncCode(input: String) {
        val code = CloudCodes.normalize(input)
        if (!CloudCodes.isSync(code)) {
            notice(R.string.tab3_invalid_sync_code)
            return
        }
        operation {
            val repository = cloud ?: run {
                notice(R.string.tab3_cloud_pending)
                return@operation
            }
            val uid = repository.signIn()
            val (defaultCode, secretHash) = withContext(Dispatchers.IO) {
                val androidId = readAndroidId()
                CloudCodes.forDevice(androidId) to CloudCodes.deviceSecret(androidId)?.let(CloudCodes::sha256Hex)
            }
            val codes = withContext(Dispatchers.IO) { store.bindOwner(uid, defaultCode) }
            val connection = repository.customizeOwnCode(codes.own, code, secretHash)
            // Chỉ đổi mã trên máy sau khi máy chủ xác nhận mã thuộc UID này.
            withContext(Dispatchers.IO) { store.setOwnCode(code) }
            activate(repository, code, code, uid, connection)
            notice(R.string.tab3_own_sync_saved)
        }
    }

    private fun readAndroidId(): String? = runCatching {
        Settings.Secure.getString(
            getApplication<Application>().contentResolver,
            Settings.Secure.ANDROID_ID
        )
    }.getOrNull()

    private fun deviceSyncCode(): String = CloudCodes.forDevice(readAndroidId())

    private fun deviceSecret(): String? = CloudCodes.deviceSecret(readAndroidId())

    private fun connectSilently() {
        val repository = cloud ?: return
        silentConnectJob?.cancel()
        silentConnectJob = viewModelScope.launch {
            try {
                withTimeout(15_000L) {
                    connectInternal(repository, requested = null, own = false)
                }
            } catch (_: TimeoutCancellationException) {
                Log.w("PresetVault", "Silent connect timed out")
                mutableState.update { it.copy(status = R.string.tab3_network_error) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Log.w("PresetVault", "Silent connect skipped/failed", error)
                val statusRes = when {
                    error is VaultNotFoundException -> R.string.tab3_cloud_local_ready
                    else -> errorMessage(error)
                }
                mutableState.update { it.copy(status = statusRes) }
            }
        }
    }

    private fun connect(requested: String? = null, own: Boolean = false) = operation {
        val repository = cloud ?: run {
            notice(R.string.tab3_cloud_pending)
            return@operation
        }
        mutableState.update { it.copy(status = R.string.tab3_cloud_connecting) }
        connectInternal(repository, requested = requested, own = own)
    }

    private suspend fun connectInternal(
        repository: CloudPresetRepository,
        requested: String?,
        own: Boolean
    ) {
        val uid = repository.signIn()
        val (defaultCode, secret) = withContext(Dispatchers.IO) {
            val androidId = readAndroidId()
            CloudCodes.forDevice(androidId) to CloudCodes.deviceSecret(androidId)
        }
        val codes = withContext(Dispatchers.IO) { store.bindOwner(uid, defaultCode) }
        val session = resolveVaultConnection(
            uid = uid,
            deviceCode = defaultCode,
            codes = codes,
            requested = requested,
            own = own,
            openVault = { targetCode, shouldCreate ->
                repository.openVault(
                    code = targetCode,
                    create = shouldCreate,
                    deviceSecret = if (shouldCreate) secret else null,
                    expectedDeviceVaultId = if (shouldCreate) defaultCode else null
                )
            },
            saveOwnCode = { newOwn ->
                withContext(Dispatchers.IO) { store.setOwnCode(newOwn) }
            },
            saveActiveCode = { newActive ->
                withContext(Dispatchers.IO) { store.setActiveCode(newActive) }
            }
        )
        activate(repository, session.syncCode, session.ownCode, session.uid, session.connection)
    }

    private fun activate(
        repository: CloudPresetRepository, code: String, ownCode: String,
        uid: String, connection: CloudVaultConnection
    ) {
        val ownerUid = connection.ownerUid
        mutableState.update {
            it.copy(uid = uid, ownCode = ownCode, syncCode = code, vaultId = connection.vaultId,
                writable = ownerUid == uid,
                status = if (ownerUid == uid) R.string.tab3_cloud_connected else R.string.tab3_cloud_read_only)
        }
        publishPresets()
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            repository.watch(connection.vaultId).catch { error ->
                Log.w("PresetVault", "Cloud listener failed", error)
                val revoked = connection.ownerUid != uid &&
                    (error is VaultNotFoundException ||
                        (error is FirebaseFirestoreException &&
                            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED))
                if (revoked) {
                    try {
                        // Thu hồi cache của kho chỉ đọc; không xóa các bản Share Code đã tải độc lập.
                        mutateRecords { list -> list.filterNot { it.cloud?.vaultCode == connection.vaultId } }
                    } catch (localError: Exception) {
                        if (localError is CancellationException) throw localError
                        Log.w("PresetVault", "Cannot clear revoked vault cache", localError)
                    }
                }
                mutableState.update { it.copy(writable = false, status =
                    if (revoked) R.string.tab3_sync_revoked else errorMessage(error)) }
            }.collect { snapshot ->
                if (snapshot.fromCache) {
                    mutableState.update { it.copy(status = R.string.tab3_cloud_cached) }
                } else {
                    try {
                        mutateRecords { replaceCloudVault(it, connection.vaultId, snapshot.presets) }
                        mutableState.update { it.copy(status = if (ownerUid == uid)
                            R.string.tab3_cloud_connected else R.string.tab3_cloud_read_only) }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        mutableState.update { it.copy(status = R.string.tab3_cloud_data_error) }
                    }
                }
            }
        }
    }

    private fun operation(block: suspend () -> Unit) {
        if (!state.value.loaded || state.value.busy) return
        silentConnectJob?.cancel()
        // Đặt cờ trước khi launch để không nhận hai lần bấm liên tiếp.
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Log.w("PresetVault", "Preset operation failed", error)
                val message = errorMessage(error)
                mutableState.update { it.copy(status = message) }
                noticesChannel.send(VaultNotice.Message(message))
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun mutateRecords(transform: (List<SavedPreset>) -> List<SavedPreset>) {
        localMutex.withLock {
            val next = transform(state.value.presets)
            withContext(Dispatchers.IO) { store.save(next) }
            val audio = EqStateHolder.state.value
            mutableState.update { current ->
                val selected = resolveAppliedId(next, current.appliedId, audio)
                current.copy(presets = next, appliedId = selected)
            }
            publishPresets()
        }
    }

    private fun resolveAppliedId(
        presets: List<SavedPreset>,
        preferredId: String?,
        audio: com.soundiff.app.audio.EqUiState
    ): String? {
        val preferred = preferredId?.let { id -> presets.firstOrNull { it.id == id } }
        if (preferred != null && preferred.settings.matches(audio)) {
            return preferred.id
        }
        return presets.firstOrNull { it.settings.matches(audio) }?.id
    }

    private fun publishPresets() {
        val current = state.value
        val defaultName = getApplication<Application>().getString(R.string.tab3_default_headphone)
        EqStateHolder.update { it.copy(
            presets = current.presets.map { preset -> preset.toEqPreset(defaultName) },
            syncCode = current.syncCode
        ) }
    }

    private fun notice(resource: Int) {
        noticesChannel.trySend(VaultNotice.Message(resource))
    }

    private fun errorMessage(error: Throwable): Int {
        val causes = generateSequence(error) { it.cause }.take(8).toList()
        return when {
            causes.any { it is SyncCodeTakenException } ->
                R.string.tab3_own_sync_taken
            causes.any { it is VaultNotFoundException || it is ShareNotFoundException } ->
                R.string.tab3_code_not_found
            causes.any { it is FirebaseAuthException && it.errorCode == "ERROR_OPERATION_NOT_ALLOWED" } ->
                R.string.tab3_auth_disabled
            causes.any { it is FirebaseNetworkException ||
                (it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.UNAVAILABLE) } ->
                R.string.tab3_network_error
            causes.any { it is FirebaseFirestoreException &&
                it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED } ->
                R.string.tab3_permission_error
            else -> R.string.tab3_cloud_error
        }
    }

}
