package com.hectorta.chiefmunch.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.hectorta.chiefmunch.models.*
import com.hectorta.chiefmunch.ui.theme.AppThemeColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

val Context.chiefMunchDataStore by preferencesDataStore(name = "chiefmunch_prefs")

/** Today's AI request counts, used by the free-tier daily quota. */
data class AiUsage(val scans: Int, val coach: Int)

/**
 * Single DataStore wrapper for all ChiefMunch user state.
 * Ported from fud-ai PreferencesStore (MIT). Logic unchanged — only package names updated.
 */
class PreferencesStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val ds get() = context.chiefMunchDataStore

    // ── Onboarding ──────────────────────────────────────────────────────
    val hasCompletedOnboarding: Flow<Boolean> = ds.data.map { it[Keys.ONBOARDING_COMPLETED] ?: false }
    suspend fun setOnboardingCompleted(v: Boolean) { ds.edit { it[Keys.ONBOARDING_COMPLETED] = v } }

    // ── User profile ─────────────────────────────────────────────────────
    val userProfile: Flow<UserProfile?> = ds.data.map { prefs ->
        prefs[Keys.USER_PROFILE]?.let { runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull() }
    }
    suspend fun setUserProfile(p: UserProfile) {
        ds.edit { it[Keys.USER_PROFILE] = json.encodeToString(UserProfile.serializer(), p) }
    }

    // ── Appearance ───────────────────────────────────────────────────────
    val appearanceMode: Flow<String>      = ds.data.map { it[Keys.APPEARANCE_MODE] ?: "system" }
    suspend fun setAppearanceMode(v: String) { ds.edit { it[Keys.APPEARANCE_MODE] = v } }

    val appThemeColor: Flow<String>       = ds.data.map { it[Keys.APP_THEME_COLOR] ?: AppThemeColor.DEFAULT_KEY }
    suspend fun setAppThemeColor(v: String) { ds.edit { it[Keys.APP_THEME_COLOR] = v } }

    val useMetric: Flow<Boolean>          = ds.data.map { it[Keys.USE_METRIC] ?: true }
    suspend fun setUseMetric(v: Boolean)  { ds.edit { it[Keys.USE_METRIC] = v } }

    // ── Notifications ────────────────────────────────────────────────────
    val notificationsEnabled: Flow<Boolean>       = ds.data.map { it[Keys.NOTIFICATIONS_ENABLED] ?: false }
    suspend fun setNotificationsEnabled(v: Boolean) { ds.edit { it[Keys.NOTIFICATIONS_ENABLED] = v } }

    val streakReminderEnabled: Flow<Boolean>      = ds.data.map { it[Keys.STREAK_ENABLED] ?: false }
    suspend fun setStreakReminderEnabled(v: Boolean) { ds.edit { it[Keys.STREAK_ENABLED] = v } }

    val streakReminderHour: Flow<Int>             = ds.data.map { it[Keys.STREAK_HOUR] ?: 19 }
    suspend fun setStreakReminderHour(v: Int)      { ds.edit { it[Keys.STREAK_HOUR] = v } }

    val streakReminderMinute: Flow<Int>           = ds.data.map { it[Keys.STREAK_MINUTE] ?: 0 }
    suspend fun setStreakReminderMinute(v: Int)    { ds.edit { it[Keys.STREAK_MINUTE] = v } }

    val dailySummaryEnabled: Flow<Boolean>        = ds.data.map { it[Keys.DAILY_ENABLED] ?: false }
    suspend fun setDailySummaryEnabled(v: Boolean){ ds.edit { it[Keys.DAILY_ENABLED] = v } }

    val dailySummaryHour: Flow<Int>               = ds.data.map { it[Keys.DAILY_HOUR] ?: 21 }
    suspend fun setDailySummaryHour(v: Int)       { ds.edit { it[Keys.DAILY_HOUR] = v } }

    val dailySummaryMinute: Flow<Int>             = ds.data.map { it[Keys.DAILY_MINUTE] ?: 0 }
    suspend fun setDailySummaryMinute(v: Int)     { ds.edit { it[Keys.DAILY_MINUTE] = v } }

    val weightReminderEnabled: Flow<Boolean>      = ds.data.map { it[Keys.WEIGHT_REMINDER_ENABLED] ?: false }
    suspend fun setWeightReminderEnabled(v: Boolean) { ds.edit { it[Keys.WEIGHT_REMINDER_ENABLED] = v } }

    val bodyFatReminderEnabled: Flow<Boolean>     = ds.data.map { it[Keys.BODY_FAT_REMINDER_ENABLED] ?: false }
    suspend fun setBodyFatReminderEnabled(v: Boolean) { ds.edit { it[Keys.BODY_FAT_REMINDER_ENABLED] = v } }

    // ── AI provider ──────────────────────────────────────────────────────
    val selectedAIProvider: Flow<String?> = ds.data.map { it[Keys.SELECTED_AI_PROVIDER] }
    suspend fun setSelectedAIProvider(v: String) { ds.edit { it[Keys.SELECTED_AI_PROVIDER] = v } }

    val selectedAIModel: Flow<String?>    = ds.data.map { it[Keys.SELECTED_AI_MODEL] }
    suspend fun setSelectedAIModel(v: String)    { ds.edit { it[Keys.SELECTED_AI_MODEL] = v } }

    val userContext: Flow<String>         = ds.data.map { it[Keys.USER_CONTEXT] ?: "" }
    suspend fun setUserContext(v: String) { ds.edit { it[Keys.USER_CONTEXT] = v } }

    val aiFallbackEnabled: Flow<Boolean>  = ds.data.map { it[Keys.FALLBACK_ENABLED] ?: false }
    suspend fun setAiFallbackEnabled(v: Boolean) { ds.edit { it[Keys.FALLBACK_ENABLED] = v } }

    val selectedFallbackProvider: Flow<String?> = ds.data.map { it[Keys.FALLBACK_PROVIDER] }
    suspend fun setSelectedFallbackProvider(v: String) { ds.edit { it[Keys.FALLBACK_PROVIDER] = v } }

    val selectedFallbackModel: Flow<String?>    = ds.data.map { it[Keys.FALLBACK_MODEL] }
    suspend fun setSelectedFallbackModel(v: String) { ds.edit { it[Keys.FALLBACK_MODEL] = v } }

    // ── Speech ───────────────────────────────────────────────────────────
    val selectedSpeechProvider: Flow<String?> = ds.data.map { it[Keys.SELECTED_SPEECH_PROVIDER] }
    suspend fun setSelectedSpeechProvider(v: String) { ds.edit { it[Keys.SELECTED_SPEECH_PROVIDER] = v } }

    // ── Food log ─────────────────────────────────────────────────────────
    val foodEntries: Flow<List<FoodEntry>> = ds.data.map { prefs ->
        prefs[Keys.FOOD_ENTRIES]?.let {
            runCatching { json.decodeFromString(ListSerializer(FoodEntry.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setFoodEntries(entries: List<FoodEntry>) {
        ds.edit { it[Keys.FOOD_ENTRIES] = json.encodeToString(ListSerializer(FoodEntry.serializer()), entries) }
    }

    val favoriteKeys: Flow<Set<String>> = ds.data.map { prefs ->
        prefs[Keys.FAVORITE_KEYS]?.let {
            runCatching { json.decodeFromString(SetSerializer(String.serializer()), it) }.getOrNull()
        } ?: emptySet()
    }
    suspend fun setFavoriteKeys(keys: Set<String>) {
        ds.edit { it[Keys.FAVORITE_KEYS] = json.encodeToString(SetSerializer(String.serializer()), keys) }
    }

    val foodLogSortOrder: Flow<String?> = ds.data.map { it[Keys.FOOD_LOG_SORT_ORDER] }
    suspend fun setFoodLogSortOrder(v: String) { ds.edit { it[Keys.FOOD_LOG_SORT_ORDER] = v } }

    val preferGramsByDefault: Flow<Boolean> = ds.data.map { it[Keys.PREFER_GRAMS_BY_DEFAULT] ?: false }
    suspend fun setPreferGramsByDefault(v: Boolean) { ds.edit { it[Keys.PREFER_GRAMS_BY_DEFAULT] = v } }

    // ── Weight ───────────────────────────────────────────────────────────
    val weightEntries: Flow<List<WeightEntry>> = ds.data.map { prefs ->
        prefs[Keys.WEIGHT_ENTRIES]?.let {
            runCatching { json.decodeFromString(ListSerializer(WeightEntry.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setWeightEntries(entries: List<WeightEntry>) {
        ds.edit { it[Keys.WEIGHT_ENTRIES] = json.encodeToString(ListSerializer(WeightEntry.serializer()), entries) }
    }

    // ── Body fat ─────────────────────────────────────────────────────────
    val bodyFatEntries: Flow<List<BodyFatEntry>> = ds.data.map { prefs ->
        prefs[Keys.BODY_FAT_ENTRIES]?.let {
            runCatching { json.decodeFromString(ListSerializer(BodyFatEntry.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setBodyFatEntries(entries: List<BodyFatEntry>) {
        ds.edit { it[Keys.BODY_FAT_ENTRIES] = json.encodeToString(ListSerializer(BodyFatEntry.serializer()), entries) }
    }

    // ── Water Logs ────────────────────────────────────────────────────────
    val waterLogs: Flow<Map<String, Int>> = ds.data.map { prefs ->
        prefs[Keys.WATER_LOGS]?.let {
            runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
        } ?: emptyMap()
    }
    suspend fun setWaterLogs(logs: Map<String, Int>) {
        ds.edit { it[Keys.WATER_LOGS] = json.encodeToString(
            kotlinx.serialization.builtins.MapSerializer(
                String.serializer(),
                Int.serializer()
            ),
            logs
        ) }
    }

    // ── Coach chat ────────────────────────────────────────────────────────
    val chatHistory: Flow<List<ChatMessage>> = ds.data.map { prefs ->
        prefs[Keys.CHAT_HISTORY]?.let {
            runCatching { json.decodeFromString(ListSerializer(ChatMessage.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setChatHistory(h: List<ChatMessage>) {
        ds.edit { it[Keys.CHAT_HISTORY] = json.encodeToString(ListSerializer(ChatMessage.serializer()), h) }
    }

    // ── Widget snapshot ──────────────────────────────────────────────────
    val widgetSnapshot: Flow<WidgetSnapshot?> = ds.data.map { prefs ->
        prefs[Keys.WIDGET_SNAPSHOT]?.let {
            runCatching { json.decodeFromString<WidgetSnapshot>(it) }.getOrNull()
        }
    }
    suspend fun setWidgetSnapshot(s: WidgetSnapshot) {
        ds.edit { it[Keys.WIDGET_SNAPSHOT] = json.encodeToString(WidgetSnapshot.serializer(), s) }
    }
    suspend fun clearWidgetSnapshot() { ds.edit { it.remove(Keys.WIDGET_SNAPSHOT) } }

    // ── Health Connect ────────────────────────────────────────────────────────
    val healthConnectEnabled: Flow<Boolean>       = ds.data.map { it[Keys.HEALTH_CONNECT_ENABLED] ?: false }
    suspend fun setHealthConnectEnabled(v: Boolean) { ds.edit { it[Keys.HEALTH_CONNECT_ENABLED] = v } }

    // ── Feature 3: No-Guilt Weekly Rolling Goals ──────────────────────────
    val weeklyRollingEnabled: Flow<Boolean>       = ds.data.map { it[Keys.WEEKLY_ROLLING_ENABLED] ?: false }
    suspend fun setWeeklyRollingEnabled(v: Boolean) { ds.edit { it[Keys.WEEKLY_ROLLING_ENABLED] = v } }

    // ── Feature 4: Zero-UI Email Ingestion ────────────────────────────────
    val emailSyncToken: Flow<String?>             = ds.data.map { it[Keys.EMAIL_SYNC_TOKEN] }
    suspend fun setEmailSyncToken(v: String)       { ds.edit { it[Keys.EMAIL_SYNC_TOKEN] = v } }

    // ── Nutrient Database Keys ───────────────────────────────────────────
    val usdaApiKey: Flow<String>                  = ds.data.map { it[Keys.USDA_API_KEY] ?: "DEMO_KEY" }
    suspend fun setUsdaApiKey(v: String)          { ds.edit { it[Keys.USDA_API_KEY] = v } }

    val fatsecretClientId: Flow<String>           = ds.data.map { it[Keys.FATSECRET_CLIENT_ID] ?: "" }
    suspend fun setFatsecretClientId(v: String)   { ds.edit { it[Keys.FATSECRET_CLIENT_ID] = v } }

    val fatsecretClientSecret: Flow<String>       = ds.data.map { it[Keys.FATSECRET_CLIENT_SECRET] ?: "" }
    suspend fun setFatsecretClientSecret(v: String) { ds.edit { it[Keys.FATSECRET_CLIENT_SECRET] = v } }

    // ── Custom Foods ─────────────────────────────────────────────────────────
    val customFoods: Flow<List<FoodEntry>> = ds.data.map { prefs ->
        prefs[Keys.CUSTOM_FOODS]?.let {
            runCatching { json.decodeFromString(ListSerializer(FoodEntry.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setCustomFoods(entries: List<FoodEntry>) {
        ds.edit { it[Keys.CUSTOM_FOODS] = json.encodeToString(ListSerializer(FoodEntry.serializer()), entries) }
    }

    // ── Exercise Logs ─────────────────────────────────────────────────────────
    val exerciseLogs: Flow<List<ExerciseEntry>> = ds.data.map { prefs ->
        prefs[Keys.EXERCISE_LOGS]?.let {
            runCatching { json.decodeFromString(ListSerializer(ExerciseEntry.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setExerciseLogs(entries: List<ExerciseEntry>) {
        ds.edit { it[Keys.EXERCISE_LOGS] = json.encodeToString(ListSerializer(ExerciseEntry.serializer()), entries) }
    }

    val syncQueue: Flow<List<SyncQueueItem>> = ds.data.map { prefs ->
        prefs[Keys.SYNC_QUEUE]?.let {
            runCatching { json.decodeFromString(ListSerializer(SyncQueueItem.serializer()), it) }.getOrNull()
        } ?: emptyList()
    }
    suspend fun setSyncQueue(items: List<SyncQueueItem>) {
        ds.edit { it[Keys.SYNC_QUEUE] = json.encodeToString(ListSerializer(SyncQueueItem.serializer()), items) }
    }

    // ── AI usage quota ───────────────────────────────────────────────────
    // Counters are stamped with the local date they belong to and roll over
    // implicitly: a stamp older than [today] reads as zero. That avoids
    // needing a scheduled midnight reset.

    /** Today's usage, or zeroes when the stored counters belong to an earlier day. */
    suspend fun aiUsageToday(today: String): AiUsage {
        val p = ds.data.first()
        if (p[Keys.AI_USAGE_DATE] != today) return AiUsage(0, 0)
        return AiUsage(p[Keys.AI_SCANS_USED] ?: 0, p[Keys.AI_COACH_USED] ?: 0)
    }

    /**
     * Put today's counters at exactly these values. Only for testing the daily
     * limits on an emulator; the app itself only ever counts up through
     * [recordAiUsage].
     */
    suspend fun setAiUsageToday(scans: Int, coach: Int) {
        val today = java.time.LocalDate.now().toString()
        ds.edit { p ->
            p[Keys.AI_USAGE_DATE] = today
            p[Keys.AI_SCANS_USED] = scans
            p[Keys.AI_COACH_USED] = coach
        }
    }

    /**
     * Roll the counters over to [today] if needed, add [scans]/[coach], and
     * return the post-increment usage. The whole read-modify-write happens
     * inside a single DataStore transaction so concurrent requests can't
     * both read the same pre-increment value.
     */
    suspend fun recordAiUsage(today: String, scans: Int = 0, coach: Int = 0): AiUsage {
        var result = AiUsage(0, 0)
        ds.edit { p ->
            val sameDay = p[Keys.AI_USAGE_DATE] == today
            val newScans = (if (sameDay) p[Keys.AI_SCANS_USED] ?: 0 else 0) + scans
            val newCoach = (if (sameDay) p[Keys.AI_COACH_USED] ?: 0 else 0) + coach
            p[Keys.AI_USAGE_DATE]  = today
            p[Keys.AI_SCANS_USED]  = newScans
            p[Keys.AI_COACH_USED]  = newCoach
            result = AiUsage(newScans, newCoach)
        }
        return result
    }

    // ── Wipe ─────────────────────────────────────────────────────────────────
    suspend fun clearAll() { ds.edit { it.clear() } }

    // ── Keys ─────────────────────────────────────────────────────────────
    private object Keys {
        val USER_PROFILE                  = stringPreferencesKey("userProfile")
        val ONBOARDING_COMPLETED          = booleanPreferencesKey("hasCompletedOnboarding")
        val NOTIFICATIONS_ENABLED         = booleanPreferencesKey("notificationsEnabled")
        val STREAK_ENABLED                = booleanPreferencesKey("streakReminderEnabled")
        val STREAK_HOUR                   = intPreferencesKey("streakReminderHour")
        val STREAK_MINUTE                 = intPreferencesKey("streakReminderMinute")
        val DAILY_ENABLED                 = booleanPreferencesKey("dailySummaryEnabled")
        val DAILY_HOUR                    = intPreferencesKey("dailySummaryHour")
        val DAILY_MINUTE                  = intPreferencesKey("dailySummaryMinute")
        val WEIGHT_REMINDER_ENABLED       = booleanPreferencesKey("weightReminderEnabled")
        val BODY_FAT_REMINDER_ENABLED     = booleanPreferencesKey("bodyFatReminderEnabled")
        val HEALTH_CONNECT_ENABLED        = booleanPreferencesKey("healthConnectEnabled")
        val WEEKLY_ROLLING_ENABLED        = booleanPreferencesKey("weeklyRollingGoalEnabled")
        val USE_METRIC                    = booleanPreferencesKey("useMetric")
        val PREFER_GRAMS_BY_DEFAULT       = booleanPreferencesKey("foodMeasurementPreferGramsByDefault")
        val APPEARANCE_MODE               = stringPreferencesKey("appearanceMode")
        val APP_THEME_COLOR               = stringPreferencesKey("appThemeColor")
        val FOOD_LOG_SORT_ORDER           = stringPreferencesKey("foodLogSortOrder")
        val SELECTED_AI_PROVIDER          = stringPreferencesKey("selectedAIProvider")
        val SELECTED_AI_MODEL             = stringPreferencesKey("selectedAIModel")
        val USER_CONTEXT                  = stringPreferencesKey("userContext")
        val FALLBACK_ENABLED              = booleanPreferencesKey("aiFallbackEnabled")
        val FALLBACK_PROVIDER             = stringPreferencesKey("selectedFallbackAIProvider")
        val FALLBACK_MODEL                = stringPreferencesKey("selectedFallbackAIModel")
        val SELECTED_SPEECH_PROVIDER      = stringPreferencesKey("selectedSpeechProvider")
        val FOOD_ENTRIES                  = stringPreferencesKey("foodEntries")
        val FAVORITE_KEYS                 = stringPreferencesKey("favorites")
        val WEIGHT_ENTRIES                = stringPreferencesKey("weightEntries")
        val BODY_FAT_ENTRIES              = stringPreferencesKey("bodyFatEntries")
        val WATER_LOGS                    = stringPreferencesKey("waterLogs")
        val CHAT_HISTORY                  = stringPreferencesKey("coachChatHistory")
        val WIDGET_SNAPSHOT               = stringPreferencesKey("widget_snapshot_v1")
        val EMAIL_SYNC_TOKEN              = stringPreferencesKey("emailSyncToken")
        val USDA_API_KEY                  = stringPreferencesKey("usdaApiKey")
        val FATSECRET_CLIENT_ID           = stringPreferencesKey("fatsecretClientId")
        val FATSECRET_CLIENT_SECRET       = stringPreferencesKey("fatsecretClientSecret")
        val CUSTOM_FOODS                  = stringPreferencesKey("customFoods")
        val EXERCISE_LOGS                 = stringPreferencesKey("exerciseLogs")
        val SYNC_QUEUE                    = stringPreferencesKey("syncQueue")
        val AI_USAGE_DATE                 = stringPreferencesKey("aiUsageDate")
        val AI_SCANS_USED                 = intPreferencesKey("aiScansUsedToday")
        val AI_COACH_USED                 = intPreferencesKey("aiCoachUsedToday")
    }
}
