package com.soundiff.app.ui.presets

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.soundiff.app.R
import com.soundiff.app.audio.EqStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.CancellationException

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

internal class PresetVaultViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PresetStore(application)
    private val cloud = CloudPresetRepository.create(application)
    private val localMutex = Mutex()
    private var watchJob: Job? = null
    private val mutableState = MutableStateFlow(VaultUiState())
    val state = mutableState.asStateFlow()
    private val noticesChannel = Channel<VaultNotice>(Channel.BUFFERED)
    val notices = noticesChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            try {
                val (presets, codes) = withContext(Dispatchers.IO) { store.load() to store.codes() }
                mutableState.update {
                    it.copy(presets = presets, loaded = true, syncCode = codes.active,
                        ownCode = codes.own, status = R.string.tab3_cloud_pending)
                }
                publishPresets()
                if (cloud != null) connect()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(status = R.string.tab3_load_failed) }
            }
        }
        viewModelScope.launch {
            EqStateHolder.state.collect { audio ->
                mutableState.update { current ->
                    val active = current.presets.firstOrNull { it.id == current.appliedId }
                    current.copy(headphoneName = audio.selectedHeadphone?.name,
                        appliedId = current.appliedId.takeIf { active?.settings?.matches(audio) == true })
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
        mutableState.update { it.copy(appliedId = preset.id) }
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
        mutableState.update { it.copy(expanded = it.expanded + result.folderKey) }
        if (result.cloud != null) noticesChannel.send(VaultNotice.Share(result.cloud.shareCode))
        else notice(R.string.tab3_saved)
    }

    fun delete(preset: SavedPreset) = operation {
        if (preset.cloud != null) {
            if (preset.cloud.ownerUid != state.value.uid || cloud == null) {
                notice(R.string.tab3_delete_forbidden)
                return@operation
            }
            cloud.delete(preset)
        }
        mutateRecords { current -> current.filterNot { it.id == preset.id } }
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
                mutateRecords { it + preset }
                mutableState.update { it.copy(expanded = it.expanded + preset.folderKey) }
                notice(R.string.tab3_imported)
            }
            CloudCodes.isSync(code) -> connect(code)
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
            val codes = withContext(Dispatchers.IO) { store.bindOwner(uid) }
            val connection = repository.customizeOwnCode(codes.own, code)
            // Chỉ đổi mã trên máy sau khi máy chủ xác nhận mã thuộc UID này.
            withContext(Dispatchers.IO) { store.setOwnCode(code) }
            activate(repository, code, code, uid, connection)
            notice(R.string.tab3_own_sync_saved)
        }
    }

    private fun connect(requested: String? = null, own: Boolean = false) = operation {
        val repository = cloud ?: run {
            notice(R.string.tab3_cloud_pending)
            return@operation
        }
        mutableState.update { it.copy(status = R.string.tab3_cloud_connecting) }
        val uid = repository.signIn()
        val codes = withContext(Dispatchers.IO) { store.bindOwner(uid) }
        val code = if (own) codes.own else requested ?: codes.active
        val isOwnCode = code == codes.own
        val connection = repository.openVault(code, create = isOwnCode)
        val actualCode = if (isOwnCode) connection.activeCode ?: code else code
        withContext(Dispatchers.IO) {
            if (isOwnCode && actualCode != codes.own) store.setOwnCode(actualCode)
            else store.setActiveCode(actualCode)
        }
        activate(repository, actualCode, if (isOwnCode) actualCode else codes.own, uid, connection)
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
            mutableState.update { current ->
                val selected = current.appliedId.takeIf { id -> next.any { it.id == id } }
                current.copy(presets = next, appliedId = selected)
            }
            publishPresets()
        }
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
