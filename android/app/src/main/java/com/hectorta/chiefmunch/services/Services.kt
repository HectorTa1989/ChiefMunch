package com.hectorta.chiefmunch.services

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.data.FoodRepository
import com.hectorta.chiefmunch.data.ProfileRepository
import com.hectorta.chiefmunch.models.BodyFatEntry
import com.hectorta.chiefmunch.models.ActivityType
import com.hectorta.chiefmunch.models.ChatMessage
import com.hectorta.chiefmunch.models.ExerciseEntry
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.FoodSource
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.models.WeightEntry
import com.hectorta.chiefmunch.models.WidgetSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────
// NotificationService
// ─────────────────────────────────────────────────────────────

class NotificationService(private val context: Context) {

    companion object {
        const val CHANNEL_ID   = "chiefmunch_reminders"
        const val CHANNEL_NAME = "ChiefMunch Reminders"
        const val REQUEST_STREAK   = 1001
        const val REQUEST_SUMMARY  = 1002
        const val REQUEST_WEIGHT   = 1003
        const val REQUEST_BODY_FAT = 1004
    }

    class NotificationReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            context ?: return
            val message = intent?.getStringExtra("message") ?: "Time to log your meals!"
            val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val notif = androidx.core.app.NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("ChiefMunch")
                .setContentText(message)
                .setAutoCancel(true)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
                .build()
            nm.notify(System.currentTimeMillis().toInt(), notif)
        }
    }

    class BootReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            context ?: return
            if (intent?.action == android.content.Intent.ACTION_BOOT_COMPLETED) {
                val app = context.applicationContext as? com.hectorta.chiefmunch.ChiefMunchApp ?: return
                val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob())
                scope.launch {
                    val container = app.container
                    if (container.prefs.notificationsEnabled.first() && container.notifications.canPostNotifications()) {
                        if (container.prefs.streakReminderEnabled.first()) {
                            container.notifications.scheduleStreakReminder(
                                container.prefs.streakReminderHour.first(), container.prefs.streakReminderMinute.first()
                            )
                        }
                        if (container.prefs.dailySummaryEnabled.first()) {
                            container.notifications.scheduleDailySummary(
                                container.prefs.dailySummaryHour.first(), container.prefs.dailySummaryMinute.first()
                            )
                        }
                        if (container.prefs.weightReminderEnabled.first()) {
                            container.notifications.scheduleWeightReminder()
                        }
                        val profile = container.profileRepository.current()
                        if (container.prefs.bodyFatReminderEnabled.first() && profile?.bodyFatPercentage != null) {
                            container.notifications.scheduleBodyFatReminder()
                        }
                    }
                }
            }
        }
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun scheduleStreakReminder(hour: Int, minute: Int) {
        scheduleDailyAlarm(REQUEST_STREAK, hour, minute, "Log your meals today! 🍽️")
    }
    fun cancelStreakReminder()  { cancelAlarm(REQUEST_STREAK) }

    fun scheduleDailySummary(hour: Int, minute: Int) {
        scheduleDailyAlarm(REQUEST_SUMMARY, hour, minute, "Check your daily nutrition summary 📊")
    }
    fun cancelDailySummary()   { cancelAlarm(REQUEST_SUMMARY) }

    fun scheduleWeightReminder() {
        scheduleDailyAlarm(REQUEST_WEIGHT, 8, 0, "Don't forget to log your weight today ⚖️")
    }
    fun cancelWeightReminder() { cancelAlarm(REQUEST_WEIGHT) }

    fun scheduleBodyFatReminder() {
        scheduleDailyAlarm(REQUEST_BODY_FAT, 8, 30, "Time to log your body fat % 📏")
    }
    fun cancelBodyFatReminder() { cancelAlarm(REQUEST_BODY_FAT) }

    private fun scheduleDailyAlarm(requestCode: Int, hour: Int, minute: Int, message: String) {
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        val intent = android.content.Intent(context, NotificationReceiver::class.java).apply {
            putExtra("message", message)
            putExtra("requestCode", requestCode)
        }
        val pi = android.app.PendingIntent.getBroadcast(
            context, requestCode, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            if (before(java.util.Calendar.getInstance())) add(java.util.Calendar.DATE, 1)
        }
        am.setRepeating(android.app.AlarmManager.RTC_WAKEUP, cal.timeInMillis,
            android.app.AlarmManager.INTERVAL_DAY, pi)
    }

    private fun cancelAlarm(requestCode: Int) {
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        val pi = android.app.PendingIntent.getBroadcast(
            context, requestCode,
            android.content.Intent(context, NotificationReceiver::class.java),
            android.app.PendingIntent.FLAG_NO_CREATE or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        pi?.let { am.cancel(it) }
    }
}

