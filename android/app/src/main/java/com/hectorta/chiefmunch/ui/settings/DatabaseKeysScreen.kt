package com.hectorta.chiefmunch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class DatabaseKeysState(
    val usdaKey: String = "DEMO_KEY",
    val fatsecretId: String = "",
    val fatsecretSecret: String = "",
    val saved: Boolean = false
)

class DatabaseKeysViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(DatabaseKeysState())
    val state: StateFlow<DatabaseKeysState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val usda = container.prefs.usdaApiKey.first()
            val fsId = container.prefs.fatsecretClientId.first()
            val fsSec = container.prefs.fatsecretClientSecret.first()
            _state.value = DatabaseKeysState(usda, fsId, fsSec)
        }
    }

    fun setUsdaKey(v: String) {
        _state.value = _state.value.copy(usdaKey = v, saved = false)
    }

    fun setFatsecretId(v: String) {
        _state.value = _state.value.copy(fatsecretId = v, saved = false)
    }

    fun setFatsecretSecret(v: String) {
        _state.value = _state.value.copy(fatsecretSecret = v, saved = false)
    }

    fun save() {
        viewModelScope.launch {
            container.prefs.setUsdaApiKey(_state.value.usdaKey.trim().ifBlank { "DEMO_KEY" })
            container.prefs.setFatsecretClientId(_state.value.fatsecretId.trim())
            container.prefs.setFatsecretClientSecret(_state.value.fatsecretSecret.trim())
            _state.value = _state.value.copy(saved = true)
        }
    }

    fun clear() {
        viewModelScope.launch {
            container.prefs.setUsdaApiKey("DEMO_KEY")
            container.prefs.setFatsecretClientId("")
            container.prefs.setFatsecretClientSecret("")
            _state.value = DatabaseKeysState()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatabaseKeysScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: DatabaseKeysViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        DatabaseKeysViewModel(container)
    }
    val state by vm.state.collectAsState()
    var showSecret by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
    ) {
        // ── Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text(
                "Database Keys",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                ),
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Configure external nutritional databases to run locally on device alongside your AI provider.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            // USDA Key
            OutlinedTextField(
                value = state.usdaKey,
                onValueChange = vm::setUsdaKey,
                label = { Text("USDA API Key", color = TextSecondary) },
                placeholder = { Text("DEMO_KEY", color = TextMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BgOverlay,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = CyanAccent,
                    focusedContainerColor = BgSurface,
                    unfocusedContainerColor = BgSurface
                )
            )
            Text(
                "To generate a custom USDA Key, sign up for free at api.data.gov. DEMO_KEY is subject to global rate limits.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            HorizontalDivider(color = BgOverlay, thickness = 1.dp)

            // FatSecret Client ID
            OutlinedTextField(
                value = state.fatsecretId,
                onValueChange = vm::setFatsecretId,
                label = { Text("FatSecret Client ID", color = TextSecondary) },
                placeholder = { Text("Enter FatSecret Client ID", color = TextMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BgOverlay,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = CyanAccent,
                    focusedContainerColor = BgSurface,
                    unfocusedContainerColor = BgSurface
                )
            )

            // FatSecret Client Secret
            OutlinedTextField(
                value = state.fatsecretSecret,
                onValueChange = vm::setFatsecretSecret,
                label = { Text("FatSecret Client Secret", color = TextSecondary) },
                placeholder = { Text("Enter FatSecret Client Secret", color = TextMuted) },
                singleLine = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showSecret = !showSecret }) {
                        Icon(
                            if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showSecret) "Hide secret" else "Show secret",
                            tint = TextSecondary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    vm.save()
                }),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BgOverlay,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = CyanAccent,
                    focusedContainerColor = BgSurface,
                    unfocusedContainerColor = BgSurface
                )
            )
            Text(
                "Register at platform.fatsecret.com (Free Tier API) to obtain OAuth credentials. Grounding search inputs in FatSecret API boosts macro matching accuracy.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            Spacer(Modifier.height(8.dp))

            // Save button
            Button(
                onClick = {
                    keyboard?.hide()
                    vm.save()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = BgBase
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    if (state.saved) "Saved ✓" else "Save Keys",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Remove/Clear button
            OutlinedButton(
                onClick = vm::clear,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorError),
                border = androidx.compose.foundation.BorderStroke(1.dp, ColorError),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "Reset Defaults",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
