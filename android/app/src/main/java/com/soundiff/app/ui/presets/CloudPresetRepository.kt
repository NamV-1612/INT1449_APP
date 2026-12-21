package com.soundiff.app.ui.presets

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal data class CloudVaultSnapshot(val presets: List<SavedPreset>, val fromCache: Boolean)
internal class VaultNotFoundException : Exception()
internal class ShareNotFoundException : Exception()
internal class SyncCodeTakenException : Exception()
internal data class CloudVaultConnection(
    val ownerUid: String, val vaultId: String, val activeCode: String? = null
)

internal class CloudPresetRepository private constructor(
    private val auth: FirebaseAuth,
    private val database: FirebaseFirestore
) {
    val uid: String? get() = auth.currentUser?.uid

    suspend fun signIn(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user!!.uid

    suspend fun openVault(code: String, create: Boolean): CloudVaultConnection {
        require(CloudCodes.isSync(code))
        val owner = checkNotNull(uid)
        try {
            val aliasRef = database.collection("syncCodes").document(code)
            val alias = aliasRef.get(Source.SERVER).await()
            if (alias.exists()) {
                val target = aliasConnection(alias)
                if (create && target.ownerUid != owner) throw SyncCodeTakenException()
                if (target.ownerUid != owner) {
                    // Chỉ cấp đọc khi mã nhập vẫn là mã đang hoạt động của kho.
                    database.collection("vaults").document(target.vaultId)
                        .collection("readers").document(owner)
                        .set(mapOf("syncCode" to code)).await()
                }
                val root = database.collection("vaults").document(target.vaultId)
                    .get(Source.SERVER).await()
                val connection = readConnection(root, code, recoverOwnCode = create)
                require(connection.ownerUid == target.ownerUid)
                return connection
            }
            if (!create) {
                val root = database.collection("vaults").document(code).get(Source.SERVER).await()
                return readConnection(root, code)
            }
            return database.runTransaction { transaction ->
                val latestAlias = transaction.get(aliasRef)
                if (latestAlias.exists()) {
                    val target = aliasConnection(latestAlias)
                    if (target.ownerUid != owner) throw SyncCodeTakenException()
                    val root = transaction.get(database.collection("vaults").document(target.vaultId))
                    val connection = readConnection(root, code, recoverOwnCode = create)
                    require(connection.ownerUid == owner)
                    return@runTransaction connection
                }
                val reference = database.collection("vaults").document(code)
                val snapshot = transaction.get(reference)
                if (snapshot.exists()) {
                    val connection = readConnection(snapshot, code, recoverOwnCode = true)
                    if (connection.ownerUid != owner) throw SyncCodeTakenException()
                    connection
                } else {
                    transaction.set(reference, mapOf("ownerUid" to owner, "schemaVersion" to 1))
                    CloudVaultConnection(owner, code)
                }
            }.await()
        } catch (error: FirebaseFirestoreException) {
            // Mã cũ không được dùng để xin lại quyền đọc hoặc dò mã mới của kho.
            if (!create && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                throw VaultNotFoundException()
            }
            throw error
        }
    }

    /**
     * Đặt tên truy cập mới trên cùng kho, thu hồi mã cũ ở server.
     * Không chép/xóa preset hoặc thay đổi Share Code.
     */
    suspend fun customizeOwnCode(currentCode: String, requestedCode: String): CloudVaultConnection {
        require(CloudCodes.isSync(currentCode) && CloudCodes.isSync(requestedCode))
        val owner = checkNotNull(uid)
        return database.runTransaction { transaction ->
            val aliases = database.collection("syncCodes")
            val requestedAlias = transaction.get(aliases.document(requestedCode))
            val requestedRoot = if (requestedAlias.exists()) {
                val target = aliasConnection(requestedAlias)
                if (target.ownerUid != owner) throw SyncCodeTakenException()
                transaction.get(database.collection("vaults").document(target.vaultId))
            } else {
                try {
                    transaction.get(database.collection("vaults").document(requestedCode))
                } catch (error: FirebaseFirestoreException) {
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        throw SyncCodeTakenException()
                    }
                    throw error
                }
            }
            val requested = if (requestedRoot.exists()) readConnection(requestedRoot) else null
            if (requested != null && requested.ownerUid != owner) throw SyncCodeTakenException()

            val currentAlias = transaction.get(aliases.document(currentCode))
            val currentRoot = runCatching {
                if (currentAlias.exists()) {
                    val target = aliasConnection(currentAlias)
                    if (target.ownerUid != owner) null
                    else transaction.get(database.collection("vaults").document(target.vaultId))
                } else {
                    transaction.get(database.collection("vaults").document(currentCode))
                }
            }.getOrNull()
            val rawCurrent = if (currentRoot != null && currentRoot.exists()) {
                runCatching { readConnection(currentRoot) }.getOrNull()
            } else {
                null
            }
            val current = rawCurrent?.takeIf { it.ownerUid == owner }
            val target = requested ?: current ?: CloudVaultConnection(owner, requestedCode)
            val targetReference = database.collection("vaults").document(target.vaultId)
            val newAliases = linkedMapOf<String, String>()
            if (!requestedAlias.exists()) newAliases[requestedCode] = target.vaultId
            if (current != null && !currentAlias.exists()) newAliases[currentCode] = current.vaultId

            // Tất cả lượt đọc đều hoàn tất trước khi ghi trong transaction.
            for ((name, vaultId) in newAliases) {
                transaction.set(aliases.document(name), mapOf("ownerUid" to owner, "vaultId" to vaultId))
            }
            if (requested == null && current == null) {
                transaction.set(targetReference, mapOf(
                    "ownerUid" to owner, "schemaVersion" to 1, "activeSyncCode" to requestedCode
                ))
            } else {
                transaction.update(targetReference, "activeSyncCode", requestedCode)
            }
            if (current != null && current.vaultId != target.vaultId) {
                // Nhận lại một kho khác cùng UID: mã của kho riêng trước đó cũng hết hiệu lực.
                transaction.update(database.collection("vaults").document(current.vaultId),
                    mapOf<String, Any?>("activeSyncCode" to null))
            }
            target.copy(activeCode = requestedCode)
        }.await()
    }

    private fun aliasConnection(alias: DocumentSnapshot): CloudVaultConnection {
        val vaultId = checkNotNull(alias.getString("vaultId"))
        require(CloudCodes.isSync(vaultId))
        return CloudVaultConnection(checkNotNull(alias.getString("ownerUid")), vaultId)
    }

    private fun readConnection(
        snapshot: DocumentSnapshot, expectedCode: String? = null, recoverOwnCode: Boolean = false
    ): CloudVaultConnection {
        if (!snapshot.exists()) throw VaultNotFoundException()
        val ownerUid = checkNotNull(snapshot.getString("ownerUid"))
        val activeCode = snapshot.getString("activeSyncCode")
        if (expectedCode != null && snapshot.contains("activeSyncCode") && activeCode != expectedCode) {
            // App bị đóng sau commit cloud nhưng trước khi ghi preferences: chủ kho lấy lại mã hiện hành.
            val canRecover = recoverOwnCode && ownerUid == uid && activeCode != null && CloudCodes.isSync(activeCode)
            if (!canRecover) throw VaultNotFoundException()
        }
        return CloudVaultConnection(ownerUid, snapshot.id, activeCode)
    }

    fun watch(code: String) = callbackFlow {
        val root = database.collection("vaults").document(code)
        // Theo dõi cả metadata kho để nhận thu hồi mã ngay, không chờ preset thay đổi.
        val rootRegistration = root.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
            } else if (snapshot != null && !snapshot.exists() && !snapshot.metadata.isFromCache) {
                close(VaultNotFoundException())
            }
        }
        val registration = root.collection("presets")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                } else if (snapshot != null) {
                    try {
                        val presets = snapshot.documents.map { readPreset(it, code) }
                        trySend(CloudVaultSnapshot(presets, snapshot.metadata.isFromCache))
                    } catch (exception: Exception) {
                        // Không thay kho máy bằng một danh sách thiếu do tài liệu cloud lỗi.
                        close(exception)
                    }
                }
            }
        awaitClose {
            rootRegistration.remove()
            registration.remove()
        }
    }

    suspend fun save(code: String, preset: SavedPreset): SavedPreset {
        val owner = checkNotNull(uid)
        require(preset.cloud == null)
        preset.validate()
        val payload = PresetCodec.encode(listOf(preset))
        require(payload.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES)
        return database.runTransaction { transaction ->
            val vault = database.collection("vaults").document(code)
            if (transaction.get(vault).getString("ownerUid") != owner) throw permissionDenied()
            val target = vault.collection("presets").document(preset.id)
            check(!transaction.get(target).exists()) { "Preset already exists" }

            // Đọc và giữ chỗ mã trong cùng transaction, tránh ghi đè khi mã ngẫu nhiên trùng.
            var chosen: String? = null
            for (attempt in 0 until 8) {
                val candidate = CloudCodes.share()
                if (!transaction.get(database.collection("shares").document(candidate)).exists()) {
                    chosen = candidate
                    break
                }
            }
            val shareCode = checkNotNull(chosen) { "Share code collision; retry" }
            val data = mapOf("ownerUid" to owner, "shareCode" to shareCode, "payload" to payload)
            transaction.set(target, data)
            // Bản chia sẻ không chứa Sync Code, chỉ cho tải đúng một preset.
            transaction.set(database.collection("shares").document(shareCode), data)
            preset.copy(cloud = CloudIdentity(owner, code, shareCode))
        }.await()
    }

    suspend fun downloadShare(code: String): SavedPreset {
        require(CloudCodes.isShare(code))
        val document = database.collection("shares").document(code)
            .get(com.google.firebase.firestore.Source.SERVER).await()
        if (!document.exists()) throw ShareNotFoundException()
        require(document.getString("shareCode") == code)
        // Mã chia sẻ tải thành bản máy độc lập, không trao quyền sửa/xóa dữ liệu của người gửi.
        val source = decodePayload(document)
        return source.copy(
            id = java.util.UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(), cloud = null
        )
    }

    suspend fun downloadVaultPresets(code: String): List<SavedPreset> {
        require(CloudCodes.isSync(code))
        val connection = openVault(code, create = false)
        val snapshot = database.collection("vaults").document(connection.vaultId)
            .collection("presets")
            .get(Source.SERVER)
            .await()
        val now = System.currentTimeMillis()
        return snapshot.documents.mapIndexed { idx, doc ->
            val source = decodePayload(doc)
            source.copy(
                id = java.util.UUID.randomUUID().toString(),
                createdAt = now + idx,
                cloud = null
            )
        }
    }

    suspend fun delete(preset: SavedPreset) {
        val identity = checkNotNull(preset.cloud)
        val owner = checkNotNull(uid)
        if (identity.ownerUid != owner) throw permissionDenied()
        database.runTransaction { transaction ->
            val vault = database.collection("vaults").document(identity.vaultCode)
            if (transaction.get(vault).getString("ownerUid") != owner) throw permissionDenied()
            val target = vault.collection("presets").document(preset.id)
            val shared = database.collection("shares").document(identity.shareCode)
            val targetData = transaction.get(target)
            val sharedData = transaction.get(shared)
            if (targetData.exists() && (targetData.getString("ownerUid") != owner ||
                    targetData.getString("shareCode") != identity.shareCode)) throw permissionDenied()
            if (sharedData.exists() && sharedData.getString("ownerUid") != owner) throw permissionDenied()
            if (targetData.exists()) transaction.delete(target)
            if (sharedData.exists()) transaction.delete(shared)
        }.await()
    }

    private fun readPreset(document: DocumentSnapshot, code: String): SavedPreset {
        val identity = CloudIdentity(
            checkNotNull(document.getString("ownerUid")), code,
            checkNotNull(document.getString("shareCode"))
        )
        identity.validate()
        val preset = decodePayload(document)
        require(preset.id == document.id)
        return preset.copy(cloud = identity).also { it.validate() }
    }

    private fun decodePayload(document: DocumentSnapshot): SavedPreset {
        val payload = checkNotNull(document.getString("payload"))
        require(payload.toByteArray(Charsets.UTF_8).size <= MAX_PAYLOAD_BYTES)
        val preset = PresetCodec.decode(payload).single()
        require(preset.cloud == null)
        return preset
    }

    private fun permissionDenied() = FirebaseFirestoreException(
        "Only the vault owner can write", FirebaseFirestoreException.Code.PERMISSION_DENIED
    )

    companion object {
        private const val MAX_PAYLOAD_BYTES = 32000

        fun create(context: Context): CloudPresetRepository? = runCatching {
            val app = FirebaseApp.getApps(context).firstOrNull()
                ?: FirebaseApp.initializeApp(context) ?: return null
            CloudPresetRepository(FirebaseAuth.getInstance(app), FirebaseFirestore.getInstance(app))
        }.getOrNull()
    }
}
