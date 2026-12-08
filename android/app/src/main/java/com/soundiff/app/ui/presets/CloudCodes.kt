package com.soundiff.app.ui.presets

import java.security.SecureRandom
import java.util.Locale

internal object CloudCodes {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val random = SecureRandom()

    fun share(): String = randomCode(6)
    fun sync(): String = "SYNC-" + randomCode(16)
    fun normalize(code: String): String = code.trim().uppercase(Locale.ROOT)
    fun isShare(code: String): Boolean = code.matches(Regex("[A-Z0-9]{6}"))
    fun isSync(code: String): Boolean = code.matches(Regex("[A-Z0-9-]{8,40}"))

    private fun randomCode(length: Int): String =
        buildString { repeat(length) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }
}

internal data class CloudIdentity(val ownerUid: String, val vaultCode: String, val shareCode: String) {
    fun validate() {
        require(ownerUid.isNotBlank())
        require(CloudCodes.isSync(vaultCode) && CloudCodes.isShare(shareCode))
    }
}

/** Chỉ thay kho vừa nhận; không làm mất cấu hình máy hoặc các kho khác. */
internal fun replaceCloudVault(
    current: List<SavedPreset>, vaultCode: String, incoming: List<SavedPreset>
): List<SavedPreset> {
    require(incoming.all { it.cloud?.vaultCode == vaultCode })
    val incomingIds = incoming.map { it.id }.toSet()
    require(incomingIds.size == incoming.size)
    val other = current.filterNot { it.cloud?.vaultCode == vaultCode }
    require(other.none { it.id in incomingIds })
    return other + incoming
}
