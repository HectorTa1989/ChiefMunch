package com.hectorta.chiefmunch

import com.hectorta.chiefmunch.billing.BillingManager
import com.hectorta.chiefmunch.billing.EntitlementGate
import com.hectorta.chiefmunch.billing.ProxyAuthInterceptor
import com.hectorta.chiefmunch.data.BodyFatRepository
import com.hectorta.chiefmunch.data.ChatRepository
import com.hectorta.chiefmunch.data.FoodRepository
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.data.ProfileRepository
import com.hectorta.chiefmunch.data.WeightRepository
import com.hectorta.chiefmunch.services.FoodImageStore
import com.hectorta.chiefmunch.services.LocationContextService
import com.hectorta.chiefmunch.services.NotificationService
import com.hectorta.chiefmunch.services.PortionSizingService
import com.hectorta.chiefmunch.services.TestDataSeeder
import com.hectorta.chiefmunch.services.WidgetSnapshotWriter
import com.hectorta.chiefmunch.services.ai.ChatService
import com.hectorta.chiefmunch.services.ai.FoodAnalysisService
import com.hectorta.chiefmunch.services.health.HealthConnectManager
import com.hectorta.chiefmunch.services.speech.SpeechService
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Application-scoped manual DI container.
 * Instantiated once in ChiefMunchApp.onCreate() and passed down via MainActivity.
 */
class AppContainer(app: android.app.Application) {
    val appContext = app.applicationContext
    val prefs      = PreferencesStore(app)
    val keyStore   = KeyStore(app)
    val imageStore = FoodImageStore(app)
    val notifications = NotificationService(app)
    val health     = HealthConnectManager(app)
    val locationContext = LocationContextService(app)
    val portionSizing = PortionSizingService()

    val profileRepository  = ProfileRepository(prefs)
    val foodRepository     = FoodRepository(prefs, health)
    val weightRepository   = WeightRepository(prefs, profileRepository, health)
    val bodyFatRepository  = BodyFatRepository(prefs, profileRepository, health)
    val chatRepository     = ChatRepository(prefs)

    /** RevenueCat facade + entitlement state. Also consulted by [entitlements]. */
    val billing    = BillingManager(app)
    val entitlements = EntitlementGate(prefs, keyStore, billing)

    /** Identifies this install to our AI proxy, which meters usage server-side. */
    private val proxyAuth = ProxyAuthInterceptor(app, billing)

    val foodAnalysis  = FoodAnalysisService(
        prefs, keyStore, entitlements,
        FoodAnalysisService.defaultClient.newBuilder().addInterceptor(proxyAuth).build()
    )
    val chatService   = ChatService(prefs, keyStore, health, entitlements, proxyAuth)
    val speechService = SpeechService(prefs, keyStore)

    val widgetSnapshotWriter = WidgetSnapshotWriter(app, prefs, foodRepository, profileRepository)
    val testDataSeeder       = TestDataSeeder(this)

    /** True while AI analysis overlay is shown — collapses bottom nav */
    val analyzingFood = MutableStateFlow(false)
}
