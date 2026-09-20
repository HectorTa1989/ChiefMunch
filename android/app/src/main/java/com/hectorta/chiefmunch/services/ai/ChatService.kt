package com.hectorta.chiefmunch.services.ai

import com.hectorta.chiefmunch.billing.AiRequestKind
import com.hectorta.chiefmunch.billing.AiTier
import com.hectorta.chiefmunch.billing.EntitlementGate
import com.hectorta.chiefmunch.billing.ProxyAuthInterceptor
import com.hectorta.chiefmunch.billing.ServerQuotaException
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import kotlin.coroutines.cancellation.CancellationException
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
    private val health: HealthConnectManager,
    private val entitlements: EntitlementGate,
    proxyAuth: okhttp3.Interceptor
) {
    private companion object {
        const val PROXY_GEMINI_BASE = "https://chiefmunch-email-worker.hectorta1989.workers.dev/proxy"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(proxyAuth)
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
    ): ChatMessage = entitlements.metered(AiRequestKind.COACH) {
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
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

        val content = route(recent, dynamicPrompt)

        ChatMessage(
            id        = UUID.randomUUID(),
            role      = ChatMessage.Role.ASSISTANT,
            content   = content,
            timestamp = Instant.now()
        )
      }
    }

    /**
     * Where a coach message goes.
     *
     * BYOK: the user's provider only, with no fallback to our proxy. Falling
     * back would spend our budget on someone who opted out of it — and would
     * turn a junk API key into free, unmetered coaching.
     *
     * Otherwise our keys: Plus tries Gemini 2.5 Flash first, free tries the
     * cheaper Cloudflare route first, and each falls back to the other.
     */
    private suspend fun route(recent: List<ChatMessage>, systemPrompt: String): String {
        val own = entitlements.ownProvider()
        if (own != null) {
            val model = prefs.selectedAIModel.first()
                ?.takeIf { it.isNotBlank() && (own.models.isEmpty() || it in own.models) }
                ?: own.models.firstOrNull()
                ?: "gemini-2.5-flash"
            val (baseUrl, singleKey) = keyStore.resolveBaseUrlAndKey(own)
            val keys = keyStore.apiKeys(own).ifEmpty { listOfNotNull(singleKey) }
            if (keys.isEmpty()) {
                return dispatchTo(own, baseUrl, model, null, recent, systemPrompt)
            }
            return withKeyRotation(
                keys = keys,
                startIndex = keyStore.preferredKeyIndex(own),
                onKeyWorked = { keyStore.setPreferredKeyIndex(own, it) }
            ) { key ->
                dispatchTo(own, baseUrl, model, key, recent, systemPrompt)
            }
        }

        val gemini = { callGemini(PROXY_GEMINI_BASE, "gemini-2.5-flash", null, recent, systemPrompt) }
        val cloudflare = { callCloudflareChat(recent, systemPrompt) }
        val (first, fallback) =
            if (entitlements.tier() == AiTier.PLUS) gemini to cloudflare else cloudflare to gemini

        return try {
            first()
        } catch (e: ServerQuotaException) {
            throw e // one budget covers both routes, so the fallback would be refused too
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ChatService", "Primary coach route failed; trying fallback", e)
            fallback()
        }
    }

    private fun dispatchTo(
        provider: AIProvider,
        baseUrl: String,
        model: String,
        apiKey: String?,
        msgs: List<ChatMessage>,
        systemPrompt: String
    ): String = when (provider) {
        AIProvider.ANTHROPIC -> callAnthropic(baseUrl, model, apiKey ?: error("No Anthropic key"), msgs, systemPrompt)
        AIProvider.GEMINI    -> callGemini(baseUrl, model, apiKey, msgs, systemPrompt)
        else                 -> callOpenAICompat(baseUrl, provider, model, apiKey, msgs, systemPrompt)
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
        // Out of quota on our proxy. Host-scoped: a BYOK provider's own 402
        // (e.g. an empty OpenRouter balance) is not our paywall's business.
        if (resp.code == 402 && resp.request.url.host == ProxyAuthInterceptor.PROXY_HOST) {
            throw ServerQuotaException.fromBody(text)
        }
        if (!resp.isSuccessful) throw ProviderHttpException(resp.code, text)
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
