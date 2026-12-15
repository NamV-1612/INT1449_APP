package com.soundiff.app.ui.presets

import com.google.gson.JsonParser
import com.soundiff.app.data.AiListeningSnapshot
import com.soundiff.app.data.PresetCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class GeminiEqClientTest {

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
}
