package com.example.devtimera.data

import com.example.devtimera.domain.AiFallbackResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Tried in order. Change model names here. */
private val GEMINI_MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")

private val geminiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private val defaultGeminiClient: HttpClient by lazy { createGeminiHttpClient() }

internal fun createGeminiHttpClient(engine: HttpClientEngine? = null): HttpClient {
    val config: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
        install(HttpTimeout)
        install(ContentNegotiation) {
            json(geminiJson)
        }
    }
    return if (engine != null) HttpClient(engine, config) else HttpClient(config)
}

@Serializable
private data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null
)

@Serializable
private data class GeminiContent(
    val parts: List<GeminiPart>
)

@Serializable
private data class GeminiPart(
    val text: String? = null
)

@Serializable
private data class GeminiGenerationConfig(
    val responseMimeType: String
)

@Serializable
private data class GeminiResponse(
    val candidates: List<GeminiCandidate> = emptyList()
)

@Serializable
private data class GeminiCandidate(
    val content: GeminiContent? = null
)

@Serializable
private data class GeminiParsedResult(
    val found: Boolean = true,
    val developmentMinutes: Double? = null,
    val temperatureC: Double? = null,
    val dilution: String? = null,
    val notes: String = "",
    val confidence: String = "high",
    val sourceUrl: String = "https://www.digitaltruth.com/devchart.php"
)

/**
 * Verify a Google AI Studio Gemini API key directly against Google's API.
 * Supports both new AQ.* authorization keys and classic AIzaSy* API keys.
 */
suspend fun testGeminiApiKey(
    apiKey: String,
    client: HttpClient = defaultGeminiClient
): Pair<Boolean, String> {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) {
        return Pair(false, "API key cannot be empty.")
    }

    val payload = GeminiRequest(
        contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "ping"))))
    )

    for (model in GEMINI_MODELS) {
        try {
            val response = client.post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent") {
                timeout {
                    connectTimeoutMillis = 6_000
                    requestTimeoutMillis = 10_000
                }
                contentType(ContentType.Application.Json)
                header("x-goog-api-key", cleanKey)
                setBody(payload)
            }

            val code = response.status.value
            if (code in 200..299) {
                return Pair(true, "Success: Gemini API key verified ($model)!")
            }

            val errBody = response.bodyAsText()
            if (errBody.contains("ACCESS_TOKEN_TYPE_UNSUPPORTED")) {
                return Pair(false, "Google permission notice: In Google Cloud Console > Credentials, ensure 'Generative Language API' is enabled under API restrictions.")
            }
            if (errBody.contains("API_KEY_INVALID")) {
                return Pair(false, "Google error: API key invalid. Please verify in Google AI Studio.")
            }
            if (code == 404) {
                continue // Model not found for this account/tier, try next
            }
            return Pair(false, "Google returned HTTP $code")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Pair(false, "Network error: ${e.message ?: "Unable to reach Google servers"}")
        }
    }

    return Pair(false, "Unable to verify API key with Google. DevTimer will continue using its built-in offline engine.")
}

/**
 * Direct HTTPS query to Google AI Studio Gemini API.
 * Grounded in primary manufacturer datasheets, mathematical compensation formulas,
 * dilution guides, and open-source recipes.
 */
