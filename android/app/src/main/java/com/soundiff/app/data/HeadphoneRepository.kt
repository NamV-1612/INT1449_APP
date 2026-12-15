package com.soundiff.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.soundiff.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
 * handles search/filter/sort, persists selected headphone/profile/EQ state in SharedPreferences,
 * and stores custom headphone photos in internal app files.
 */
object HeadphoneRepository {

    private const val ASSET_FILE = "autoeq_headphones.json"
    private const val ASSET_READER_BUFFER_BYTES = 32 * 1024
    private const val PREFS_NAME = "soundiff_prefs"
    private const val KEY_HEADPHONE_ID = "my_headphone_id"
    private const val KEY_LISTENING_CONTEXT = "my_listening_context"
    private const val KEY_EQ_ENABLED = "my_eq_enabled"
    private const val PHOTO_DIR = "headphone_photos"
    private const val MAX_PHOTO_DIMENSION = 720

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

    fun getCustomPhotoFile(context: Context, headphoneId: String): File {
        val dir = File(context.applicationContext.filesDir, PHOTO_DIR)
        val safeName = headphoneId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "$safeName.jpg")
    }

    fun saveCustomPhoto(context: Context, headphoneId: String, uri: Uri): File? {
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_PHOTO_DIMENSION ||
                bounds.outHeight / sampleSize > MAX_PHOTO_DIMENSION
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotationDegrees = readExifRotation(resolver.openInputStream(uri))
            val finalBitmap = rotateIfNeeded(decoded, rotationDegrees)

            val targetFile = getCustomPhotoFile(appContext, headphoneId)
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (finalBitmap !== decoded) {
                decoded.recycle()
            }
            finalBitmap.recycle()
            targetFile
        }.getOrNull()
    }

    fun clearCustomPhoto(context: Context, headphoneId: String): Boolean {
        val file = getCustomPhotoFile(context, headphoneId)
        return file.exists() && file.delete()
    }

    private fun readExifRotation(stream: java.io.InputStream?): Float {
        if (stream == null) return 0f
        return runCatching {
            stream.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrDefault(0f)
    }

    private fun rotateIfNeeded(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
