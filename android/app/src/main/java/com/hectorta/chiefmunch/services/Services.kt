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
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.WidgetSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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

class TestDataSeeder(private val container: AppContainer) {
    suspend fun seedYear()        { /* generate 1 year of test entries */ }
    suspend fun seedBodyMetrics() { /* generate weight + body fat data */ }
    suspend fun restore()         { /* restore from test backup JSON */ }
}

// ─────────────────────────────────────────────────────────────
// PreferencesStore extension — missing methods referenced elsewhere
// ─────────────────────────────────────────────────────────────

fun PreferencesStore.setHealthConnectEnabled(v: Boolean) { /* add key to PreferencesStore */ }
