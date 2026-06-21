package com.hectorta.chiefmunch.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SettingsState(
    val profileName: String = "User",
    val profileSummary: String = "Set up your profile",
    val selectedProvider: String = "Google Gemini",
    val hasApiKey: Boolean = false,
    val apiKeyStatus: String = "Not set",
    val themeColorKey: String = "cyan",
    val useMetric: Boolean = true,
    val healthConnectEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val weeklyRollingEnabled: Boolean = false
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        combine(
            container.profileRepository.profile,
            container.prefs.selectedAIProvider,
            container.prefs.appThemeColor,
            container.prefs.useMetric,
            container.prefs.notificationsEnabled,
            container.prefs.weeklyRollingEnabled,
            container.prefs.healthConnectEnabled
        ) { array ->
            val profile = array[0] as? UserProfile
            val provider = array[1] as? String
            val colorKey = array[2] as String
            val metric = array[3] as Boolean
            val notifs = array[4] as Boolean
            val weeklyRolling = array[5] as Boolean
            val healthConnect = array[6] as Boolean

            val providerName = provider ?: "Google Gemini"
            val key = container.keyStore.getKey(providerName)
            val hasCustomKey = !key.isNullOrBlank()
            val isGemini = providerName == "Google Gemini"
            val status = if (hasCustomKey) "Custom Key ✓" else if (isGemini) "Default Key ✓" else "Not set"

            SettingsState(
                profileName   = profile?.displayName ?: "User",
                profileSummary = profile?.let {
                    val w = if (metric) "%.1f kg".format(it.weightKg) else "%.1f lb".format(it.weightKg * 2.20462)
                    "${it.age}y · $w · ${it.activityLevel.displayName}"
                } ?: "Set up your profile",
                selectedProvider      = providerName,
                hasApiKey             = hasCustomKey,
                apiKeyStatus          = status,
                themeColorKey         = colorKey,
                useMetric             = metric,
                notificationsEnabled  = notifs,
                weeklyRollingEnabled  = weeklyRolling,
                healthConnectEnabled  = healthConnect
            )
        }
            .onEach { _state.value = it }
            .launchIn(viewModelScope)
    }

    fun refreshApiKeyStatus() {
        viewModelScope.launch {
            val providerName = container.prefs.selectedAIProvider.first() ?: "Google Gemini"
            val key = container.keyStore.getKey(providerName)
            val hasCustomKey = !key.isNullOrBlank()
            val isGemini = providerName == "Google Gemini"
            val status = if (hasCustomKey) "Custom Key ✓" else if (isGemini) "Default Key ✓" else "Not set"
            _state.value = _state.value.copy(
                hasApiKey = hasCustomKey,
                apiKeyStatus = status
            )
        }
    }

    fun setThemeColor(key: String) { viewModelScope.launch { container.prefs.setAppThemeColor(key) } }
    fun setUseMetric(v: Boolean)   { viewModelScope.launch { container.prefs.setUseMetric(v) } }
    fun setHealthConnect(v: Boolean) { viewModelScope.launch { container.prefs.setHealthConnectEnabled(v) } }
    fun setWeeklyRolling(v: Boolean) { viewModelScope.launch { container.prefs.setWeeklyRollingEnabled(v) } }
    fun setNotifications(v: Boolean) { viewModelScope.launch { container.prefs.setNotificationsEnabled(v) } }
    fun promptClearData() { viewModelScope.launch { container.prefs.clearAll() } }
}
