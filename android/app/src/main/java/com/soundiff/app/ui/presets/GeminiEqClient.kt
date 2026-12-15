package com.soundiff.app.ui.presets

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
import com.soundiff.app.BuildConfig
import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.CatalogPreset
import com.soundiff.app.data.PresetCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale

/**
 * Client gọi Gemini REST API trên [Dispatchers.IO] để gợi ý EQ dạng Structured JSON.
 * Không lưu hoặc ghi log API key; trả về [Result.Failure] để [AiEqAdvisor] fallback offline khi lỗi.
 */
object GeminiEqClient {

    const val CURRENT_BASE_PRESET_ID = "current"
    private const val MODEL_NAME = "gemini-2.5-flash"
    private const val ENDPOINT_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    private val gson = Gson()

    sealed class Result {
        data class Success(
            val basePresetId: String,
            val adjustmentsDb: List<Float>,
            val explanation: String
        ) : Result()

        data class Failure(val reason: String) : Result()
    }

    internal data class HttpResponse(val code: Int, val body: String)

    internal fun interface HttpTransport {
        fun post(endpointUrl: String, apiKey: String, requestBody: String): HttpResponse
    }

    private val defaultTransport = HttpTransport { endpointUrl, apiKey, requestBody ->
        val connection = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            connection.outputStream.use { out ->
                out.write(requestBody.toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResponse(code, body)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun suggestEq(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String> = emptySet(),
        apiKey: String = ""
    ): Result = suggestEqWithKeyResolution(
        description = description,
        snapshot = snapshot,
        languageTag = languageTag,
        excludedPresetIds = excludedPresetIds,
        explicitApiKey = apiKey,
        remoteKeyProvider = { GeminiRemoteConfig.getGeminiApiKey() },
        buildConfigApiKey = BuildConfig.GEMINI_API_KEY,
        transport = defaultTransport
    )

    internal suspend fun suggestEqWithKeyResolution(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String>,
        explicitApiKey: String,
        remoteKeyProvider: suspend () -> String?,
        buildConfigApiKey: String,
        transport: HttpTransport,
        onInvalidateRemoteCache: () -> Unit = { GeminiRemoteConfig.clearCache() }
    ): Result {
        val directKey = GeminiRemoteConfig.normalizeKey(explicitApiKey)
        val remoteKey = if (directKey == null) GeminiRemoteConfig.normalizeKey(remoteKeyProvider()) else null
        val localKey = if (directKey == null && remoteKey == null) {
            GeminiRemoteConfig.normalizeKey(buildConfigApiKey)
        } else {
            null
        }
        val resolvedKey = directKey ?: remoteKey ?: localKey.orEmpty()
        val usedRemoteKey = directKey == null && remoteKey != null

        val result = suggestEqInternal(
            description = description,
            snapshot = snapshot,
            languageTag = languageTag,
            excludedPresetIds = excludedPresetIds,
            apiKey = resolvedKey,
            transport = transport
        )
        if (usedRemoteKey && result is Result.Failure &&
            (result.reason == "http_401" || result.reason == "http_403")
        ) {
            onInvalidateRemoteCache()
        }
        return result
    }

    internal suspend fun suggestEqInternal(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String>,
        apiKey: String,
        transport: HttpTransport
    ): Result = withContext(Dispatchers.IO) {
        val trimmedKey = GeminiRemoteConfig.normalizeKey(apiKey).orEmpty()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.Failure("missing_api_key")
        }

        val requestJson = buildRequestJson(description, snapshot, languageTag, excludedPresetIds)
        val response = try {
            transport.post(ENDPOINT_URL, trimmedKey, requestJson)
        } catch (_: SocketTimeoutException) {
            return@withContext Result.Failure("timeout")
        } catch (_: IOException) {
            return@withContext Result.Failure("network_error")
        }

        if (response.code !in 200..299) {
            return@withContext Result.Failure("http_${response.code}")
        }

        parseResponse(response.body, excludedPresetIds)
    }

    internal fun buildRequestJson(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String>
    ): String {
        val prompt = buildPrompt(description, snapshot, languageTag, excludedPresetIds)

        val part = JsonObject().apply {
            addProperty("text", prompt)
        }
        val content = JsonObject().apply {
            addProperty("role", "user")
            add("parts", JsonArray().apply { add(part) })
        }

        val presetEnums = JsonArray().apply {
            PresetCatalog.all.forEach { add(it.id) }
            add(CURRENT_BASE_PRESET_ID)
        }
        val properties = JsonObject().apply {
            add("basePresetId", JsonObject().apply {
                addProperty("type", "STRING")
                add("enum", presetEnums)
            })
            add("adjustmentsDb", JsonObject().apply {
                addProperty("type", "ARRAY")
                add("items", JsonObject().apply {
                    addProperty("type", "NUMBER")
                })
            })
            add("explanation", JsonObject().apply {
                addProperty("type", "STRING")
            })
        }
        val required = JsonArray().apply {
            add("basePresetId")
            add("adjustmentsDb")
            add("explanation")
        }
        val schema = JsonObject().apply {
            addProperty("type", "OBJECT")
            add("properties", properties)
            add("required", required)
        }
        val generationConfig = JsonObject().apply {
            addProperty("temperature", 0.4)
            addProperty("responseMimeType", "application/json")
            add("responseSchema", schema)
        }

        val root = JsonObject().apply {
            add("contents", JsonArray().apply { add(content) })
            add("generationConfig", generationConfig)
        }
        return gson.toJson(root)
    }

    internal fun parseResponse(
        responseBody: String,
        excludedPresetIds: Set<String> = emptySet()
    ): Result {
        if (responseBody.isBlank()) {
            return Result.Failure("empty_response")
        }
        val rawText = try {
            val root = JsonParser.parseString(responseBody).asJsonObject
            val candidates = root.getAsJsonArray("candidates")
                ?: return Result.Failure("empty_response")
            if (candidates.size() == 0) {
                return Result.Failure("empty_response")
            }
            val firstCandidate = candidates[0].asJsonObject
            val content = firstCandidate.getAsJsonObject("content")
                ?: return Result.Failure("empty_response")
            val parts = content.getAsJsonArray("parts")
                ?: return Result.Failure("empty_response")
            val combined = buildString {
                for (element in parts) {
                    val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val textEl = obj.get("text") ?: continue
                    if (!textEl.isJsonNull) {
                        append(textEl.asString)
                    }
                }
            }.trim()
            if (combined.isEmpty()) {
                return Result.Failure("empty_response")
            }
            stripMarkdownFences(combined)
        } catch (_: Exception) {
            return Result.Failure("invalid_json")
        }

        return try {
            val payload = JsonParser.parseString(rawText).asJsonObject
            val basePresetId = payload.get("basePresetId")
                ?.takeIf { !it.isJsonNull }
                ?.asString
                ?.trim()
                ?.lowercase(Locale.ROOT)
                ?: return Result.Failure("invalid_preset_id")

            val validPresetIds = PresetCatalog.all.map { it.id }.toSet() + CURRENT_BASE_PRESET_ID
            if (basePresetId !in validPresetIds) {
                return Result.Failure("invalid_preset_id")
            }
            if (basePresetId in excludedPresetIds && excludedPresetIds.size < validPresetIds.size) {
                return Result.Failure("excluded_preset_repeated")
            }

            val adjustmentsArray = payload.getAsJsonArray("adjustmentsDb")
                ?: return Result.Failure("invalid_bands")
            if (adjustmentsArray.size() != CatalogPreset.BAND_COUNT) {
                return Result.Failure("invalid_bands")
            }
            val adjustmentsDb = adjustmentsArray.map { element ->
                val value = element.asFloat
                if (!value.isFinite()) {
                    return Result.Failure("invalid_bands")
                }
                value.coerceIn(CatalogPreset.MIN_GAIN_DB, CatalogPreset.MAX_GAIN_DB)
            }

            val explanation = payload.get("explanation")
                ?.takeIf { !it.isJsonNull }
                ?.asString
                ?.trim()
                .orEmpty()

            Result.Success(
                basePresetId = basePresetId,
                adjustmentsDb = adjustmentsDb,
                explanation = explanation
            )
        } catch (_: JsonSyntaxException) {
            Result.Failure("invalid_json")
        } catch (_: Exception) {
            Result.Failure("invalid_json")
        }
    }

    private fun buildPrompt(
        description: String,
        snapshot: AiListeningSnapshot,
        languageTag: String,
        excludedPresetIds: Set<String>
    ): String {
        val isEnglish = languageTag.trim().lowercase(Locale.ROOT).startsWith("en")
        val targetLanguage = if (isEnglish) "English" else "Vietnamese"
        val currentBandsText = snapshot.current5BandsDb
            .take(CatalogPreset.BAND_COUNT)
            .mapIndexed { idx, db ->
                val safeDb = if (db.isFinite()) db else 0f
                "${PresetCatalog.bandsHz[idx]}Hz=${String.format(Locale.US, "%+.1f", safeDb)}dB"
            }
            .joinToString(", ")

        val catalogSummary = PresetCatalog.all.joinToString("\n") { preset ->
            val gains = preset.gainsDb.joinToString(", ") {
                String.format(Locale.US, "%+.1f", it)
            }
            "- ${preset.id}: [$gains]"
        }

        val excludedLine = if (excludedPresetIds.isNotEmpty()) {
            "\nAvoid picking these basePresetId values if possible: ${excludedPresetIds.joinToString(", ")}."
        } else {
            ""
        }

        return """
            You are SOUNDIFF's audio EQ tuning assistant for a 5-band equalizer at [60, 230, 910, 3600, 14000] Hz.
            Listening snapshot:
            - Headphone: ${snapshot.headphoneName} (${snapshot.headphoneType})
            - Listening context: ${snapshot.contextName}
            - Current effective 5-band EQ: [$currentBandsText]

            User request: "${description.trim()}"

            Available catalog basePresetId options (5-band gains in dB for [60, 230, 910, 3600, 14000] Hz):
            $catalogSummary
            - $CURRENT_BASE_PRESET_ID: keep the user's current effective 5-band EQ above as the base and refine it.$excludedLine

            Return valid JSON only matching the schema:
            - basePresetId: pick one of the 8 catalog IDs above or "$CURRENT_BASE_PRESET_ID" (use "$CURRENT_BASE_PRESET_ID" when the user asks to tweak/fix their current EQ rather than switch styles).
            - adjustmentsDb: array of exactly 5 numbers in dB for [60, 230, 910, 3600, 14000] Hz to add on top of the selected base, each strictly clamped within [-8.0, 8.0]. Keep refinements subtle and musical.
            - explanation: 1-2 concise sentences in $targetLanguage explaining the frequency changes for this headphone and context.
        """.trimIndent()
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val withoutStart = if (firstNewline >= 0) trimmed.substring(firstNewline + 1) else trimmed.removePrefix("```")
        return withoutStart.removeSuffix("```").trim()
    }
}