// ─────────────────────────────────────────────────────────────
// FoodImageStore
// ─────────────────────────────────────────────────────────────

class FoodImageStore(private val context: Context) {

    private val imageDir: File get() {
        val dir = File(context.filesDir, "chiefmunch-food-images")
        dir.mkdirs()
        return dir
    }

    fun save(bitmap: Bitmap, filename: String = "${UUID.randomUUID()}.jpg"): String {
        val file = File(imageDir, filename)
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        return filename
    }

    fun load(filename: String): Bitmap? {
        val file = File(imageDir, filename)
        return if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun delete(filename: String) { File(imageDir, filename).delete() }
}

// ─────────────────────────────────────────────────────────────
// WidgetSnapshotWriter
// ─────────────────────────────────────────────────────────────

class WidgetSnapshotWriter(
    private val context: Context,
    private val prefs: PreferencesStore,
    private val foodRepository: FoodRepository,
    private val profileRepository: ProfileRepository
) {
    /** Observes food entries and profile — writes updated widget snapshot on every change. */
    fun observe(): Flow<Unit> = combine(
        foodRepository.entries,
        profileRepository.profile
    ) { entries, profile ->
        val today = java.time.LocalDate.now()
        val zone  = java.time.ZoneId.systemDefault()
        val caloriesToday = entries
            .filter { it.timestamp.atZone(zone).toLocalDate() == today }
            .sumOf { it.calories }
        val proteinToday = entries
            .filter { it.timestamp.atZone(zone).toLocalDate() == today }
            .sumOf { it.protein }
        val snapshot = WidgetSnapshot(
            caloriesToday = caloriesToday,
            calorieGoal   = profile?.effectiveCalories ?: 2000,
            proteinToday  = proteinToday,
            proteinGoal   = profile?.effectiveProtein  ?: 150,
            themeColorKey = "cyan"
        )
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            prefs.setWidgetSnapshot(snapshot)
            try {
                androidx.glance.appwidget.GlanceAppWidgetManager(context)
                    .getGlanceIds(com.hectorta.chiefmunch.widget.CalorieAppWidget::class.java)
                    .forEach { id ->
                        com.hectorta.chiefmunch.widget.CalorieAppWidget().update(context, id)
                    }
            } catch (_: Exception) { /* Widget may not be pinned yet */ }
            try {
                androidx.glance.appwidget.GlanceAppWidgetManager(context)
                    .getGlanceIds(com.hectorta.chiefmunch.widget.ProteinAppWidget::class.java)
                    .forEach { id ->
                        com.hectorta.chiefmunch.widget.ProteinAppWidget().update(context, id)
                    }
            } catch (_: Exception) { /* Widget may not be pinned yet */ }
        }
    }.map { }
}

// ─────────────────────────────────────────────────────────────
// TestDataSeeder (dev only — adb shell extras)
// ─────────────────────────────────────────────────────────────

/**
 * Plausible data for screenshots and manual testing, reached through the adb
 * extras in [com.hectorta.chiefmunch.MainActivity] and only on a debug build.
 *
 * Nothing here talks to the network or the AI, so it also works on an emulator
 * with no connectivity. The iOS counterpart is `ios/ChiefMunch/Debug/DemoData.swift`.
 */
