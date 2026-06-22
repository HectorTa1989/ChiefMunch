package com.hectorta.chiefmunch.services

import android.util.Log
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.AIProvider
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.services.ai.FoodAnalysisService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

// ─────────────────────────────────────────────────────────────
// USDA API Service
// ─────────────────────────────────────────────────────────────
object UsdaService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String, apiKey: String): String {
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val url = "https://api.nal.usda.gov/fdc/v1/foods/search?query=$encodedQuery&pageSize=3&api_key=$apiKey"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "ChiefMunch-Android/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use ""
                    val bodyStr = response.body?.string() ?: return@use ""
                    val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(bodyStr).jsonObject
                    val foods = root["foods"]?.jsonArray ?: return@use ""
                    
                    val sb = StringBuilder()
                    foods.forEach { foodElement ->
                        val food = foodElement.jsonObject
                        val description = food["description"]?.jsonPrimitive?.content ?: ""
                        val nutrients = food["foodNutrients"]?.jsonArray ?: return@forEach
                        
                        var kcal = 0.0
                        var protein = 0.0
                        var carbs = 0.0
                        var fat = 0.0
                        
                        nutrients.forEach { nutElement ->
                            val nut = nutElement.jsonObject
                            val nutrientName = nut["nutrientName"]?.jsonPrimitive?.content ?: ""
                            val nutrientId = nut["nutrientId"]?.jsonPrimitive?.intOrNull ?: 0
                            val value = nut["value"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                            
                            // Check common IDs or names
                            when {
                                nutrientId == 208 || nutrientId == 1008 || nutrientName.contains("Energy", ignoreCase = true) -> kcal = value
                                nutrientId == 203 || nutrientId == 1003 || nutrientName.contains("Protein", ignoreCase = true) -> protein = value
                                nutrientId == 205 || nutrientId == 1005 || nutrientName.contains("Carbohydrate", ignoreCase = true) -> carbs = value
                                nutrientId == 204 || nutrientId == 1004 || nutrientName.contains("lipid", ignoreCase = true) || nutrientName.contains("Fat", ignoreCase = true) -> fat = value
                            }
                        }
                        sb.append("- USDA: $description (per 100g): $kcal kcal, P: ${protein}g, C: ${carbs}g, F: ${fat}g\n")
                    }
                    sb.toString()
                }
            } catch (e: Exception) {
                Log.w("UsdaService", "Search failed: ${e.message}")
                ""
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// FatSecret API Service
// ─────────────────────────────────────────────────────────────
object FatSecretService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private var accessToken: String? = null
    private var tokenExpiryTime: Long = 0

    private suspend fun getAccessToken(clientId: String, clientSecret: String): String? {
        val now = System.currentTimeMillis()
        if (accessToken != null && now < tokenExpiryTime) {
            return accessToken
        }

        return withContext(Dispatchers.IO) {
            try {
                val formBody = FormBody.Builder()
                    .add("grant_type", "client_credentials")
                    .add("scope", "basic")
                    .build()

                val authHeader = okhttp3.Credentials.basic(clientId, clientSecret)
                val request = Request.Builder()
                    .url("https://oauth.fatsecret.com/connect/token")
                    .post(formBody)
                    .header("Authorization", authHeader)
                    .header("User-Agent", "ChiefMunch-Android/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string() ?: return@use null
                    val json = Json.parseToJsonElement(body).jsonObject
                    val token = json["access_token"]?.jsonPrimitive?.content ?: return@use null
                    val expiresSec = json["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
                    
                    accessToken = token
                    tokenExpiryTime = now + (expiresSec - 60) * 1000 // Buffer of 60 seconds
                    token
                }
            } catch (e: Exception) {
                Log.w("FatSecretService", "OAuth token fetch failed: ${e.message}")
                null
            }
        }
    }

    suspend fun search(query: String, clientId: String, clientSecret: String): String {
        val token = getAccessToken(clientId, clientSecret) ?: return ""
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val url = "https://platform.fatsecret.com/rest/server.api?method=foods.search.v3&search_expression=$encodedQuery&max_results=3&format=json"
                
                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "ChiefMunch-Android/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use ""
                    val bodyStr = response.body?.string() ?: return@use ""
                    val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(bodyStr).jsonObject
                    val foodsObj = root["foods"]?.jsonObject ?: return@use ""
                    val foodArray = foodsObj["food"]?.jsonArray ?: return@use ""
                    
                    val sb = StringBuilder()
                    foodArray.forEach { foodElement ->
                        val food = foodElement.jsonObject
                        val foodName = food["food_name"]?.jsonPrimitive?.content ?: ""
                        val description = food["food_description"]?.jsonPrimitive?.content ?: ""
                        
                        // Parse description string like: "Per 100g - Calories: 120kcal | Fat: 2.00g | Carbs: 15.00g | Protein: 10.00g"
                        val kcal = parseRegex(description, "Calories:\\s*(\\d+)") ?: "0"
                        val fat = parseRegex(description, "Fat:\\s*([\\d\\.]+)g") ?: "0.0"
                        val carbs = parseRegex(description, "Carbs:\\s*([\\d\\.]+)g") ?: "0.0"
                        val protein = parseRegex(description, "Protein:\\s*([\\d\\.]+)g") ?: "0.0"
                        val portion = description.split("-").firstOrNull()?.trim() ?: "Per serving"

                        sb.append("- FatSecret: $foodName ($portion): $kcal kcal, P: ${protein}g, C: ${carbs}g, F: ${fat}g\n")
                    }
                    sb.toString()
                }
            } catch (e: Exception) {
                Log.w("FatSecretService", "Search failed: ${e.message}")
                ""
            }
        }
    }

    private fun parseRegex(text: String, pattern: String): String? {
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        val match = regex.find(text)
        return match?.groupValues?.get(1)
    }
}

