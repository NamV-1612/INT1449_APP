package com.soundiff.app.ui.presets

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

internal object CloudCodes {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val random = SecureRandom()

    fun share(): String = randomCode(6)
    fun sync(): String = "SND-" + randomCode(8)

    /** Tạo mã đồng bộ duy nhất và cố định theo ID thiết bị (fallback sang SND- ngẫu nhiên nếu máy không có ID). */
    fun forDevice(androidId: String?): String {
        val clean = androidId?.trim().orEmpty()
        if (clean.isEmpty()) return sync()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("soundiff-device-v1:$clean".toByteArray(Charsets.UTF_8))
        val hex = buildString {
            for (i in 0 until 4) {
                append(String.format(Locale.US, "%02X", digest[i].toInt() and 0xFF))
            }
        }
        return "SND-$hex"
    }

    /** Bí mật nội bộ theo thiết bị (không hiển thị lên UI) để xác minh quyền chủ kho khi cài lại app. */
    fun deviceSecret(androidId: String?): String? {
        val clean = androidId?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return sha256Hex("soundiff-owner-secret-v1:$clean")
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (byte in digest) {
                append(String.format(Locale.US, "%02x", byte.toInt() and 0xFF))
            }
        }
    }

    fun normalize(code: String): String = code.trim().uppercase(Locale.ROOT)
    fun isShare(code: String): Boolean = code.matches(Regex("[A-Z0-9]{6}"))
    fun isSync(code: String): Boolean = code.matches(Regex("[A-Z0-9-]{8,40}"))
    fun isDevice(code: String): Boolean = code.matches(Regex("SND-[A-Z0-9]{8}"))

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

/**
 * Cộng thêm các preset tải về (từ Share Code hoặc Sync Code khác) vào kho hiện có,
 * loại bỏ trùng lặp theo tên + thông số mà không làm thay đổi hay ghi đè danh sách hiện tại.
 */
internal fun mergeImportedPresets(
    current: List<SavedPreset>,
    incoming: List<SavedPreset>
): Pair<List<SavedPreset>, List<SavedPreset>> {
    val existingSignatures = current.mapTo(HashSet()) { presetSignature(it) }
    val added = mutableListOf<SavedPreset>()
    for (preset in incoming) {
        val signature = presetSignature(preset)
        if (existingSignatures.add(signature)) {
            added += preset
        }
    }
    return if (added.isEmpty()) current to emptyList() else (current + added) to added
}

private fun presetSignature(preset: SavedPreset): String =
    PresetCodec.encode(
        listOf(
            preset.copy(
                id = "sig",
                name = preset.name.trim().lowercase(Locale.ROOT),
                createdAt = 0L,
                cloud = null
            )
        )
    )