class TestDataSeeder(private val container: AppContainer) {

    /** One meal in the day's pattern: name, emoji, calories and macros. */
    private data class Dish(
        val name: String, val emoji: String, val kcal: Int,
        val protein: Double, val carbs: Double, val fat: Double, val fiber: Double,
        val meal: MealType, val hour: Int, val source: FoodSource = FoodSource.SNAP_FOOD
    )

    private val menu = listOf(
        Dish("Greek yoghurt with berries", "🫐", 232, 20.0, 26.0, 5.0, 4.0, MealType.BREAKFAST, 8),
        Dish("Scrambled eggs on toast", "🍳", 348, 21.0, 28.0, 17.0, 3.0, MealType.BREAKFAST, 8),
        Dish("Porridge with banana", "🥣", 310, 11.0, 54.0, 6.0, 6.0, MealType.BREAKFAST, 7),
        Dish("Chicken rice bowl", "🍗", 562, 43.0, 61.0, 14.0, 5.0, MealType.LUNCH, 13),
        Dish("Tuna salad sandwich", "🥪", 438, 29.0, 44.0, 15.0, 4.0, MealType.LUNCH, 12),
        Dish("Lentil soup and bread", "🍲", 396, 19.0, 58.0, 9.0, 11.0, MealType.LUNCH, 13),
        Dish("Salmon, potatoes, greens", "🐟", 624, 41.0, 48.0, 27.0, 7.0, MealType.DINNER, 19),
        Dish("Beef stir-fry with noodles", "🥡", 688, 38.0, 74.0, 24.0, 6.0, MealType.DINNER, 20),
        Dish("Pasta with tomato sauce", "🍝", 592, 21.0, 92.0, 14.0, 8.0, MealType.DINNER, 19),
        Dish("Apple", "🍎", 95, 0.5, 25.0, 0.3, 4.4, MealType.SNACK, 16, FoodSource.BARCODE),
        Dish("Protein shake", "🥤", 165, 27.0, 6.0, 2.5, 1.0, MealType.SNACK, 17, FoodSource.MANUAL),
        Dish("Handful of almonds", "🌰", 172, 6.0, 6.0, 15.0, 3.5, MealType.SNACK, 15, FoodSource.TEXT_INPUT),
    )

    /** 90 days of meals, including today's up to the current hour. */
    suspend fun seedYear() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val random = Random(today.toEpochDay())      // same day, same data
        val entries = mutableListOf<FoodEntry>()