// ─────────────────────────────────────────────────────────────
// Unified RAG Service Coordinator
// ─────────────────────────────────────────────────────────────
object RAGService {

    /**
     * Extracts search keywords from input text using either a fast AI pass or local heuristics.
     */
    private suspend fun extractSearchTerms(
        description: String,
        prefs: PreferencesStore,
        keyStore: KeyStore,
        foodAnalysis: FoodAnalysisService
    ): List<String> {
        val providerName = prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.name
        val provider = runCatching {
            AIProvider.valueOf(providerName.uppercase().replace(" ", "_").replace("-", "_"))
        }.getOrDefault(AIProvider.GEMINI)
        val (baseUrl, apiKey) = keyStore.resolveBaseUrlAndKey(provider)

        // Try using a fast model pass to extract terms
        val canUseAI = !apiKey.isNullOrBlank() || provider == AIProvider.GEMINI
        if (canUseAI) {
            try {
                val prompt = """
                    Extract 1 to 3 distinct search terms from: "$description".
                    Return ONLY a JSON array of strings (e.g. ["scrambled egg", "whole wheat bread"]). No markdown, no explanation.
                """.trimIndent()
                val raw = foodAnalysis.callProviderInternal(prompt, null)
                val clean = raw.replace(Regex("```json\\s*"), "")
                    .replace(Regex("```\\s*"), "").trim()
                val array = Json.parseToJsonElement(clean).jsonArray
                return array.map { it.jsonPrimitive.content }
            } catch (e: Exception) {
                Log.d("RAGService", "AI term extraction failed: ${e.message}, falling back to local parsing.")
            }
        }

        // Local parser fallback
        val splitRegex = Regex("[,+;]|\\band\\b", RegexOption.IGNORE_CASE)
        val rawTerms = description.split(splitRegex)
        val cleanTerms = rawTerms.map { term ->
            term.replace(Regex("\\b\\d+\\b|\\b(grams|g|oz|ml|tbsp|tsp|slice|slices|cup|cups|serving|servings|pieces|large|medium|small|raw|cooked|fresh)\\b", RegexOption.IGNORE_CASE), "")
                .trim()
        }.filter { it.length > 2 }

        return if (cleanTerms.isNotEmpty()) cleanTerms else listOf(description)
    }

    /**
     * Resizes image bytes to a maximum dimension of maxDim for fast network transmission.
     */
    private fun resizeImage(imageBytes: ByteArray, maxDim: Int): ByteArray {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, options)
            var width = options.outWidth
            var height = options.outHeight

            if (width <= maxDim && height <= maxDim) {
                return imageBytes
            }

            val scale = Math.min(maxDim.toFloat() / width, maxDim.toFloat() / height)
            val targetWidth = (width * scale).toInt()
            val targetHeight = (height * scale).toInt()

