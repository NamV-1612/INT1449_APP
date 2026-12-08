package com.soundiff.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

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
 * Reads the 34 offline AutoEq profiles from assets/autoeq_headphones.json,
 * handles search/filter/sort, and persists the user's selected headphone and profile in SharedPreferences.
 */
object HeadphoneRepository {

    private const val ASSET_FILE = "autoeq_headphones.json"
    private const val PREFS_NAME = "soundiff_prefs"
    private const val KEY_HEADPHONE_ID = "my_headphone_id"
    private const val KEY_LISTENING_CONTEXT = "my_listening_context"

    @Volatile
    private var cachedHeadphones: List<HeadphoneProfile>? = null
    private val gson = Gson()

    fun loadHeadphones(context: Context): List<HeadphoneProfile> {
        cachedHeadphones?.let { return it }
        val listType = object : TypeToken<List<HeadphoneProfile>>() {}.type
        val parsed = runCatching {
            context.applicationContext.assets.open(ASSET_FILE).bufferedReader().use { reader ->
                gson.fromJson<List<HeadphoneProfile>>(reader, listType).orEmpty()
            }
        }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) {
            cachedHeadphones = parsed
        }
        return parsed
    }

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
            HeadphoneSort.NAME_AZ -> filtered.sortedBy { it.name.lowercase() }
            HeadphoneSort.NAME_ZA -> filtered.sortedByDescending { it.name.lowercase() }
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

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
