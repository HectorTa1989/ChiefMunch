package com.hectorta.chiefmunch.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*

@Composable
fun SettingsScreen(container: AppContainer, nav: NavController) {
    val vm: SettingsViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        SettingsViewModel(container)
    }
    val state by vm.state.collectAsState()

    LaunchedEffect(Unit) {
        vm.refreshApiKeyStatus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold, color = TextPrimary
            ),
            modifier = Modifier.padding(start = 20.dp, top = 56.dp, end = 20.dp, bottom = 20.dp)
        )

        // ── Profile section
        SectionLabel("Profile")
        SettingRow(
            icon = Icons.Outlined.Person,
            title = state.profileName,
            subtitle = state.profileSummary,
            onClick = { nav.navigate("settings_profile") }
        )

        // ── AI Provider
        SectionLabel("AI Provider")
        if (com.hectorta.chiefmunch.services.ai.FoodAnalysisService.USE_OPENROUTER_PRIMARY) {
            val orKey = remember { mutableStateOf(container.keyStore.getKey("OpenRouter")) }
            val gemKey = remember { mutableStateOf(container.keyStore.getKey("Google Gemini")) }

            LaunchedEffect(state.apiKeyStatus) {
                orKey.value = container.keyStore.getKey("OpenRouter")
                gemKey.value = container.keyStore.getKey("Google Gemini")
            }

            SettingRow(
                icon = Icons.Outlined.Key,
                title = "OpenRouter API Key (Primary)",
                subtitle = if (!orKey.value.isNullOrBlank()) "Custom Key ✓" else "Not set",
                onClick = { nav.navigate("settings_apikey?provider=OpenRouter") }
            )
            SettingRow(
                icon = Icons.Outlined.Key,
                title = "Gemini API Key (Fallback)",
                subtitle = if (!gemKey.value.isNullOrBlank()) "Custom Key ✓" else "Default Key ✓",
                onClick = { nav.navigate("settings_apikey?provider=Google Gemini") }
            )
        } else {
            SettingRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Provider",
                subtitle = state.selectedProvider,
                onClick = { nav.navigate("settings_ai") }
            )
            SettingRow(
                icon = Icons.Outlined.Key,
                title = "API Key",
                subtitle = state.apiKeyStatus,
                onClick = { nav.navigate("settings_apikey") }
            )
        }
        SettingRow(
            icon = Icons.Outlined.Storage,
            title = "Database Keys",
            subtitle = "USDA & FatSecret credentials",
            onClick = { nav.navigate("settings_database_keys") }
        )

        // ── Appearance
        SectionLabel("Appearance")
        ThemeColorPicker(
            selected = AppThemeColor.fromKey(state.themeColorKey),
            onSelect = vm::setThemeColor
        )

        // ── Units
        SectionLabel("Units")
        SwitchRow(
            icon = Icons.Outlined.Scale,
            title = "Use Metric",
            subtitle = "kg, cm",
            checked = state.useMetric,
            onCheck = vm::setUseMetric
        )

        // ── Goals
        SectionLabel("Goals")
        SwitchRow(
            icon = Icons.Outlined.TrendingUp,
            title = "Weekly Rolling Goals",
            subtitle = "Empathetic rebalancing across the week",
            checked = state.weeklyRollingEnabled,
            onCheck = vm::setWeeklyRolling
        )

        // ── Integrations
        SectionLabel("Integrations")
        SwitchRow(
            icon = Icons.Outlined.Favorite,
            title = "Sync with Health Connect",
            subtitle = "Import calories burned & steps",
            checked = state.healthConnectEnabled,
            onCheck = vm::setHealthConnect
        )
        SettingRow(
            icon = Icons.Outlined.Email,
            title = "Email Logging",
            subtitle = "Forward receipts to log meals",
            onClick = { nav.navigate("settings_email") }
        )

        // ── Notifications
        SectionLabel("Notifications")
        SwitchRow(
            icon = Icons.Outlined.Notifications,
            title = "Daily Reminders",
            subtitle = "Streak & summary alerts",
            checked = state.notificationsEnabled,
            onCheck = vm::setNotifications
        )

        // ── Data
        SectionLabel("Data")
        SettingRow(
            icon = Icons.Outlined.DeleteForever,
            title = "Clear All Data",
            subtitle = "Wipe food log, weight, chat history",
            titleColor = ColorError,
            onClick = vm::promptClearData
        )

        Spacer(Modifier.height(100.dp))
    }
}

// ── Theme color picker row (8 swatches)
@Composable
private fun ThemeColorPicker(
    selected: AppThemeColor,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Text("App Color", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            AppThemeColor.entries.forEach { color ->
                val isSelected = color == selected
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color.start)
                        .then(
                            if (isSelected) Modifier.border(2.dp, TextPrimary, CircleShape)
                            else Modifier
                        )
                        .clickable { onSelect(color.key) }
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

// ── Helpers

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = CyanAccent,
        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    titleColor: androidx.compose.ui.graphics.Color = TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheck: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheck,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BgBase,
                checkedTrackColor = CyanAccent,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = BgSurface2
            )
        )
    }
    Spacer(Modifier.height(6.dp))
}
