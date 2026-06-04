package com.hectorta.chiefmunch.services.ai

import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.models.AIProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

// ─────────────────────────────────────────────────────────────
// FoodAnalysis — parsed result from AI
// ─────────────────────────────────────────────────────────────

data class FoodAnalysis(
    val name: String,
    val calories: Int,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val emoji: String? = null,
    val sugar: Double? = null,
    val fiber: Double? = null,
    val sodium: Double? = null,
    val servingSizeGrams: Double? = null
)

// ─────────────────────────────────────────────────────────────
// FoodAnalysisService — routes to the user's selected provider
// ─────────────────────────────────────────────────────────────

class FoodAnalysisService(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore,
    private val client: OkHttpClient = defaultClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        private val FOOD_ANALYSIS_PROMPT = """
            Analyze this food image and return ONLY a JSON object (no markdown, no explanation):
            {
              "name": "Food name",
              "calories": 350,
              "protein": 25.0,
              "carbs": 40.0,
              "fat": 8.0,
              "emoji": "🍱",
              "sugar": 5.0,
              "fiber": 3.0,
              "sodium": 450.0,
              "serving_size_grams": 280.0
            }
            Rules:
            - calories is an integer; all other numbers are floats
            - Estimate for the full visible portion shown
            - emoji must be a single food-related emoji
            - Return null for fields you cannot estimate
        """.trimIndent()

        private val TEXT_ANALYSIS_PROMPT_TEMPLATE = { text: String ->
            """
            The user described this food/meal: "$text"
            Return ONLY a JSON object (no markdown, no explanation):
            {
              "name": "Food name",
              "calories": 350,
              "protein": 25.0,
              "carbs": 40.0,
              "fat": 8.0,
              "emoji": "🍱",
              "sugar": 5.0,
              "fiber": 3.0,
              "sodium": 450.0,
              "serving_size_grams": 280.0
            }
            Estimate for a typical single serving. All macros in grams.
            """.trimIndent()
        }
    }

    // ── Public API ─────────────────────────────────────────────────────

    suspend fun analyzeImage(imageBytes: ByteArray): FoodAnalysis {
        val raw = callProvider(FOOD_ANALYSIS_PROMPT, imageBytes)
        return parseAnalysis(raw)
    }

    suspend fun analyzeText(description: String): FoodAnalysis {
        val raw = callProvider(TEXT_ANALYSIS_PROMPT_TEMPLATE(description), null)
        return parseAnalysis(raw)
    }

    // ── Provider routing ───────────────────────────────────────────────

    private suspend fun callProvider(prompt: String, imageBytes: ByteArray?): String {
        val providerName = prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.name
        val provider     = AIProvider.valueOf(providerName.uppercase().replace(" ", "_").replace("-", "_"))
            .let { runCatching { it }.getOrDefault(AIProvider.GEMINI) }
        val model        = prefs.selectedAIModel.first() ?: provider.models.firstOrNull() ?: "gemini-2.5-flash"
        val apiKey       = keyStore.apiKey(provider)

        return when (provider) {
            AIProvider.GEMINI       -> callGemini(model, apiKey, prompt, imageBytes)
            AIProvider.ANTHROPIC    -> callAnthropic(model, apiKey ?: error("No Anthropic key"), prompt, imageBytes)
            else                    -> callOpenAICompatible(provider, model, apiKey, prompt, imageBytes)
        }
    }

    // ── Gemini ─────────────────────────────────────────────────────────

    private suspend fun callGemini(model: String, apiKey: String?, prompt: String, imageBytes: ByteArray?): String {
        val base = AIProvider.GEMINI.baseUrl
        val url  = if (apiKey != null)
            "$base/models/$model:generateContent?key=$apiKey"
        else
            "$base/models/$model:generateContent"         // for proxy usage

        val parts = buildJsonArray {
            addJsonObject { put("text", prompt) }
            if (imageBytes != null) {
                addJsonObject {
                    putJsonObject("inline_data") {
                        put("mime_type", "image/jpeg")
                        put("data", android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP))
                    }
                }
            }
        }

        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject { put("parts", parts) }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
                put("maxOutputTokens", 1024)
            }
        }

        val resp = post(url, body.toString(), emptyMap())
        val element = Json.parseToJsonElement(resp).jsonObject
        return element["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?: error("Gemini returned unexpected structure")
    }

    // ── OpenAI-compatible ──────────────────────────────────────────────

    private suspend fun callOpenAICompatible(
        provider: AIProvider, model: String, apiKey: String?,
        prompt: String, imageBytes: ByteArray?
    ): String {
        val url = "${provider.baseUrl}/chat/completions"
        val content = buildJsonArray {
            addJsonObject { put("type", "text"); put("text", prompt) }
            if (imageBytes != null) {
                val b64 = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP)
                addJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", "data:image/jpeg;base64,$b64") }
                }
            }
        }
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject { put("role", "user"); put("content", content) }
            }
            put("max_tokens", 1024)
            put("temperature", 0.1)
        }
        val headers = if (apiKey != null) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val resp = post(url, body.toString(), headers)
        return Json.parseToJsonElement(resp).jsonObject["choices"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            ?: error("OpenAI-compatible returned unexpected structure")
    }

    // ── Anthropic ──────────────────────────────────────────────────────

    private suspend fun callAnthropic(model: String, apiKey: String, prompt: String, imageBytes: ByteArray?): String {
        val url = "${AIProvider.ANTHROPIC.baseUrl}/messages"
        val content = buildJsonArray {
            if (imageBytes != null) {
                val b64 = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP)
                addJsonObject {
                    put("type", "image")
                    putJsonObject("source") {
                        put("type", "base64"); put("media_type", "image/jpeg"); put("data", b64)
                    }
                }
            }
            addJsonObject { put("type", "text"); put("text", prompt) }
        }
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 1024)
            putJsonArray("messages") {
                addJsonObject { put("role", "user"); put("content", content) }
            }
        }
        val headers = mapOf(
            "x-api-key"         to apiKey,
            "anthropic-version" to "2023-06-01"
        )
        val resp = post(url, body.toString(), headers)
        return Json.parseToJsonElement(resp).jsonObject["content"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: error("Anthropic returned unexpected structure")
    }

    // ── HTTP ──────────────────────────────────────────────────────────

    private suspend fun post(url: String, body: String, extraHeaders: Map<String, String>): String {
        val reqBody = body.toRequestBody("application/json".toMediaType())
        val reqBuilder = Request.Builder().url(url).post(reqBody)
            .header("Content-Type", "application/json")
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        val resp = withContext(kotlinx.coroutines.Dispatchers.IO) {
            client.newCall(reqBuilder.build()).execute()
        }
        val text = resp.body?.string() ?: error("Empty response from AI")
        if (!resp.isSuccessful) error("AI request failed ${resp.code}: $text")
        return text
    }

    // ── JSON parsing ──────────────────────────────────────────────────

    private fun parseAnalysis(raw: String): FoodAnalysis {
        val clean = raw
            .replace(Regex("```json\\s*"), "")
            .replace(Regex("```\\s*"), "")
            .trim()
        val obj = Json { ignoreUnknownKeys = true }.parseToJsonElement(clean).jsonObject
        return FoodAnalysis(
            name             = obj["name"]?.jsonPrimitive?.content ?: "Unknown Food",
            calories         = obj["calories"]?.jsonPrimitive?.intOrNull ?: 0,
            protein          = obj["protein"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            carbs            = obj["carbs"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            fat              = obj["fat"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            emoji            = obj["emoji"]?.jsonPrimitive?.contentOrNull,
            sugar            = obj["sugar"]?.jsonPrimitive?.doubleOrNull,
            fiber            = obj["fiber"]?.jsonPrimitive?.doubleOrNull,
            sodium           = obj["sodium"]?.jsonPrimitive?.doubleOrNull,
            servingSizeGrams = obj["serving_size_grams"]?.jsonPrimitive?.doubleOrNull
        )
    }
}
