package com.hectorta.chiefmunch.services.ai

import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.models.AIProvider
import com.hectorta.chiefmunch.models.ChatMessage
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.WeightEntry
import com.hectorta.chiefmunch.models.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * AI coach chat service — routes conversation to the user's selected provider.
 * Keeps last 20 messages as context to manage token cost.
 * Ported from fud-ai ChatService (MIT).
 */
import com.hectorta.chiefmunch.services.health.HealthConnectManager

class ChatService(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore,
    private val health: HealthConnectManager
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val SYSTEM_PROMPT = """
        You are ChiefMunch AI Coach, a friendly and knowledgeable nutrition assistant.
        Keep responses concise (2-4 sentences unless more detail is asked for).
        Be supportive, evidence-based, and practical.
        When you don't know something, say so.
    """.trimIndent()

    suspend fun chat(
        history: List<ChatMessage>,
        foodEntries: List<FoodEntry>,
        weightLogs: List<WeightEntry>,
        profile: UserProfile?
    ): ChatMessage = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val providerName = prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.name
        val provider = runCatching {
            AIProvider.valueOf(providerName.uppercase().replace(" ", "_").replace("-", "_"))
        }.getOrDefault(AIProvider.GEMINI)
        val model  = prefs.selectedAIModel.first() ?: provider.models.firstOrNull() ?: "gemini-2.5-flash"
        val (baseUrl, apiKey) = keyStore.resolveBaseUrlAndKey(provider)
        val recent = history.takeLast(20)

        // Feature 5: read health metrics context for coach prompt refinement
        val sleepHours = health.readSleepDurationHours()
        val steps      = health.readStepsToday()
        val activeCals = health.readActiveCaloriesToday()

        val healthContext = buildString {
            if (sleepHours != null || steps != null || activeCals != null) {
                append("\n\n[Health Connect Context for Today]")
                if (sleepHours != null) append("\n- Sleep duration: %.1f hours".format(sleepHours))
                if (steps != null) append("\n- Steps: $steps")
                if (activeCals != null) append("\n- Active Calories Burned: ${activeCals.toInt()} kcal")
                append("\nIf the user asks about energy, diet, or fatigue, mention/use these metrics empathetically (e.g. recommend magnesium/sleep prep foods if sleep is low, or refueling options if steps/calories are high).")
            }
        }

        val todayCals = foodEntries.sumOf { it.calories }
        val todayProt = foodEntries.sumOf { it.protein }
        val todayCarbs = foodEntries.sumOf { it.carbs }
        val todayFat = foodEntries.sumOf { it.fat }

        val foodStr = foodEntries.joinToString("\n") { e ->
            "- ${e.name} (${e.calories} kcal, P: ${e.protein.toInt()}g, C: ${e.carbs.toInt()}g, F: ${e.fat.toInt()}g)"
        }

        val weightStr = weightLogs.takeLast(5).joinToString("\n") { e ->
            "- ${e.date}: ${e.weightKg} kg"
        }

        val dynamicPrompt = """
            You are ChiefMunch AI Coach, a friendly and knowledgeable nutrition assistant.

            [User Profile]
            - Goal: ${profile?.goal?.displayName ?: "maintain weight"}
            - Target Calories: ${profile?.effectiveCalories ?: 2000} kcal
            - Target Protein: ${profile?.effectiveProtein ?: 150}g
            - Target Carbs: ${profile?.effectiveCarbs ?: 200}g
            - Target Fat: ${profile?.effectiveFat ?: 65}g

            [Logged Food Today]
            ${foodStr.ifBlank { "(No food logged today yet)" }}
            - Total: $todayCals/${profile?.effectiveCalories ?: 2000} kcal (P: ${todayProt.toInt()}g, C: ${todayCarbs.toInt()}g, F: ${todayFat.toInt()}g)

            [Recent Weight History]
            ${weightStr.ifBlank { "(No weight logs recorded yet)" }}
            $healthContext

            Role and Instructions:
            1. Keep responses concise (2-4 sentences).
            2. Analyze the user's logged food eaten today and weight history relative to their body goal.
            3. Proactively suggest healthy food choices (e.g. high-protein snacks if protein is low, or lower calorie choices if near budget) and exercise suggestions (e.g. cardio, walking, strength training) that will help them keep up with their body goal.
            4. Be supportive, evidence-based, and practical.
        """.trimIndent()

        val content = try {
            when (provider) {
                AIProvider.ANTHROPIC -> callAnthropic(baseUrl, model, apiKey ?: error("No Anthropic key"), recent, dynamicPrompt)
                AIProvider.GEMINI    -> callGemini(baseUrl, model, apiKey, recent, dynamicPrompt)
                else                 -> callOpenAICompat(baseUrl, provider, model, apiKey, recent, dynamicPrompt)
            }
        } catch (e: Exception) {
            android.util.Log.e("ChatService", "Primary provider chat failed, falling back to Cloudflare Proxy", e)
            try {
                callCloudflareChat(recent, dynamicPrompt)
            } catch (cloudflareEx: Exception) {
                android.util.Log.e("ChatService", "Cloudflare proxy chat also failed", cloudflareEx)
                throw e
            }
        }

        ChatMessage(
            id        = UUID.randomUUID(),
            role      = ChatMessage.Role.ASSISTANT,
            content   = content,
            timestamp = Instant.now()
        )
    }

    private fun messagesToOpenAI(msgs: List<ChatMessage>, systemPrompt: String) = buildJsonArray {
        addJsonObject { put("role", "system"); put("content", systemPrompt) }
        msgs.forEach { m ->
            addJsonObject {
                put("role", if (m.isFromUser) "user" else "assistant")
                put("content", m.content)
            }
        }
    }

    private fun callOpenAICompat(baseUrl: String, provider: AIProvider, model: String, apiKey: String?, msgs: List<ChatMessage>, systemPrompt: String): String {
        val body = buildJsonObject {
            put("model", model)
            put("messages", messagesToOpenAI(msgs, systemPrompt))
            put("max_tokens", 512)
            put("temperature", 0.7)
        }
        val headers = if (apiKey != null) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val resp = post("$baseUrl/chat/completions", body.toString(), headers)
        return Json.parseToJsonElement(resp).jsonObject["choices"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            ?: "I couldn't generate a response. Please try again."
    }

    private fun callGemini(baseUrl: String, model: String, apiKey: String?, msgs: List<ChatMessage>, systemPrompt: String): String {
        val url  = if (apiKey != null) "$baseUrl/models/$model:generateContent?key=$apiKey"
                   else "$baseUrl/models/$model:generateContent"
        val contents = buildJsonArray {
            msgs.forEach { m ->
                addJsonObject {
                    put("role", if (m.isFromUser) "user" else "model")
                    putJsonArray("parts") { addJsonObject { put("text", m.content) } }
                }
            }
        }
        val body = buildJsonObject {
            put("contents", contents)
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", systemPrompt) } }
            }
        }
        val resp = post(url, body.toString(), emptyMap())
        return Json.parseToJsonElement(resp).jsonObject["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: "I couldn't generate a response. Please try again."
    }

    private fun callAnthropic(baseUrl: String, model: String, apiKey: String, msgs: List<ChatMessage>, systemPrompt: String): String {
        val messages = buildJsonArray {
            msgs.forEach { m ->
                addJsonObject {
                    put("role", if (m.isFromUser) "user" else "assistant")
                    put("content", m.content)
                }
            }
        }
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 512)
            put("system", systemPrompt)
            put("messages", messages)
        }
        val resp = post("$baseUrl/messages", body.toString(),
            mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"))
        return Json.parseToJsonElement(resp).jsonObject["content"]?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: "I couldn't generate a response. Please try again."
    }

    private fun post(url: String, body: String, extraHeaders: Map<String, String>): String {
        val req = Request.Builder().url(url)
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")
            .also { b -> extraHeaders.forEach { (k, v) -> b.header(k, v) } }
            .build()
        val resp = client.newCall(req).execute()
        val text = resp.body?.string() ?: error("Empty response")
        if (!resp.isSuccessful) error("Chat request failed ${resp.code}: $text")
        return text
    }

    private fun callCloudflareChat(msgs: List<ChatMessage>, systemPrompt: String): String {
        val url = "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy-cloudflare-ai"
        val body = buildJsonObject {
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", systemPrompt) }
                msgs.forEach { m ->
                    addJsonObject {
                        put("role", if (m.isFromUser) "user" else "assistant")
                        put("content", m.content)
                    }
                }
            }
        }
        val resp = post(url, body.toString(), emptyMap())
        val responseElement = Json.parseToJsonElement(resp).jsonObject["response"]
            ?: error("Invalid Cloudflare AI response: missing response field")
        
        return if (responseElement is JsonPrimitive) {
            responseElement.content
        } else {
            responseElement.toString()
        }
    }
}