suspend fun queryDirectGemini(
    apiKey: String,
    film: String,
    developer: String,
    dilution: String,
    temperatureC: Double,
    pushPullStops: Int,
    isRotary: Boolean = false,
    client: HttpClient = defaultGeminiClient
): AiFallbackResult? {
    val cleanKey = apiKey.trim()
    if (cleanKey.isBlank()) return null

    val prompt = """
        You are an authoritative photographic chemist and black-and-white film development specialist.
        Determine the precise development time for:
        - Film stock: $film
        - Developer: $developer
        - Requested dilution: $dilution
        - Temperature: $temperatureC °C
        - Push/Pull stops: $pushPullStops stop(s)
        - Agitation mode: ${if (isRotary) "Continuous Rotary / Jobo Drum (apply 10-15% time reduction)" else "Manual Small Tank Inversion"}
        
        Knowledge Base & Mathematical Rules to Follow:
        1. Primary Manufacturer Technical Datasheets:
           - Kodak Professional: EDBWF master table, Tri-X 320/400 (F-4017), T-Max 100 (F-4016), T-Max 400 (F-4043), T-Max P3200 (F-4001), Motion Picture Double-X 5222 (Module 15), D-76 (J-78), XTOL (J-109), HC-110 (J-24).
           - Ilford Photo / Harman: Master Film Processing Chart (HP5+, FP4+, Pan F+, Delta 100/400/3200, SFX 200), Beginners Guide (4 inversions in first 10s of each minute), Reducing Wash Water (5/10/20 sequence).
           - Fujifilm: NEOPAN 100 ACROS II (AF3-0258E).
           - FOMA Bohemia: Fomapan 100/200/400 & Retropan 320 datasheets and temp compensation multiplier table.
           - Rollei: RPX 400 & Retro 80S datasheets (with 10-15% rotary reduction rule).
           - ADOX: CHS 100 II & Rodinal / Adonal technical data.
           - CineStill: BwXX dev times & Df96 monobath chart.
        2. Mathematical Compensation Models:
           - Temperature compensation: Use the Ilford semi-logarithmic curve / RH Designs ProcessMaster II equation: Factor(T) = exp(-0.0815 * (T - 20)) (~8% per °C).
           - Push/Pull factor: Use Belinda Jiao / Ultrafine / Kodak Module 15 formula: Factor = 1.33^stops (+33% per stop pushed, /1.33 per stop pulled) when explicit manufacturer tables aren't listed.
           - Continuous Rotary Agitation: If active, reduce time by 15% (0.85x) per Kodak XTOL J-109 and Rollei specifications.
        3. Dilution Effects & Developer Scaling:
           - Covington Innovations HC-110 guide: A (1:15)=0.5x, B (1:31)=1.0x baseline, C (1:19)=0.7x, D (1:39)=1.25x, E (1:47)=1.5x, F (1:79)=2.3x, H (1:63)=2.0x (half B).
           - Christopher Crawford: T-Max Developer 1+4 vs 1+7 is ~1.5x longer.
           - Tim Layton Rodinal: 1+25 (1.0x), 1+50 (1.85-2.0x), 1+100 semi-stand (3.5-4.0x, ~45-60 min).
           - Kodak XTOL J-109: Stock (1.0x), 1+1 (1.35x), 1+2 (1.75x), 1+3 (2.2x).
        4. Rebranded Films & Developer Equivalents (Dorkroom & Darkroom Solutions):
           - Arista EDU Ultra 100/200/400 = Fomapan 100/200/400.
           - Kosmo Foto Mono 100 = Fomapan 100.
           - CineStill BwXX = Kodak Eastman Double-X 5222.
           - Rollei Retro 80S = Agfa Aviphot Pan 80.
           - Kodak D-76 = Ilford ID-11 = Fomadon P = LegacyPro L-76.
           - Kodak HC-110 = Ilford Ilfotec HC = LegacyPro L-110.
           - Rodinal = Adonal = Fomadon R09 = Blazinal.
           - Kodak XTOL = Adox XT-3 = LegacyPro Eco Pro.
        5. Agitation & Archival Wash Advice:
           - Include agitation recommendations (e.g. continuous first 30s, then 2 inversions every 30s for Kodak; 4 inversions every 60s for Ilford; stand for Rodinal 1+100).
           - Reference Ilford's 3-stage archival wash sequence (5, 10, 20 inversions).
        
        Return ONLY valid JSON matching this schema:
        {
          "found": true,
          "developmentMinutes": <decimal number, e.g. 9.75>,
          "temperatureC": $temperatureC,
          "dilution": "$dilution",
          "notes": "<agitation scheme, baseline reference, chemical rationale, and wash advice>",
          "confidence": "<high, medium, or low>",
          "sourceUrl": "<direct manufacturer datasheet PDF link or Digitaltruth chart link>"
        }
    """.trimIndent()

    val requestBody = GeminiRequest(
        contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
        generationConfig = GeminiGenerationConfig(responseMimeType = "application/json")
    )

    for (model in GEMINI_MODELS) {
        try {
            val response = client.post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent") {
                timeout {
                    connectTimeoutMillis = 6_000
                    requestTimeoutMillis = 15_000
                }
                contentType(ContentType.Application.Json)
                header("x-goog-api-key", cleanKey)
                setBody(requestBody)
            }

            if (response.status.value in 200..299) {
                val root = geminiJson.decodeFromString<GeminiResponse>(response.bodyAsText())
                val candidateText = root.candidates.firstOrNull()
                    ?.content?.parts?.firstOrNull()?.text

                if (!candidateText.isNullOrBlank()) {
                    val res = geminiJson.decodeFromString<GeminiParsedResult>(candidateText)
                    val devMinutes = res.developmentMinutes ?: continue
                    if (devMinutes !in 0.5..180.0) continue
                    return AiFallbackResult(
                        found = res.found,
                        developmentMinutes = devMinutes,
                        temperatureC = res.temperatureC ?: temperatureC,
                        dilution = res.dilution ?: dilution,
                        notes = "${res.notes} ($model)",
                        confidence = res.confidence,
                        sourceUrl = res.sourceUrl
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            continue
        }
    }
    return null
}
