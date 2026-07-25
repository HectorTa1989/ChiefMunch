package com.hectorta.chiefmunch.data

import com.hectorta.chiefmunch.models.*
import com.hectorta.chiefmunch.services.health.HealthConnectManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.serialization.json.*

// ─────────────────────────────────────────────────────────────
// ProfileRepository
// ─────────────────────────────────────────────────────────────

class ProfileRepository(private val prefs: PreferencesStore) {
    val profile: Flow<UserProfile?> = prefs.userProfile

    suspend fun save(profile: UserProfile) = prefs.setUserProfile(profile)
    suspend fun current(): UserProfile?    = prefs.userProfile.first()
}

// ─────────────────────────────────────────────────────────────
// FoodRepository
// ─────────────────────────────────────────────────────────────

class FoodRepository(
    private val prefs: PreferencesStore,
    private val health: HealthConnectManager? = null
) {
    val entries: Flow<List<FoodEntry>> = prefs.foodEntries
    val favoriteKeys: Flow<Set<String>> = prefs.favoriteKeys

    /** Synchronous snapshot for week-strip calorie dots — updated by HomeViewModel collector */
    var entriesSync: List<FoodEntry> = emptyList()

    fun entriesForDate(date: LocalDate): Flow<List<FoodEntry>> = entries.map { list ->
        list.filter { it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() == date }
            .sortedByDescending { it.timestamp }
    }

    suspend fun addEntry(entry: FoodEntry) {
        val current = prefs.foodEntries.first()
        prefs.setFoodEntries(current + entry)
        health?.writeNutrition(entry)
    }

    suspend fun updateEntry(entry: FoodEntry) {
        val current = prefs.foodEntries.first().toMutableList()
        val idx = current.indexOfFirst { it.id == entry.id }
        if (idx >= 0) {
            current[idx] = entry
            prefs.setFoodEntries(current)
            health?.updateNutrition(entry)
        }
    }

    suspend fun delete(entry: FoodEntry) {
        val current = prefs.foodEntries.first()
        prefs.setFoodEntries(current.filter { it.id != entry.id })
    }

    suspend fun toggleFavorite(entry: FoodEntry) {
        val keys = prefs.favoriteKeys.first().toMutableSet()
        if (entry.favoriteKey in keys) keys.remove(entry.favoriteKey)
        else keys.add(entry.favoriteKey)
        prefs.setFavoriteKeys(keys)
    }

    suspend fun clearAll() { prefs.setFoodEntries(emptyList()) }

    // ── Feature 4: Zero-UI Email Ingestion Fetch & Sync ──────────────────

    suspend fun fetchEmailIngestedEntries(token: String): List<FoodEntry> {
        val client = OkHttpClient()
        val request = Request.Builder()
            .url("https://chiefmunch-email-worker.hectorta1989.workers.dev/fetch?token=$token")
            .build()

        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val response = client.newCall(request).execute()
                val body = response.body?.string() ?: return@withContext emptyList()
                if (!response.isSuccessful) return@withContext emptyList()

                val json = Json { ignoreUnknownKeys = true }
                val array = json.parseToJsonElement(body).jsonArray

                val newEntries = array.map { element ->
                    val obj = element.jsonObject
                    FoodEntry(
                        name             = obj["name"]?.jsonPrimitive?.content ?: "Email Logged Food",
                        calories         = obj["calories"]?.jsonPrimitive?.int ?: 0,
                        protein          = obj["protein"]?.jsonPrimitive?.double ?: 0.0,
                        carbs            = obj["carbs"]?.jsonPrimitive?.double ?: 0.0,
                        fat              = obj["fat"]?.jsonPrimitive?.double ?: 0.0,
                        emoji            = obj["emoji"]?.jsonPrimitive?.content ?: "📧",
                        sugar            = obj["sugar"]?.jsonPrimitive?.doubleOrNull,
                        fiber            = obj["fiber"]?.jsonPrimitive?.doubleOrNull,
                        sodium           = obj["sodium"]?.jsonPrimitive?.doubleOrNull,
                        servingSizeGrams = obj["servingSizeGrams"]?.jsonPrimitive?.doubleOrNull,
                        source           = FoodSource.EMAIL_INGEST,
                        mealType         = MealType.currentMeal
                    )
                }
                newEntries
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    suspend fun syncEmailIngestedEntries(token: String): Int {
        val newEntries = fetchEmailIngestedEntries(token)
        if (newEntries.isNotEmpty()) {
            newEntries.forEach { addEntry(it) }
        }
        return newEntries.size
    }
}

// ─────────────────────────────────────────────────────────────
// WeightRepository
// ─────────────────────────────────────────────────────────────

class WeightRepository(
    private val prefs: PreferencesStore,
    private val profileRepository: ProfileRepository,
    private val health: HealthConnectManager? = null
) {
    val entries: Flow<List<WeightEntry>> = prefs.weightEntries.map { it.sortedBy { e -> e.date } }
    val latest:  Flow<WeightEntry?>      = prefs.weightEntries.map { it.maxByOrNull { e -> e.date } }

    suspend fun addEntry(entry: WeightEntry) {
        val current = prefs.weightEntries.first()
        prefs.setWeightEntries(current + entry)
        // Update profile weight to latest logged
        profileRepository.current()?.let { profile ->
            profileRepository.save(profile.copy(weightKg = entry.weightKg))
        }
        health?.writeWeight(entry)
    }

    suspend fun deleteEntry(entry: WeightEntry) {
        val current = prefs.weightEntries.first()
        prefs.setWeightEntries(current.filter { it.id != entry.id })
    }

    suspend fun seedInitialWeightIfEmpty(weightKg: Double) {
        if (prefs.weightEntries.first().isNotEmpty()) return
        addEntry(WeightEntry(weightKg = weightKg))
    }
}

// ─────────────────────────────────────────────────────────────
// BodyFatRepository
// ─────────────────────────────────────────────────────────────

class BodyFatRepository(
    private val prefs: PreferencesStore,
    private val profileRepository: ProfileRepository,
    private val health: HealthConnectManager? = null
) {
    val entries: Flow<List<BodyFatEntry>> = prefs.bodyFatEntries.map { it.sortedBy { e -> e.date } }

    suspend fun addEntry(entry: BodyFatEntry) {
        val current = prefs.bodyFatEntries.first()
        prefs.setBodyFatEntries(current + entry)
        profileRepository.current()?.let { profile ->
            profileRepository.save(profile.copy(bodyFatPercentage = entry.bodyFatPercentage))
        }
    }

    suspend fun deleteEntry(entry: BodyFatEntry) {
        val current = prefs.bodyFatEntries.first()
        prefs.setBodyFatEntries(current.filter { it.id != entry.id })
    }
}

// ─────────────────────────────────────────────────────────────
// ChatRepository
// ─────────────────────────────────────────────────────────────

class ChatRepository(private val prefs: PreferencesStore) {
    val history: Flow<List<ChatMessage>> = prefs.chatHistory

    suspend fun save(messages: List<ChatMessage>) { prefs.setChatHistory(messages) }
    suspend fun clear()                           { prefs.setChatHistory(emptyList()) }
    suspend fun contextMessages(limit: Int = 20)  = prefs.chatHistory.first().takeLast(limit)
}