            options.inJustDecodeBounds = false
            // Find appropriate inSampleSize to save memory during decode
            var sampleSize = 1
            while (width / (sampleSize * 2) >= targetWidth && height / (sampleSize * 2) >= targetHeight) {
                sampleSize *= 2
            }
            options.inSampleSize = sampleSize

            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, options) ?: return imageBytes
            val scaledBitmap = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaledBitmap != bitmap) {
                bitmap.recycle()
            }
            val outStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 60, outStream)
            val result = outStream.toByteArray()
            scaledBitmap.recycle()
            result
        } catch (e: Exception) {
            Log.e("RAGService", "Failed to resize image: ${e.message}")
            imageBytes
        }
    }

    /**
     * Fast variant: accepts pre-identified food terms (skips the AI term-extraction call)
     * and fetches USDA/FatSecret for all terms in parallel using a coroutine TaskGroup (async/awaitAll).
     */
    suspend fun performRagFast(
        terms: List<String>,
        prefs: PreferencesStore
    ): String = coroutineScope {
        val usdaKey = prefs.usdaApiKey.first()
        val fsId = prefs.fatsecretClientId.first()
        val fsSec = prefs.fatsecretClientSecret.first()

        // Launch all searches in parallel
        val deferredList = mutableListOf<kotlinx.coroutines.Deferred<String>>()
        for (term in terms.take(3)) {
            deferredList.add(async(Dispatchers.IO) {
                UsdaService.search(term, usdaKey)
            })
            if (fsId.isNotEmpty() && fsSec.isNotEmpty()) {
                deferredList.add(async(Dispatchers.IO) {
                    FatSecretService.search(term, fsId, fsSec)
                })
            }
        }

        val dbResults = deferredList.awaitAll()
        val sb = StringBuilder()
        dbResults.forEach {
            if (it.isNotEmpty()) sb.append(it)
        }

        // Local Personal history matches (no network, very fast)
        val userHistory = prefs.foodEntries.first()
        val historyMatches = mutableListOf<String>()
        for (term in terms) {
            val matches = userHistory.filter { it.name.contains(term, ignoreCase = true) }
            if (matches.isNotEmpty()) {
                val grouped = matches.groupBy { it.name.lowercase() }
                for ((name, entryList) in grouped.entries.take(2)) {
                    val count = entryList.size
                    val avgCal = entryList.map { it.calories }.average().toInt()
                    val avgProt = entryList.map { it.protein }.average()
                    val avgCarb = entryList.map { it.carbs }.average()
                    val avgFat = entryList.map { it.fat }.average()
                    val avgSize = entryList.mapNotNull { it.servingSizeGrams }.average().let { if (it.isNaN()) null else it }
                    val emoji = entryList.firstOrNull { !it.emoji.isNullOrBlank() }?.emoji ?: "🍽️"
                    val sizeStr = if (avgSize != null) ", serving size: %.1f g".format(avgSize) else ""
                    
                    historyMatches.add("- $emoji $name: $avgCal kcal, P: %.1f g, C: %.1f g, F: %.1f g$sizeStr (Logged $count time${if (count > 1) "s" else ""})".format(avgProt, avgCarb, avgFat))
                }
            }
        }

        val historyContext = if (historyMatches.isNotEmpty()) {
            "\n\n### User's Log History:\n" +
            "The user has previously logged the following matching items. If the food in the photo/description matches these, strongly bias your estimates towards these values for personalization:\n" +
            historyMatches.joinToString("\n")
        } else {
            ""
        }

        val result = sb.toString()
        val baseRag = if (result.isNotEmpty()) {
            "\n\nHere is background nutritional data from databases to make your estimate highly accurate. Please align your results with these factual values where applicable:\n$result"
        } else {
            ""
        }

        baseRag + historyContext
    }

    /**
     * Build RAG context from databases. Returns a markdown prompt inject string.
     */
    suspend fun performRag(
        description: String,
        prefs: PreferencesStore,
        keyStore: KeyStore,
        foodAnalysis: FoodAnalysisService
    ): String {
        val terms = extractSearchTerms(description, prefs, keyStore, foodAnalysis)
        return performRagFast(terms, prefs)
    }

    /**
     * Step 1 of RAG on food photo: Identifies food names present in the photo.
     */
    suspend fun identifyImageFoods(
        imageBytes: ByteArray,
        foodAnalysis: FoodAnalysisService
    ): List<String> {
        try {
            val prompt = """
                Identify the individual food items/dishes in this image.
                Return ONLY a JSON array of strings (e.g. ["pepperoni pizza", "greek salad"]). No markdown, no explanation.
            """.trimIndent()
            
            // Downscale image to max 512px side for fast network transmission (we only need text names)
            val optimizedBytes = resizeImage(imageBytes, 512)
            val raw = foodAnalysis.callProviderInternal(prompt, optimizedBytes)
            val clean = raw.replace(Regex("```json\\s*"), "")
                .replace(Regex("```\\s*"), "").trim()
            val array = Json.parseToJsonElement(clean).jsonArray
            return array.map { it.jsonPrimitive.content }
        } catch (e: Exception) {
            Log.w("RAGService", "Failed to identify image foods: ${e.message}")
            return emptyList()
        }
    }

}
