package com.soundiff.app.ui.presets

import com.google.gson.JsonParser
import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.PresetCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class GeminiEqClientTest {

    @Before
    fun resetRemoteCache() {
        GeminiRemoteConfig.clearCache()
    }

    private val sampleSnapshot = AiListeningSnapshot(
        headphoneName = "Moondrop Chu II",
        headphoneType = "IEM",
        contextName = "NIGHT",
        current5BandsDb = floatArrayOf(1.5f, 0.0f, -1.0f, 2.0f, -0.5f)
    )

    @Test
    fun buildRequestJsonIncludesSnapshotLanguageAndStructuredSchema() {
        val raw = GeminiEqClient.buildRequestJson(
            description = "Giảm chói treble nhẹ",
            snapshot = sampleSnapshot,
            languageTag = "vi",
            excludedPresetIds = setOf("bass")
        )
        val root = JsonParser.parseString(raw).asJsonObject
        val prompt = root.getAsJsonArray("contents")[0].asJsonObject
            .getAsJsonArray("parts")[0].asJsonObject
            .get("text").asString

        assertTrue(prompt.contains("Moondrop Chu II"))
        assertTrue(prompt.contains("IEM"))
        assertTrue(prompt.contains("NIGHT"))
        assertTrue(prompt.contains("60Hz=+1.5dB"))
        assertTrue(prompt.contains("Giảm chói treble nhẹ"))
        assertTrue(prompt.contains("Vietnamese"))
        assertTrue(prompt.contains("bass"))

        val genConfig = root.getAsJsonObject("generationConfig")
        assertEquals("application/json", genConfig.get("responseMimeType").asString)
        assertEquals("minimal", genConfig.getAsJsonObject("thinkingConfig").get("thinkingLevel").asString)
        val schemaProps = genConfig.getAsJsonObject("responseSchema").getAsJsonObject("properties")
        val presetEnums = schemaProps.getAsJsonObject("basePresetId").getAsJsonArray("enum")
        assertEquals(PresetCatalog.all.size + 1, presetEnums.size())
    }

    @Test
    fun parseResponseParsesCurrentModeAndClampsAdjustments() {
        val geminiPayload = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "```json\n{\"basePresetId\":\"current\",\"adjustmentsDb\":[-12.0,1.5,0.0,-2.0,10.0],\"explanation\":\"Reduced harsh highs and sub-bass.\"}\n```"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GeminiEqClient.parseResponse(geminiPayload)
        assertTrue(result is GeminiEqClient.Result.Success)
        val success = result as GeminiEqClient.Result.Success
        assertEquals("current", success.basePresetId)
        assertEquals(listOf(-8f, 1.5f, 0f, -2f, 8f), success.adjustmentsDb)
        assertEquals("Reduced harsh highs and sub-bass.", success.explanation)
    }

    @Test
    fun parseResponseRejectsInvalidJsonUnknownPresetOrWrongBandCount() {
        assertTrue(GeminiEqClient.parseResponse("") is GeminiEqClient.Result.Failure)
        assertTrue(GeminiEqClient.parseResponse("{not-json") is GeminiEqClient.Result.Failure)

        val unknownPreset = """
            {"candidates":[{"content":{"parts":[{"text":"{\"basePresetId\":\"unknown\",\"adjustmentsDb\":[0,0,0,0,0],\"explanation\":\"ok\"}"}]}}]}
        """.trimIndent()
        val unknownResult = GeminiEqClient.parseResponse(unknownPreset) as GeminiEqClient.Result.Failure
        assertEquals("invalid_preset_id", unknownResult.reason)

        val wrongBands = """
            {"candidates":[{"content":{"parts":[{"text":"{\"basePresetId\":\"vocal\",\"adjustmentsDb\":[1,2,3],\"explanation\":\"ok\"}"}]}}]}
        """.trimIndent()
        val bandsResult = GeminiEqClient.parseResponse(wrongBands) as GeminiEqClient.Result.Failure
        assertEquals("invalid_bands", bandsResult.reason)
    }

    @Test
    fun suggestEqHandlesMissingKeyTimeoutNetworkAndQuotaWithoutThrowing() = runBlocking {
        var transportCalled = false
        val missingKey = GeminiEqClient.suggestEqInternal(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            apiKey = "   ",
            transport = { _, _, _ ->
                transportCalled = true
                GeminiEqClient.HttpResponse(200, "")
            }
        )
        assertEquals(GeminiEqClient.Result.Failure("missing_api_key"), missingKey)
        assertTrue(!transportCalled)

        val timeout = GeminiEqClient.suggestEqInternal(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            apiKey = "test-key",
            transport = { _, _, _ -> throw SocketTimeoutException("timed out") }
        )
        assertEquals(GeminiEqClient.Result.Failure("timeout"), timeout)

        val network = GeminiEqClient.suggestEqInternal(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            apiKey = "test-key",
            transport = { _, _, _ -> throw IOException("offline") }
        )
        assertEquals(GeminiEqClient.Result.Failure("network_error"), network)

        val quota = GeminiEqClient.suggestEqInternal(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            apiKey = "test-key",
            transport = { _, _, _ -> GeminiEqClient.HttpResponse(429, "quota exceeded") }
        )
        assertEquals(GeminiEqClient.Result.Failure("http_429"), quota)
    }

    @Test
    fun keyResolutionFollowsPriorityExplicitThenRemoteThenBuildConfigThenMissing() = runBlocking {
        val validGeminiBody = """
            {"candidates":[{"content":{"parts":[{"text":"{\"basePresetId\":\"bass\",\"adjustmentsDb\":[1,0,0,0,0],\"explanation\":\"Added punch.\"}"}]}}]}
        """.trimIndent()
        val seenKeys = mutableListOf<String>()
        val recordingTransport = GeminiEqClient.HttpTransport { _, key, _ ->
            seenKeys += key
            GeminiEqClient.HttpResponse(200, validGeminiBody)
        }

        // 1) Explicit key wins over remote and BuildConfig
        val r1 = GeminiEqClient.suggestEqWithKeyResolution(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            explicitApiKey = "AIzaExplicitKey",
            remoteKeyProvider = { "AQ.RemoteKey" },
            buildConfigApiKey = "AIzaLocalKey",
            transport = recordingTransport
        )
        assertTrue(r1 is GeminiEqClient.Result.Success)
        assertEquals("AIzaExplicitKey", seenKeys.last())

        // 2) Remote Firestore key (including AQ. format) wins over BuildConfig when explicit is blank
        val r2 = GeminiEqClient.suggestEqWithKeyResolution(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            explicitApiKey = " ",
            remoteKeyProvider = { " \"AQ.RemoteKey123\" " },
            buildConfigApiKey = "AIzaLocalKey",
            transport = recordingTransport
        )
        assertTrue(r2 is GeminiEqClient.Result.Success)
        assertEquals("AQ.RemoteKey123", seenKeys.last())

        // 3) BuildConfig fallback when explicit and remote are unavailable
        val r3 = GeminiEqClient.suggestEqWithKeyResolution(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            explicitApiKey = "",
            remoteKeyProvider = { null },
            buildConfigApiKey = "AIzaLocalKey",
            transport = recordingTransport
        )
        assertTrue(r3 is GeminiEqClient.Result.Success)
        assertEquals("AIzaLocalKey", seenKeys.last())

        // 4) All empty -> Result.Failure("missing_api_key") without invoking transport
        val callsBefore = seenKeys.size
        val r4 = GeminiEqClient.suggestEqWithKeyResolution(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            explicitApiKey = "",
            remoteKeyProvider = { null },
            buildConfigApiKey = "",
            transport = recordingTransport
        )
        assertEquals(GeminiEqClient.Result.Failure("missing_api_key"), r4)
        assertEquals(callsBefore, seenKeys.size)
    }

    @Test
    fun remoteConfigCachesValidKeyDoesNotCrashInJvmAndInvalidatesOnAuthError() = runBlocking {
        // Safe in JVM unit tests without FirebaseApp initialized
        assertNull(GeminiRemoteConfig.getGeminiApiKey())

        // Failed / disabled fetch is not cached
        var fetchCalls = 0
        assertNull(GeminiRemoteConfig.getGeminiApiKeyInternal {
            fetchCalls++
            null
        })
        assertEquals(1, fetchCalls)

        // Valid fetch is cached in RAM across subsequent calls
        val first = GeminiRemoteConfig.getGeminiApiKeyInternal {
            fetchCalls++
            "AQ.CachedKey"
        }
        val second = GeminiRemoteConfig.getGeminiApiKeyInternal {
            fetchCalls++
            "AQ.ShouldNotBeFetched"
        }
        assertEquals("AQ.CachedKey", first)
        assertEquals("AQ.CachedKey", second)
        assertEquals(2, fetchCalls)

        // HTTP 401/403 clears cache when remote key was used
        var cacheCleared = false
        val authFailure = GeminiEqClient.suggestEqWithKeyResolution(
            description = "More bass",
            snapshot = sampleSnapshot,
            languageTag = "en",
            excludedPresetIds = emptySet(),
            explicitApiKey = "",
            remoteKeyProvider = { "AQ.StaleKey" },
            buildConfigApiKey = "",
            transport = { _, _, _ -> GeminiEqClient.HttpResponse(401, "unauthorized") },
            onInvalidateRemoteCache = { cacheCleared = true }
        )
        assertEquals(GeminiEqClient.Result.Failure("http_401"), authFailure)
        assertTrue(cacheCleared)
    }

    @Test
    fun fallsBackFromBusyPrimaryHeliumModelToSecondaryOn503() = runBlocking {
        val calledUrls = mutableListOf<String>()
        val requestBodies = mutableListOf<String>()
        val validBody = """
            {"candidates":[{"content":{"parts":[{"text":"{\"basePresetId\":\"comfort\",\"adjustmentsDb\":[0,0,0,-1,-1.5],\"explanation\":\"Giảm chói nhẹ.\"}"}]}}]}
        """.trimIndent()

        val result = GeminiEqClient.suggestEqInternal(
            description = "Giảm chói đêm",
            snapshot = sampleSnapshot,
            languageTag = "vi",
            excludedPresetIds = emptySet(),
            apiKey = "test-key",
            transport = { url, _, body ->
                calledUrls += url
                requestBodies += body
                if (url.contains("gemini-helium:") || url.contains("gemini-4-helium:")) {
                    GeminiEqClient.HttpResponse(503, "model busy")
                } else {
                    GeminiEqClient.HttpResponse(200, validBody)
                }
            }
        )

        assertTrue(result is GeminiEqClient.Result.Success)
        assertEquals(3, calledUrls.size)
        assertTrue(calledUrls[0].contains("gemini-helium:"))
        assertTrue(calledUrls[1].contains("gemini-4-helium:"))
        assertTrue(calledUrls[2].contains("gemini-flash-lite-latest:"))
        assertTrue(requestBodies[0].contains("thinkingConfig"))
        assertTrue(!requestBodies[2].contains("thinkingConfig"))
    }
}
