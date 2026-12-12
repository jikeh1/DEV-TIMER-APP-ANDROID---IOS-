package com.example.devtimera

import com.example.devtimera.data.createGeminiHttpClient
import com.example.devtimera.data.queryDirectGemini
import com.example.devtimera.data.testGeminiApiKey
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GeminiClientTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun verifyKeyRejectsBlankAndReportsInvalidKey() = runTest {
        val blank = testGeminiApiKey("   ")
        assertFalse(blank.first)

        val invalidEngine = MockEngine {
            respond(
                content = """{"error":{"message":"API_KEY_INVALID"}}""",
                status = HttpStatusCode.BadRequest,
                headers = jsonHeaders
            )
        }
        val invalid = testGeminiApiKey("bad-key", createGeminiHttpClient(invalidEngine))
        assertFalse(invalid.first)
        assertTrue(invalid.second.contains("API key invalid"))
    }

    @Test
    fun verifyKeyFallsBackWhenFirstModelReturns404() = runTest {
        var calls = 0
        val engine = MockEngine { request ->
            calls++
            assertEquals("secret-key", request.headers["x-goog-api-key"])
            if (calls == 1) {
                respond("""{"error":"not found"}""", HttpStatusCode.NotFound, jsonHeaders)
            } else {
                respond("""{"candidates":[]}""", HttpStatusCode.OK, jsonHeaders)
            }
        }
        val result = testGeminiApiKey(" secret-key ", createGeminiHttpClient(engine))
        assertTrue(result.first)
        assertEquals(2, calls)
        assertTrue(result.second.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun queryDirectGeminiParsesJsonResponse() = runTest {
        val innerJson = """
            {
              "found": true,
              "developmentMinutes": 9.75,
              "temperatureC": 20.0,
              "dilution": "1:1",
              "notes": "Kodak small-tank inversions.",
              "confidence": "high",
              "sourceUrl": "https://example.com/datasheet.pdf"
            }
        """.trimIndent()
        val escapedInner = innerJson
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        val envelope = """{"candidates":[{"content":{"parts":[{"text":"$escapedInner"}]}}]}"""

        val engine = MockEngine {
            respond(envelope, HttpStatusCode.OK, jsonHeaders)
        }
        val result = queryDirectGemini(
            apiKey = "test-key",
            film = "Kodak Tri-X 400",
            developer = "Kodak D-76",
            dilution = "1:1",
            temperatureC = 20.0,
            pushPullStops = 0,
            client = createGeminiHttpClient(engine)
        )
        assertNotNull(result)
        assertTrue(result.found)
        assertEquals(9.75, result.developmentMinutes, 0.001)
        assertEquals("high", result.confidence)
        assertEquals("https://example.com/datasheet.pdf", result.sourceUrl)
        assertTrue(result.notes.contains("gemini-3.8-flash"))
    }

    @Test
    fun queryDirectGeminiSkipsOutOfRangeTimes() = runTest {
        val innerJson = """{"found":true,"developmentMinutes":0.1,"notes":"too short"}"""
        val escaped = innerJson.replace("\"", "\\\"")
        val envelope = """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""

        val engine = MockEngine {
            respond(envelope, HttpStatusCode.OK, jsonHeaders)
        }
        val result = queryDirectGemini(
            apiKey = "test-key",
            film = "Kodak Tri-X 400",
            developer = "Kodak D-76",
            dilution = "1:1",
            temperatureC = 20.0,
            pushPullStops = 0,
            client = createGeminiHttpClient(engine)
        )
        assertNull(result)
    }
}
