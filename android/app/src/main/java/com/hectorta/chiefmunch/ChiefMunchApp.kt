package com.hectorta.chiefmunch

import android.app.Application
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch

/**
 * ChiefMunch Application class.
 *
 * Holds the single [AppContainer] instance so that MainActivity and
 * any other component can access it via `(application as ChiefMunchApp).container`.
 */
class ChiefMunchApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifications.createChannels()
        container.widgetSnapshotWriter.observe().launchIn(appScope)
        initRevenueCat()

        appScope.launch {
            if (container.prefs.notificationsEnabled.first() &&
                container.notifications.canPostNotifications()
            ) {
                rearmNotifications()
            }
        }
    }

    private fun initRevenueCat() {
        val key = BuildConfig.REVENUECAT_GOOGLE_KEY
        if (key.isBlank()) {
            // No key supplied at build time (see android/local.properties).
            // Release: free tier + BYOK only. Debug: a local test store.
            container.billing.refresh()
            return
        }
        if (BuildConfig.DEBUG) Purchases.logLevel = LogLevel.DEBUG
        Purchases.configure(
            PurchasesConfiguration.Builder(this, key).build()
        )
        // Live entitlement updates + first load of plans for the paywall.
        container.billing.attachToRevenueCat()
    }

    private suspend fun rearmNotifications() {
        with(container) {
            if (prefs.streakReminderEnabled.first())
                notifications.scheduleStreakReminder(
                    prefs.streakReminderHour.first(), prefs.streakReminderMinute.first()
                )
            else notifications.cancelStreakReminder()

            if (prefs.dailySummaryEnabled.first())
                notifications.scheduleDailySummary(
                    prefs.dailySummaryHour.first(), prefs.dailySummaryMinute.first()
                )
            else notifications.cancelDailySummary()

            if (prefs.weightReminderEnabled.first())
                notifications.scheduleWeightReminder()
            else notifications.cancelWeightReminder()

            val profile = profileRepository.current()
            if (prefs.bodyFatReminderEnabled.first() && profile?.bodyFatPercentage != null)
                notifications.scheduleBodyFatReminder()
            else notifications.cancelBodyFatReminder()
        }
    }
}
