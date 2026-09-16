package com.hectorta.chiefmunch.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.services.update.AndroidUpdateChecker
import com.hectorta.chiefmunch.services.update.AndroidUpdateState
import com.hectorta.chiefmunch.ui.about.AboutScreen
import com.hectorta.chiefmunch.ui.barcode.BarcodeScanScreen
import com.hectorta.chiefmunch.ui.camera.CameraScreen
import com.hectorta.chiefmunch.ui.coach.CoachScreen
import com.hectorta.chiefmunch.ui.exercise.ExerciseScreen
import com.hectorta.chiefmunch.ui.home.HomeScreen
import com.hectorta.chiefmunch.ui.onboarding.OnboardingScreen
import com.hectorta.chiefmunch.ui.paywall.ManageSubscriptionScreen
import com.hectorta.chiefmunch.ui.paywall.PaywallScreen
import com.hectorta.chiefmunch.ui.progress.ProgressScreen
import com.hectorta.chiefmunch.ui.recent.RecentMealsScreen
import com.hectorta.chiefmunch.ui.search.FoodSearchScreen
import com.hectorta.chiefmunch.ui.settings.ApiKeyScreen
import com.hectorta.chiefmunch.ui.settings.DatabaseKeysScreen
import com.hectorta.chiefmunch.ui.settings.EmailLoggingScreen
import com.hectorta.chiefmunch.ui.settings.OptionalNutrientGoalsScreen
import com.hectorta.chiefmunch.ui.settings.SettingsScreen
import com.hectorta.chiefmunch.ui.voice.VoiceEntryScreen
import com.hectorta.chiefmunch.ui.recipe.RecipeParserScreen

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME       = "home"
    const val PROGRESS   = "progress"
    const val COACH      = "coach"
    const val SETTINGS   = "settings"
    const val OPTIONAL_NUTRIENT_GOALS = "optional_nutrient_goals"
    const val ABOUT      = "about"
    const val FOOD_SEARCH = "food_search"
    const val BARCODE_SCAN = "barcode_scan"
    const val CAMERA_SCAN = "camera_scan"
    const val VOICE_ENTRY = "voice_entry"
    const val RECENT_MEALS = "recent_meals"
    const val SETTINGS_API_KEY = "settings_apikey"
    const val SETTINGS_AI = "settings_ai"
    const val SETTINGS_PROFILE = "settings_profile"
    const val SETTINGS_EMAIL = "settings_email"
    const val SETTINGS_DATABASE_KEYS = "settings_database_keys"
    const val EXERCISE = "exercise"
    const val RECIPE_PARSER = "recipe_parser"
    const val PAYWALL = "paywall"
    const val MANAGE_SUBSCRIPTION = "manage_subscription"

    val bottomTabs = setOf(HOME, PROGRESS, COACH, SETTINGS)
}

// Screens manage their own bottom insets (and the tab bar hides during AI
// analysis), so the Scaffold's content padding is deliberately not applied.
@android.annotation.SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun ChiefMunchNavHost(
    container: AppContainer,
    startOnboarding: Boolean
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // Hide bottom bar while AI analysis overlay is active (matches iOS behaviour)
    val analyzing by container.analyzingFood.collectAsState()
    val showTabs = currentRoute in Routes.bottomTabs && !analyzing

    val context = LocalContext.current
    val currentVersion = remember(context) { AndroidUpdateChecker.currentVersion(context) }
    var updateAvailable by remember { mutableStateOf(false) }

    LaunchedEffect(currentVersion) {
        updateAvailable = AndroidUpdateChecker.check(context, currentVersion) is AndroidUpdateState.Available
    }

    // Any AI request refused for quota raises the paywall here, so individual
    // call sites (camera, voice, recipe, coach) don't each need billing logic.
    LaunchedEffect(Unit) {
        container.entitlements.paywallRequests.collect {
            if (nav.currentDestination?.route != Routes.PAYWALL) {
                nav.navigate(Routes.PAYWALL)
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (showTabs) {
                ChiefMunchBottomNavBar(
                    currentRoute = currentRoute,
                    showAboutBadge = updateAvailable,
                    onTap = { target ->
                        if (target == currentRoute) return@ChiefMunchBottomNavBar
                        if (target == Routes.HOME) {
                            nav.popBackStack(Routes.HOME, inclusive = false)
                        } else {
                            nav.navigate(target) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = nav,
                startDestination = if (startOnboarding) Routes.ONBOARDING else Routes.HOME
            ) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(container = container, onComplete = {
                        nav.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    })
                }
                composable(Routes.HOME) { HomeScreen(container = container, nav = nav) }
                composable(Routes.PROGRESS) { ProgressScreen(container = container) }
                composable(Routes.COACH) { CoachScreen(container = container) }
                composable(Routes.SETTINGS) { SettingsScreen(container = container, nav = nav) }
                composable(Routes.OPTIONAL_NUTRIENT_GOALS) {
                    OptionalNutrientGoalsScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.ABOUT) { AboutScreen(container = container) }
                composable(Routes.FOOD_SEARCH) {
                    FoodSearchScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.BARCODE_SCAN) {
                    BarcodeScanScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.CAMERA_SCAN) {
                    CameraScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.VOICE_ENTRY) {
                    VoiceEntryScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.RECENT_MEALS) {
                    RecentMealsScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(
                    route = "${Routes.SETTINGS_API_KEY}?provider={provider}",
                    arguments = listOf(androidx.navigation.navArgument("provider") {
                        type = androidx.navigation.NavType.StringType
                        nullable = true
                        defaultValue = null
                    })
                ) { backStackEntry ->
                    val providerStr = backStackEntry.arguments?.getString("provider")
                    ApiKeyScreen(container = container, targetProvider = providerStr, onBack = { nav.popBackStack() })
                }
                // settings_ai and settings_profile currently redirect back to main Settings
                // until dedicated screens are built
                composable(Routes.SETTINGS_AI) {
                    SettingsScreen(container = container, nav = nav)
                }
                composable(Routes.SETTINGS_PROFILE) {
                    SettingsScreen(container = container, nav = nav)
                }
                composable(Routes.SETTINGS_EMAIL) {
                    EmailLoggingScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.SETTINGS_DATABASE_KEYS) {
                    DatabaseKeysScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.EXERCISE) {
                    ExerciseScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.RECIPE_PARSER) {
                    RecipeParserScreen(container = container, onBack = { nav.popBackStack() })
                }
                composable(Routes.MANAGE_SUBSCRIPTION) {
                    ManageSubscriptionScreen(container = container, onDismiss = { nav.popBackStack() })
                }
                composable(Routes.PAYWALL) {
                    PaywallScreen(
                        container = container,
                        onDismiss = { nav.popBackStack() },
                        onUseOwnKey = {
                            // Replace the paywall rather than stacking on top of it,
                            // so Back from the key screen returns where the user was.
                            nav.navigate(Routes.SETTINGS_API_KEY) {
                                popUpTo(Routes.PAYWALL) { inclusive = true }
                            }
                        }
                    )
                }
            }
        }
    }
}
