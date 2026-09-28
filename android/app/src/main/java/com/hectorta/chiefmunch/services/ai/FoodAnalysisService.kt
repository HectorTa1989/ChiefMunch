package com.hectorta.chiefmunch.services.ai

import com.hectorta.chiefmunch.billing.AiRequestKind
import com.hectorta.chiefmunch.billing.AiTier
import com.hectorta.chiefmunch.billing.ProxyAuthInterceptor
import com.hectorta.chiefmunch.billing.ServerQuotaException
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.models.AIProvider
import com.hectorta.chiefmunch.services.RAGService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val servingSizeGrams: Double? = null,
    val confidence: Double? = null
)

// ─────────────────────────────────────────────────────────────
// FoodAnalysisService — routes to the user's selected provider
// ─────────────────────────────────────────────────────────────

class FoodAnalysisService(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore,
    private val entitlements: com.hectorta.chiefmunch.billing.EntitlementGate,
    private val client: OkHttpClient = defaultClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        const val USE_ADVANCED_AI_WATERFALL = true

        /** Our Gemini proxy. The Worker only accepts allowlisted models. */
        private const val PROXY_GEMINI_BASE =
            "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy"
        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        private val FOOD_ANALYSIS_PROMPT = """
            Analyze this food image. If there are multiple distinct food items in the image, identify and estimate nutrients for each item separately.
            Return ONLY a JSON object with an "items" array (no markdown, no explanation):
            {
              "items": [
                {
                  "name": "Food item name",
                  "calories": 350,
                  "protein": 25.0,
                  "carbs": 40.0,
                  "fat": 8.0,
                  "emoji": "🍱",
                  "sugar": 5.0,
                  "fiber": 3.0,
                  "sodium": 450.0,
                  "serving_size_grams": 280.0,
                  "confidence": 0.95
                }
              ]
            }
            Rules:
            - calories is an integer; all other numbers are floats
            - confidence must be a float between 0.0 and 1.0 representing your estimate's confidence level based on image clarity and item identifiability
            - Estimate for the full visible portion of each item shown
            - emoji must be a single food-related emoji
            - Return null for fields you cannot estimate
        """.trimIndent()

        private val NUTRITION_LABEL_SCAN_PROMPT = """
            Analyze this nutrition label image. Extract the nutritional values per serving.
            Return ONLY a JSON object with an "items" array containing a single object (no markdown, no explanation):
            {
              "items": [
                {
                  "name": "Product Name (or 'Nutrition Label Log' if unknown)",
                  "calories": 250,
                  "protein": 12.0,
                  "carbs": 30.0,
                  "fat": 8.0,
                  "emoji": "🏷️",
                  "sugar": 5.0,
                  "fiber": 2.0,
                  "sodium": 340.0,
                  "serving_size_grams": 55.0,
                  "confidence": 0.95
                }
              ]
            }
            Rules:
            - calories is an integer; all other numbers are floats
            - Extract nutrients per serving size as printed on the label.
            - If a value is not visible or not found, return null.
        """.trimIndent()

        private val TEXT_ANALYSIS_PROMPT_TEMPLATE = { text: String ->
            """
            The user described this food/meal: "$text"
            Identify and estimate nutrients for each distinct food item separately.
            Return ONLY a JSON object with an "items" array (no markdown, no explanation):
            {
              "items": [
                {
                  "name": "Food item name",
                  "calories": 350,
                  "protein": 25.0,
                  "carbs": 40.0,
                  "fat": 8.0,
                  "emoji": "🍱",
                  "sugar": 5.0,
                  "fiber": 3.0,
                  "sodium": 450.0,
                  "serving_size_grams": 280.0,
                  "confidence": 0.95
                }
              ]
            }
            Rules:
            - confidence must be a float between 0.0 and 1.0 representing your estimate's confidence level based on details provided
            - Estimate for a typical single serving of each item. All macros in grams.
            """.trimIndent()
        }

        // Feature 6: Recipe / Batch Cooking Splitter
        private val RECIPE_SPLIT_PROMPT = { ingredients: String, portions: Int ->
            """
            The user batch-cooked a recipe and wants to know the macros for ONE portion.
            Ingredients for the ENTIRE batch: "$ingredients"
            Number of portions (servings) this batch makes: $portions

            Calculate the TOTAL macros for the whole batch first, then divide by $portions to get per-serving macros.
            Return ONLY a JSON object with a single portion wrapped in the "items" array (no markdown, no explanation):
            {
              "items": [
                {
                  "name": "Recipe name (e.g. Homemade Chili)",
                  "calories": 420,
                  "protein": 35.0,
                  "carbs": 42.0,
                  "fat": 12.0,
                  "emoji": "🍲",
                  "sugar": 6.0,
                  "fiber": 8.0,
                  "sodium": 820.0,
                  "serving_size_grams": 320.0,
                  "confidence": 0.95
                }
              ]
            }
            All values are for 1/$portions of the entire batch.
            confidence must be a float between 0.0 and 1.0 representing confidence.
            """.trimIndent()
        }

        // Feature 2: Location-Context Restaurant Refinement
        private val RESTAURANT_CONTEXT_PROMPT = { restaurantName: String ->
            """
            This food photo was taken at or ordered from: $restaurantName
            Using your knowledge of $restaurantName's menu, refine the nutritional estimates for each item.
            Cross-reference visible food items with likely menu items at $restaurantName.
            Return ONLY a refined JSON object with an "items" array (no markdown, no explanation):
            {
              "items": [
                {
                  "name": "Specific menu item name at $restaurantName",
                  "calories": 680,
                  "protein": 38.0,
                  "carbs": 72.0,
                  "fat": 22.0,
                  "emoji": "🌯",
                  "sugar": 8.0,
                  "fiber": 5.0,
                  "sodium": 1240.0,
                  "serving_size_grams": 450.0,
                  "confidence": 0.95
                }
              ]
            }
            Prefer official nutritional data for $restaurantName when known.
            confidence must be a float between 0.0 and 1.0 representing confidence.
            """.trimIndent()
        }
    }

    // ── Public API ─────────────────────────────────────────────────────

    internal suspend fun callProviderInternal(prompt: String, imageBytes: ByteArray?): String {
        return callProvider(prompt, imageBytes)
    }

    suspend fun analyzeImage(
        imageBytes: ByteArray,
        widthCm: Double? = null,
        heightCm: Double? = null,
        onProgress: (String) -> Unit = {},
        raisePaywall: Boolean = true
    ): List<FoodAnalysis> = entitlements.metered(AiRequestKind.SCAN, raisePaywall) {
        onProgress("Analyzing image...")
        val identifiedFoods = RAGService.identifyImageFoods(imageBytes, this@FoodAnalysisService)

        onProgress("Querying databases...")
        val ragContext = if (identifiedFoods.isNotEmpty()) {
            RAGService.performRagFast(identifiedFoods, prefs)
        } else {
            ""
        }

        val basePrompt = if (widthCm != null && heightCm != null) {
            FOOD_ANALYSIS_PROMPT + "\n\nBased on reference object calibration, the main food item has approximate physical dimensions of: %.1f cm (width/longest side) x %.1f cm (height/shortest side). Use these dimensions to calibrate the volume, portion weight (in grams), and macro count of the food shown."
                .format(widthCm, heightCm)
        } else {
            FOOD_ANALYSIS_PROMPT
        }

        val prompt = basePrompt + ragContext
        onProgress("Estimating macros...")
        val raw = callProvider(prompt, imageBytes)
        parseAnalysis(raw)
    }

    suspend fun analyzeText(
        description: String,
        onProgress: (String) -> Unit = {},
        raisePaywall: Boolean = true
    ): List<FoodAnalysis> = entitlements.metered(AiRequestKind.SCAN, raisePaywall) {
        onProgress("Querying databases...")
        val ragContext = RAGService.performRag(description, prefs, keyStore, this)

        onProgress("Estimating macros...")
        val raw = callProvider(TEXT_ANALYSIS_PROMPT_TEMPLATE(description) + ragContext, null)
        parseAnalysis(raw)
    }

    /** Feature 6: Batch recipe splitter — returns macros per 1/[portions] of the batch. */
    suspend fun analyzeRecipe(ingredients: String, portions: Int): List<FoodAnalysis> =
        entitlements.metered(AiRequestKind.SCAN) {
            val raw = callProvider(RECIPE_SPLIT_PROMPT(ingredients, portions.coerceAtLeast(1)), null)
            parseAnalysis(raw)
        }

    suspend fun syncOfflineQueue(foodRepository: com.hectorta.chiefmunch.data.FoodRepository) {
        val items = prefs.syncQueue.first()
        if (items.isEmpty()) return

        val remaining = mutableListOf<com.hectorta.chiefmunch.models.SyncQueueItem>()
        for (item in items) {
            try {
                if (item.type == "photo" && item.filePath != null) {
                    val file = java.io.File(item.filePath)
                    if (file.exists()) {
                        val bytes = file.readBytes()
                        // Background replay: still metered, but must not throw a
                        // paywall over whatever the user is currently doing.
                        val analysisList = analyzeImage(bytes, raisePaywall = false)
                        for (analysis in analysisList) {
                            val entry = com.hectorta.chiefmunch.models.FoodEntry(
                                name = analysis.name,
                                calories = analysis.calories,
                                protein = analysis.protein,
                                carbs = analysis.carbs,
                                fat = analysis.fat,
                                emoji = analysis.emoji,
                                sugar = analysis.sugar,
                                fiber = analysis.fiber,
                                sodium = analysis.sodium,
                                servingSizeGrams = analysis.servingSizeGrams,
                                confidence = analysis.confidence,
                                timestamp = java.time.Instant.ofEpochMilli(item.timestamp),
                                source = com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                                mealType = item.mealType
                            )
                            foodRepository.addEntry(entry)
                        }
                        file.delete()
                    }
                } else if (item.type == "text" && item.text != null) {
                    val analysisList = analyzeText(item.text, raisePaywall = false)
                    for (analysis in analysisList) {
                        val entry = com.hectorta.chiefmunch.models.FoodEntry(
                            name = analysis.name,
                            calories = analysis.calories,
                            protein = analysis.protein,
                            carbs = analysis.carbs,
                            fat = analysis.fat,
                            emoji = analysis.emoji,
                            sugar = analysis.sugar,
                            fiber = analysis.fiber,
                            sodium = analysis.sodium,
                            servingSizeGrams = analysis.servingSizeGrams,
                            timestamp = java.time.Instant.ofEpochMilli(item.timestamp),
                            source = com.hectorta.chiefmunch.models.FoodSource.TEXT_INPUT,
                            mealType = item.mealType
                        )
                        foodRepository.addEntry(entry)
                    }
                }
            } catch (e: Exception) {
                remaining.add(item)
            }
        }
        prefs.setSyncQueue(remaining)
    }

    /** Feature 2: Re-analyse a food image with restaurant context for higher accuracy. */
    suspend fun analyzeImageWithContext(imageBytes: ByteArray, restaurantName: String): List<FoodAnalysis> =
        entitlements.metered(AiRequestKind.SCAN) {
            val combinedPrompt = FOOD_ANALYSIS_PROMPT + "\n\n" + RESTAURANT_CONTEXT_PROMPT(restaurantName)
            val raw = callProvider(combinedPrompt, imageBytes)
            parseAnalysis(raw)
        }

    /** Feature 3: Scan a nutrition label via OCR and parse nutrients. */
    suspend fun analyzeNutritionLabel(imageBytes: ByteArray): FoodAnalysis =
        entitlements.metered(AiRequestKind.SCAN) {
            val raw = callProvider(NUTRITION_LABEL_SCAN_PROMPT, imageBytes)
            val items = parseAnalysis(raw)
            items.firstOrNull() ?: throw IllegalStateException("Could not parse nutrition label")
        }

    // ── Provider routing ───────────────────────────────────────────────

    private suspend fun callCloudflareProxy(prompt: String, imageBytes: ByteArray?): String {
        val url = "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy-cloudflare-ai"
        val bodyBuilder = buildJsonObject {
            put("prompt", prompt)
            if (imageBytes != null) {
                put("imageBase64", android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP))
            }
        }
        val resp = post(url, bodyBuilder.toString(), emptyMap())
        val responseElement = Json.parseToJsonElement(resp).jsonObject["response"]
            ?: error("Invalid Cloudflare AI response: missing response field")

        return if (responseElement is JsonPrimitive) {
            responseElement.content
        } else {
            responseElement.toString()
        }
    }

    private suspend fun dispatchTo(
        provider: AIProvider,
        baseUrl: String,
        model: String,
        apiKey: String?,
        prompt: String,
        imageBytes: ByteArray?
    ): String = when (provider) {
        AIProvider.GEMINI    -> callGemini(baseUrl, model, apiKey, prompt, imageBytes)
        AIProvider.ANTHROPIC -> callAnthropic(
            baseUrl, model, apiKey ?: error("No Anthropic key"), prompt, imageBytes
        )
        else                 -> callOpenAICompatible(baseUrl, provider, model, apiKey, prompt, imageBytes)
    }

    private suspend fun callProvider(prompt: String, imageBytes: ByteArray?): String {
        // BYOK takes precedence over the waterfall. A user who supplied a key
        // asked for that provider specifically, and silently falling back to
        // our proxy would both ignore them and spend our budget.
        val own = entitlements.ownProvider()
        if (own != null) {
            // The selected model must belong to this provider (the pref is shared
            // across providers, so it can be stale) — unless the provider has no
            // curated list, as with a custom OpenAI-compatible endpoint.
            val model = prefs.selectedAIModel.first()
                ?.takeIf { it.isNotBlank() && (own.models.isEmpty() || it in own.models) }
                ?: own.models.firstOrNull()
                ?: "gemini-2.5-flash"
            val (baseUrl, singleKey) = keyStore.resolveBaseUrlAndKey(own)
            val keys = keyStore.apiKeys(own).ifEmpty { listOfNotNull(singleKey) }
            android.util.Log.d(
                "FoodAnalysisService",
                "BYOK: routing to ${own.name} / $model (${keys.size} key(s))"
            )
            if (keys.isEmpty()) {
                // Providers that need no key of their own, such as a local Ollama.
                return dispatchTo(own, baseUrl, model, null, prompt, imageBytes)
            }
            return withKeyRotation(
                keys = keys,
                startIndex = keyStore.preferredKeyIndex(own),
                onKeyWorked = { keyStore.setPreferredKeyIndex(own, it) }
            ) { key ->
                dispatchTo(own, baseUrl, model, key, prompt, imageBytes)
            }
        }

        if (USE_ADVANCED_AI_WATERFALL) {
            // Our keys. Plus goes to Gemini 2.5 Flash first — the stronger
            // vision model, and what the paywall promises. Free starts on
            // Cloudflare Workers AI, which costs far less, and only reaches
            // Gemini if that fails. Either way, the other route is the fallback.
            val cloudflare: suspend () -> String = { callCloudflareProxy(prompt, imageBytes) }
            val gemini: suspend () -> String = {
                callGemini(PROXY_GEMINI_BASE, "gemini-2.5-flash", null, prompt, imageBytes)
            }
            val routes = if (entitlements.tier() == AiTier.PLUS) {
                listOf("Gemini" to gemini, "Cloudflare" to cloudflare)
            } else {
                listOf("Cloudflare" to cloudflare, "Gemini" to gemini)
            }

            for ((index, route) in routes.withIndex()) {
                val (name, call) = route
                val isLast = index == routes.lastIndex
                try {
                    val raw = call()
                    // The last route's answer goes back as-is; parseAnalysis
                    // reports it if it turns out to be unusable.
                    if (isLast || isResponseValid(prompt, raw)) return raw
                    android.util.Log.w("FoodAnalysisService", "Waterfall: $name returned an invalid response")
                } catch (e: ServerQuotaException) {
                    throw e // one budget covers every route, so the next would be refused too
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e // never swallow cancellation
                } catch (e: Exception) {
                    if (isLast) throw e
                    android.util.Log.e("FoodAnalysisService", "Waterfall: $name failed", e)
                }
            }
            error("unreachable: the last waterfall route always returns or throws")
        }

        val providerName = prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.name
        val provider = runCatching {
            AIProvider.valueOf(providerName.uppercase().replace(" ", "_").replace("-", "_"))
        }.getOrDefault(AIProvider.GEMINI)
        val model        = prefs.selectedAIModel.first() ?: provider.models.firstOrNull() ?: "gemini-2.5-flash"
        val (baseUrl, apiKey) = keyStore.resolveBaseUrlAndKey(provider)

        return when (provider) {
            AIProvider.GEMINI       -> callGemini(baseUrl, model, apiKey, prompt, imageBytes)
            AIProvider.ANTHROPIC    -> callAnthropic(baseUrl, model, apiKey ?: error("No Anthropic key"), prompt, imageBytes)
            else                    -> callOpenAICompatible(baseUrl, provider, model, apiKey, prompt, imageBytes)
        }
    }

    // ── Gemini ─────────────────────────────────────────────────────────

    private suspend fun callGemini(baseUrl: String, model: String, apiKey: String?, prompt: String, imageBytes: ByteArray?): String {
        val url = if (apiKey != null)
            "$baseUrl/models/$model:generateContent?key=$apiKey"
        else
            "$baseUrl/models/$model:generateContent"         // for proxy usage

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
                addJsonObject { putJsonArray("parts") { addAll(parts) } }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
                // Increased to handle multi-food analysis + RAG context without truncation
                put("maxOutputTokens", 4096)
                // NOTE: Do NOT set responseMimeType="application/json" for multimodal (image) requests.
                // Gemini rejects it for vision inputs — the prompt already instructs JSON-only output.
            }
        }

        val resp = post(url, body.toString(), emptyMap())
        android.util.Log.d("FoodAnalysisService", "Gemini raw response: ${resp.take(500)}")
        val element = try {
            Json.parseToJsonElement(resp).jsonObject
        } catch (e: Exception) {
            android.util.Log.e("FoodAnalysisService", "Failed to parse Gemini response as JSON: $resp")
            error("Gemini response was not valid JSON: ${e.message}")
        }

        // Check for API-level errors (e.g. invalid key, quota exceeded)
        element["error"]?.jsonObject?.let { err ->
            val msg = err["message"]?.jsonPrimitive?.content ?: "Unknown Gemini API error"
            val code = err["code"]?.jsonPrimitive?.intOrNull ?: 0
            android.util.Log.e("FoodAnalysisService", "Gemini API error $code: $msg")
            error("Gemini API error ($code): $msg")
        }

        return element["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?: error("Gemini returned unexpected structure: $resp")
    }

    // ── OpenAI-compatible ──────────────────────────────────────────────

    private suspend fun callOpenAICompatible(
        baseUrl: String, provider: AIProvider, model: String, apiKey: String?,
        prompt: String, imageBytes: ByteArray?
    ): String {
        val url = "$baseUrl/chat/completions"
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
                addJsonObject {
                    put("role", "system")
                    put("content", "You are a professional nutritionist. Analyze the user's food/meal request. You must output ONLY a valid JSON object matching the requested schema. Do not wrap in markdown code blocks, do not include any introductions or conversational text. Output raw JSON only.")
                }
                addJsonObject { put("role", "user"); put("content", content) }
            }
            if (provider == AIProvider.GROQ || provider == AIProvider.OPENAI) {
                putJsonObject("response_format") {
                    put("type", "json_object")
                }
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

    private suspend fun callAnthropic(baseUrl: String, model: String, apiKey: String, prompt: String, imageBytes: ByteArray?): String {
        val url = "$baseUrl/messages"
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

        var attempt = 0
        val maxRetries = 3
        var lastErrorCode = 0
        var lastErrorText = ""

        while (attempt <= maxRetries) {
            try {
                val resp = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    client.newCall(reqBuilder.build()).execute()
                }
                val text = resp.body?.string() ?: error("Empty response from AI")
                if (resp.isSuccessful) return text

                // Our proxy says the user is out of quota. Never retry: the answer
                // won't change today. Scoped to our host because some providers
                // (OpenRouter, for one) use 402 for a BYOK user's empty balance,
                // which is not our paywall's business.
                if (resp.code == 402 && resp.request.url.host == ProxyAuthInterceptor.PROXY_HOST) {
                    throw ServerQuotaException.fromBody(text)
                }

                lastErrorCode = resp.code
                lastErrorText = text

                // While rotating keys, don't wait out a rate limit — the caller
                // has another key to try.
                if ((resp.code == 503 || resp.code == 429 || resp.code >= 500) && !isRotatingKeys()) {
                    attempt++
                    if (attempt <= maxRetries) {
                        val delayMs = 1000L * attempt
                        android.util.Log.w("FoodAnalysisService", "AI request failed with ${resp.code}. Retrying in ${delayMs}ms (attempt $attempt/$maxRetries)")
                        kotlinx.coroutines.delay(delayMs)
                        continue
                    }
                }
                throw ProviderHttpException(resp.code, text)
            } catch (e: java.io.IOException) {
                attempt++
                if (attempt <= maxRetries) {
                    val delayMs = 1000L * attempt
                    android.util.Log.w("FoodAnalysisService", "Network error. Retrying in ${delayMs}ms (attempt $attempt/$maxRetries)", e)
                    kotlinx.coroutines.delay(delayMs)
                    continue
                }
                throw e
            }
        }
        error("AI request failed after $maxRetries retries. Last error $lastErrorCode: $lastErrorText")
    }

    // ── JSON parsing ──────────────────────────────────────────────────

    private fun parseAnalysis(raw: String): List<FoodAnalysis> {
        val clean = raw
            .replace(Regex("```json\\s*"), "")
            .replace(Regex("```\\s*"), "")
            .trim()

        val jsonStr = if (clean.contains("{") && clean.lastIndexOf("}") > clean.indexOf("{")) {
            clean.substring(clean.indexOf("{"), clean.lastIndexOf("}") + 1)
        } else {
            clean
        }

        val finalClean = jsonStr.replace(Regex(",\\s*([}\\]])"), "$1")

        try {
            val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(finalClean).jsonObject
            val itemsArray = root["items"]?.jsonArray ?: error("No items array found")
            return itemsArray.map { element ->
                val obj = element.jsonObject
                FoodAnalysis(
                    name             = obj["name"]?.jsonPrimitive?.content ?: "Unknown Food",
                    calories         = obj["calories"]?.jsonPrimitive?.intOrNull ?: 0,
                    protein          = obj["protein"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    carbs            = obj["carbs"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    fat              = obj["fat"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    emoji            = obj["emoji"]?.jsonPrimitive?.contentOrNull,
                    sugar            = obj["sugar"]?.jsonPrimitive?.doubleOrNull,
                    fiber            = obj["fiber"]?.jsonPrimitive?.doubleOrNull,
                    sodium           = obj["sodium"]?.jsonPrimitive?.doubleOrNull,
                    servingSizeGrams = obj["serving_size_grams"]?.jsonPrimitive?.doubleOrNull,
                    confidence       = obj["confidence"]?.jsonPrimitive?.doubleOrNull
                )
            }
        } catch (e: Exception) {
            // Regex-based fallback parser for malformed or truncated JSON!
            android.util.Log.w("FoodAnalysisService", "Standard JSON parsing failed, trying regex fallback: ${e.message}")

            val list = mutableListOf<FoodAnalysis>()
            // Find content inside { }
            val itemRegex = Regex("\\{[^}]*\\}")
            val matches = itemRegex.findAll(clean)
            for (match in matches) {
                val block = match.value
                val name = Regex("\"name\"\\s*:\\s*\"([^\"]*)\"").find(block)?.groupValues?.get(1)
                if (name == null || name.lowercase() == "food item name") continue // skip example templates

                val calories = Regex("\"calories\"\\s*:\\s*\"?(\\d+)\"?").find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val protein = Regex("\"protein\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val carbs = Regex("\"carbs\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val fat = Regex("\"fat\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val emoji = Regex("\"emoji\"\\s*:\\s*\"([^\"]*)\"").find(block)?.groupValues?.get(1)
                val sugar = Regex("\"sugar\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull()
                val fiber = Regex("\"fiber\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull()
                val sodium = Regex("\"sodium\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull()
                val servingSize = Regex("\"serving_size_grams\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull()
                val confidence = Regex("\"confidence\"\\s*:\\s*\"?([\\d.]+)\"?").find(block)?.groupValues?.get(1)?.toDoubleOrNull()

                list.add(
                    FoodAnalysis(
                        name             = name,
                        calories         = calories,
                        protein          = protein,
                        carbs            = carbs,
                        fat              = fat,
                        emoji            = emoji,
                        sugar            = sugar,
                        fiber            = fiber,
                        sodium           = sodium,
                        servingSizeGrams = servingSize,
                        confidence       = confidence
                    )
                )
            }
            if (list.isNotEmpty()) return list
            // Fallback: return a single unknown food to prevent crash
            return listOf(
                FoodAnalysis(
                    name = "Unknown Food",
                    calories = 0,
                    protein = 0.0,
                    carbs = 0.0,
                    fat = 0.0
                )
            )
        }
    }

    private fun isResponseValid(prompt: String, raw: String): Boolean {
        return if (prompt.contains("calories")) {
            isFoodAnalysisResponseValid(raw)
        } else {
            isRagResponseValid(raw)
        }
    }

    private fun isFoodAnalysisResponseValid(raw: String): Boolean {
        try {
            val clean = raw
                .replace(Regex("```json\\s*"), "")
                .replace(Regex("```\\s*"), "")
                .trim()

            val jsonStr = if (clean.contains("{") && clean.lastIndexOf("}") > clean.indexOf("{")) {
                clean.substring(clean.indexOf("{"), clean.lastIndexOf("}") + 1)
            } else {
                clean
            }

            val finalClean = jsonStr.replace(Regex(",\\s*([}\\]])"), "$1")
            val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(finalClean).jsonObject
            val itemsArray = root["items"]?.jsonArray
            if (itemsArray != null && itemsArray.isNotEmpty()) {
                val firstObj = itemsArray[0].jsonObject
                val name = firstObj["name"]?.jsonPrimitive?.content ?: "Unknown Food"
                if (name != "Unknown Food" && name != "Food item name") {
                    return true
                }
            }
        } catch (e: Exception) {
            // Check regex fallback
            try {
                val clean = raw
                    .replace(Regex("```json\\s*"), "")
                    .replace(Regex("```\\s*"), "")
                    .trim()
                val itemRegex = Regex("\\{[^}]*\\}")
                val matches = itemRegex.findAll(clean)
                for (match in matches) {
                    val block = match.value
                    val name = Regex("\"name\"\\s*:\\s*\"([^\"]*)\"").find(block)?.groupValues?.get(1)
                    if (name != null && name.lowercase() != "food item name" && name != "Unknown Food") {
                        return true
                    }
                }
            } catch (e2: Exception) {}
        }
        return false
    }

    private fun isRagResponseValid(raw: String): Boolean {
        try {
            val clean = raw.replace(Regex("```json\\s*"), "")
                .replace(Regex("```\\s*"), "").trim()
            val array = Json.parseToJsonElement(clean).jsonArray
            return array.isNotEmpty()
        } catch (e: Exception) {
            return false
        }
    }
}