        for (dayOffset in 89 downTo 0) {
            val date = today.minusDays(dayOffset.toLong())
            // A rest day here and there, so the charts aren't suspiciously even.
            if (dayOffset != 0 && random.nextInt(14) == 0) continue

            val dishes = listOf(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER, MealType.SNACK)
                .mapNotNull { meal ->
                    val options = menu.filter { it.meal == meal }
                    if (meal == MealType.SNACK && random.nextInt(3) == 0) null
                    else options[random.nextInt(options.size)]
                }

            for ((index, dish) in dishes.withIndex()) {
                // Today's meals hang off the current time rather than the clock
                // hour, so the day looks lived-in even when it's seeded at 4am.
                val at = if (dayOffset == 0) {
                    Instant.now().minusSeconds((dishes.size - index) * 2700L)
                } else {
                    date.atTime(dish.hour, 5 + random.nextInt(50)).atZone(zone).toInstant()
                }
                val wobble = 0.9 + random.nextDouble() * 0.2
                entries += FoodEntry(
                    name = dish.name,
                    calories = (dish.kcal * wobble).toInt(),
                    protein = round1(dish.protein * wobble),
                    carbs = round1(dish.carbs * wobble),
                    fat = round1(dish.fat * wobble),
                    timestamp = at,
                    emoji = dish.emoji,
                    source = dish.source,
                    mealType = dish.meal,
                    fiber = round1(dish.fiber * wobble),
                )
            }
        }
        container.prefs.setFoodEntries(entries)
        seedWaterAndExercise(today, random)
        seedCoachConversation()
    }

    /** Water and workouts, so the daily health score reflects a normal day. */
    private suspend fun seedWaterAndExercise(today: LocalDate, random: Random) {
        val water = mutableMapOf<String, Int>()
        val workouts = mutableListOf<ExerciseEntry>()
        val zone = ZoneId.systemDefault()

        for (dayOffset in 89 downTo 0) {
            val date = today.minusDays(dayOffset.toLong())
            water[date.toString()] = 1750 + random.nextInt(5) * 250
            // Something active every second or third day.
            if (random.nextInt(3) == 0) continue
            val activity = listOf(ActivityType.RUNNING, ActivityType.GYM, ActivityType.CYCLING,
                                  ActivityType.WALKING)[random.nextInt(4)]
            val minutes = 30 + random.nextInt(4) * 10
            val at = if (dayOffset == 0) Instant.now().minusSeconds(9000)
                     else date.atTime(18, 15).atZone(zone).toInstant()
            workouts += ExerciseEntry(
                timestamp = at,
                activityType = activity.name,
                durationMinutes = minutes,
                caloriesBurned = activity.caloriesBurned(minutes, 74.0),
            )
        }
        container.prefs.setWaterLogs(water)
        container.prefs.setExerciseLogs(workouts)
    }

    /** A downward weight trend and matching body-fat readings over 90 days. */
    suspend fun seedBodyMetrics() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val random = Random(today.toEpochDay() + 1)
        val weights = mutableListOf<WeightEntry>()
        val bodyFat = mutableListOf<BodyFatEntry>()

        // 78.4 kg down to about 73.8, weighed every third day, with daily noise.
        for (dayOffset in 90 downTo 0 step 3) {
            val progress = (90 - dayOffset) / 90.0
            val kg = 78.4 - 4.6 * progress + (random.nextDouble() - 0.5) * 0.6
            val at = today.minusDays(dayOffset.toLong()).atTime(7, 30).atZone(zone).toInstant()
            weights += WeightEntry(date = at, weightKg = round1(kg))
            if (dayOffset % 15 == 0) {
                bodyFat += BodyFatEntry(date = at, bodyFatPercentage = round1(22.5 - 2.4 * progress))
            }
        }
        container.prefs.setWeightEntries(weights)
        container.prefs.setBodyFatEntries(bodyFat)
    }

    /** Remove everything the seeders wrote. */
    suspend fun restore() {
        container.prefs.setFoodEntries(emptyList())
        container.prefs.setWeightEntries(emptyList())
        container.prefs.setBodyFatEntries(emptyList())
        container.prefs.setWaterLogs(emptyMap())
        container.prefs.setExerciseLogs(emptyList())
        container.prefs.setChatHistory(emptyList())
    }

    private suspend fun seedCoachConversation() {
        val now = Instant.now()
        container.prefs.setChatHistory(
            listOf(
                ChatMessage(
                    role = ChatMessage.Role.USER,
                    content = "I've got about 700 calories left today. What should I have for dinner?",
                    timestamp = now.minusSeconds(180),
                ),
                ChatMessage(
                    role = ChatMessage.Role.ASSISTANT,
                    content = "You're close to your protein target already, so dinner doesn't have to " +
                        "carry much of it. With ~700 kcal left, salmon with potatoes and greens (around 620 kcal) " +
                        "fits comfortably and leaves room for a yoghurt later. If you'd rather eat bigger, " +
                        "swap the potatoes for extra greens and you'll save about 150 kcal.",
                    timestamp = now.minusSeconds(150),
                ),
            )
        )
    }

    private fun round1(v: Double) = Math.round(v * 10) / 10.0
}

// ─────────────────────────────────────────────────────────────
// PreferencesStore extension — missing methods referenced elsewhere
// ─────────────────────────────────────────────────────────────

fun PreferencesStore.setHealthConnectEnabled(v: Boolean) { /* add key to PreferencesStore */ }
