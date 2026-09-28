package com.hectorta.chiefmunch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.hectorta.chiefmunch.ui.navigation.ChiefMunchNavHost
import com.hectorta.chiefmunch.ui.theme.AppThemeColor
import com.hectorta.chiefmunch.ui.theme.ChiefMunchTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

open class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Dev flag: adb shell am start … --ez reset_onboarding true
        // Debug-only: MainActivity is exported, so these intent extras are reachable
        // via adb on any installed build. They must never be live in release.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("reset_onboarding", false) == true) {
            runBlocking { (application as ChiefMunchApp).container.prefs.setOnboardingCompleted(false) }
            intent.removeExtra("reset_onboarding")
        }

        val container = (application as ChiefMunchApp).container

        // Sync offline queue on startup and network available
        lifecycleScope.launch {
            container.foodAnalysis.syncOfflineQueue(container.foodRepository)
        }
        val connectivityManager = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val networkRequest = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(networkRequest, object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                super.onAvailable(network)
                lifecycleScope.launch {
                    container.foodAnalysis.syncOfflineQueue(container.foodRepository)
                }
            }
        })

        // Dev seeders (same adb interface as upstream for muscle-memory):
        // adb shell am start … --ez seed_test_data true
        // adb shell am start … --ez seed_body_metrics true
        // adb shell am start … --ez restore_real_data true
        // Debug-only — seedYear() and restore() overwrite the user's real food log.
        if (BuildConfig.DEBUG) {
            if (intent?.getBooleanExtra("seed_test_data", false) == true) {
                runBlocking { container.testDataSeeder.seedYear() }
                intent.removeExtra("seed_test_data")
            }
            if (intent?.getBooleanExtra("seed_body_metrics", false) == true) {
                runBlocking { container.testDataSeeder.seedBodyMetrics() }
                intent.removeExtra("seed_body_metrics")
            }
            if (intent?.getBooleanExtra("restore_real_data", false) == true) {
                runBlocking { container.testDataSeeder.restore() }
                intent.removeExtra("restore_real_data")
            }
            // Set today's AI usage, so the daily limits can be tried on an emulator
            // without spending real AI calls to reach them:
            //   adb shell am start … --ei ai_scans_used 3 --ei ai_coach_used 5
            val scans = intent?.getIntExtra("ai_scans_used", -1) ?: -1
            val coach = intent?.getIntExtra("ai_coach_used", -1) ?: -1
            if (scans >= 0 || coach >= 0) {
                runBlocking {
                    container.prefs.setAiUsageToday(scans.coerceAtLeast(0), coach.coerceAtLeast(0))
                }
                intent?.removeExtra("ai_scans_used")
                intent?.removeExtra("ai_coach_used")
            }
        }

        val startOnboarding = runBlocking { !container.prefs.hasCompletedOnboarding.first() }
        val initialAppearance = runBlocking { container.prefs.appearanceMode.first() }
        val initialThemeColorKey = runBlocking { container.prefs.appThemeColor.first() }

        // Hold splash until profile is loaded — avoids goal-number flash on Home.
        var contentReady = startOnboarding
        splashScreen.setKeepOnScreenCondition { !contentReady }
        if (!startOnboarding) {
            lifecycleScope.launch {
                container.profileRepository.profile.first { it != null }
                contentReady = true
            }
        }

        setContent {
            val appearance by container.prefs.appearanceMode.collectAsState(initial = initialAppearance)
            val themeColorKey by container.prefs.appThemeColor.collectAsState(initial = initialThemeColorKey)
            val themeColor = AppThemeColor.fromKey(themeColorKey)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (appearance) {
                "light" -> false
                "dark" -> true
                else -> systemDark
            }
            ChiefMunchTheme(darkTheme = darkTheme, themeColor = themeColor) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ChiefMunchNavHost(container = container, startOnboarding = startOnboarding)
                }
            }
        }
    }
}
