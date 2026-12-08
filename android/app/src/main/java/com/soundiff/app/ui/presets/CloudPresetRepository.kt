package com.soundiff.app.ui.presets

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal data class CloudVaultSnapshot(val presets: List<SavedPreset>, val fromCache: Boolean)
internal class VaultNotFoundException : Exception()
internal class ShareNotFoundException : Exception()

internal class CloudPresetRepository private constructor(
    private val auth: FirebaseAuth,
    private val database: FirebaseFirestore
) {
    val uid: String? get() = auth.currentUser?.uid

    suspend fun signIn(): String =
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user!!.uid

    suspend fun openVault(code: String, create: Boolean): String {
        require(CloudCodes.isSync(code))
        val owner = checkNotNull(uid)
        return database.runTransaction { transaction ->
            val reference = database.collection("vaults").document(code)
            val snapshot = transaction.get(reference)
            if (!snapshot.exists()) {
                if (!create) throw VaultNotFoundException()
                transaction.set(reference, mapOf("ownerUid" to owner, "schemaVersion" to 1))
                owner
            } else {
                val existingOwner = checkNotNull(snapshot.getString("ownerUid"))
                if (create && existingOwner != owner) throw permissionDenied()
                existingOwner
            }
        }.await()
    }

    fun watch(code: String) = callbackFlow {
        val registration = database.collection("vaults").document(code).collection("presets")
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
        awaitClose { registration.remove() }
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

        fun create(context: Context): CloudPresetRepository? {
            val app = FirebaseApp.getApps(context).firstOrNull()
                ?: FirebaseApp.initializeApp(context) ?: return null
            return CloudPresetRepository(FirebaseAuth.getInstance(app), FirebaseFirestore.getInstance(app))
        }
    }
}
