package com.soundiff.app.ui.presets

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Đọc và cache trong RAM Gemini API key từ Firestore (`appConfig/ai`) sau khi đăng nhập ẩn danh.
 * An toàn khi thiếu `google-services.json` hoặc chạy trong JVM unit test (trả `null`, không crash).
 */
internal object GeminiRemoteConfig {

    private const val COLLECTION_APP_CONFIG = "appConfig"
    private const val DOCUMENT_AI = "ai"
    private const val FIELD_GEMINI_API_KEY = "geminiApiKey"
    private const val FIELD_ENABLED = "enabled"
    private const val FETCH_TIMEOUT_MS = 3_500L

    @Volatile
    private var cachedKey: String? = null
    private val fetchMutex = Mutex()

    suspend fun getGeminiApiKey(): String? = getGeminiApiKeyInternal { fetchFromFirestore() }

    internal suspend fun getGeminiApiKeyInternal(fetcher: suspend () -> String?): String? {
        cachedKey?.let { return it }
        return withContext(Dispatchers.IO) {
            fetchMutex.withLock {
                cachedKey?.let { return@withLock it }
                val fetched = try {
                    normalizeKey(fetcher())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    null
                }
                if (fetched != null) {
                    cachedKey = fetched
                }
                fetched
            }
        }
    }

    internal fun clearCache() {
        cachedKey = null
    }

    internal fun normalizeKey(raw: String?): String? =
        raw?.trim()?.removeSurrounding("\"")?.trim()?.takeIf { it.isNotEmpty() }

    private suspend fun fetchFromFirestore(): String? {
        val app = runCatching { FirebaseApp.getInstance() }.getOrNull() ?: return null
        val auth = runCatching { FirebaseAuth.getInstance(app) }.getOrNull() ?: return null
        val database = runCatching { FirebaseFirestore.getInstance(app) }.getOrNull() ?: return null

        return withTimeoutOrNull(FETCH_TIMEOUT_MS) {
            try {
                val currentUser = auth.currentUser ?: auth.signInAnonymously().await().user
                if (currentUser == null) return@withTimeoutOrNull null

                val snapshot = database.collection(COLLECTION_APP_CONFIG)
                    .document(DOCUMENT_AI)
                    .get(Source.SERVER)
                    .await()

                if (!snapshot.exists()) return@withTimeoutOrNull null
                val enabled = snapshot.getBoolean(FIELD_ENABLED) ?: true
                if (!enabled) return@withTimeoutOrNull null

                normalizeKey(snapshot.getString(FIELD_GEMINI_API_KEY))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
}
