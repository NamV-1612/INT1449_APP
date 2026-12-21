package com.soundiff.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.soundiff.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Reader
import java.util.Locale

enum class HeadphoneFilter(val rawType: String?) {
    ALL(null),
    IN_EAR("In-ear"),
    TWS("TWS"),
    OVER_EAR("Chụp tai")
}

enum class HeadphoneSort {
    DEFAULT,
    NAME_AZ,
    NAME_ZA
}

/**
 * Reads the expanded AutoEq catalog from assets/autoeq_headphones.json on IO threads,
 * handles search/filter/sort, and persists selected headphone/profile/EQ state in SharedPreferences.
 */
object HeadphoneRepository {

    private const val ASSET_FILE = "autoeq_headphones.json"
    private const val ASSET_READER_BUFFER_BYTES = 32 * 1024
    private const val PREFS_NAME = "soundiff_prefs"
    private const val KEY_HEADPHONE_ID = "my_headphone_id"
    private const val KEY_LISTENING_CONTEXT = "my_listening_context"
    private const val KEY_EQ_ENABLED = "my_eq_enabled"

    @Volatile
    private var cachedHeadphones: List<HeadphoneProfile>? = null
    private val loadLock = Any()
    private val gson = Gson()
    private val profileListType = object : TypeToken<List<HeadphoneProfile>>() {}.type

    fun cachedHeadphonesOrNull(): List<HeadphoneProfile>? = cachedHeadphones

    suspend fun loadHeadphonesAsync(context: Context): List<HeadphoneProfile> =
        cachedHeadphones ?: withContext(Dispatchers.IO) {
            loadHeadphones(context)
        }

    fun loadHeadphones(context: Context): List<HeadphoneProfile> {
        cachedHeadphones?.let { return it }
        synchronized(loadLock) {
            cachedHeadphones?.let { return it }
            val parsed = runCatching {
                context.applicationContext.assets.open(ASSET_FILE)
                    .reader(Charsets.UTF_8)
                    .buffered(ASSET_READER_BUFFER_BYTES)
                    .use { reader -> parseHeadphonesJson(reader) }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                cachedHeadphones = parsed
            }
            return parsed
        }
    }

    internal fun parseHeadphonesJson(reader: Reader): List<HeadphoneProfile> =
        gson.fromJson<List<HeadphoneProfile>>(reader, profileListType).orEmpty()

    fun filterAndSort(
        source: List<HeadphoneProfile>,
        query: String,
        filter: HeadphoneFilter,
        sort: HeadphoneSort
    ): List<HeadphoneProfile> {
        val trimmed = query.trim()
        val filtered = source.filter { item ->
            val matchesType = filter.rawType == null || item.type.equals(filter.rawType, ignoreCase = true)
            val matchesQuery = trimmed.isEmpty() || item.name.contains(trimmed, ignoreCase = true)
            matchesType && matchesQuery
        }
        return when (sort) {
            HeadphoneSort.DEFAULT -> filtered
            HeadphoneSort.NAME_AZ -> filtered.sortedBy { it.name.lowercase(Locale.ROOT) }
            HeadphoneSort.NAME_ZA -> filtered.sortedByDescending { it.name.lowercase(Locale.ROOT) }
        }
    }

    fun getSavedHeadphoneId(context: Context): String? {
        return prefs(context).getString(KEY_HEADPHONE_ID, null)
    }

    fun saveSelectedHeadphoneId(context: Context, headphoneId: String) {
        prefs(context).edit().putString(KEY_HEADPHONE_ID, headphoneId).apply()
    }

    fun getSavedContext(context: Context): ListeningContext {
        val savedName = prefs(context).getString(KEY_LISTENING_CONTEXT, null)
        return ListeningContext.entries.firstOrNull { it.name == savedName } ?: ListeningContext.CUSTOM
    }

    fun saveListeningContext(context: Context, listeningContext: ListeningContext) {
        prefs(context).edit().putString(KEY_LISTENING_CONTEXT, listeningContext.name).apply()
    }

    fun getSavedEqEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_EQ_ENABLED, true)
    }

    fun saveEqEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun defaultDrawableForType(type: String): Int {
        return when {
            type.equals("TWS", ignoreCase = true) -> R.drawable.hp_tws
            type.equals("Chụp tai", ignoreCase = true) -> R.drawable.hp_overear
            else -> R.drawable.hp_iem
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
