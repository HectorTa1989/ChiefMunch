package com.hectorta.chiefmunch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import com.hectorta.chiefmunch.models.AIProvider
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────────────────────

data class ApiKeyState(
    val providerDisplayName: String = "Google Gemini",
    val currentKey: String = "",
    val saved: Boolean = false
)

class ApiKeyViewModel(private val container: AppContainer, private val targetProviderName: String? = null) : ViewModel() {

    private val _state = MutableStateFlow(ApiKeyState())
    val state: StateFlow<ApiKeyState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val providerName = targetProviderName ?: container.prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.apiKeyName
            val provider = runCatching {
                AIProvider.valueOf(
                    providerName.uppercase()
                        .replace(" ", "_")
                        .replace("-", "_")
                )
            }.getOrDefault(AIProvider.GEMINI)

            val existingKey = container.keyStore.getKey(provider.apiKeyName) ?: ""
            _state.value = ApiKeyState(
                providerDisplayName = provider.apiKeyName,
                currentKey = existingKey
            )
        }
    }

    fun setKey(key: String) {
        _state.value = _state.value.copy(currentKey = key, saved = false)
    }

    fun save() {
        viewModelScope.launch {
            val providerName = targetProviderName ?: container.prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.apiKeyName
            val provider = runCatching {
                AIProvider.valueOf(
                    providerName.uppercase()
                        .replace(" ", "_")
                        .replace("-", "_")
                )
            }.getOrDefault(AIProvider.GEMINI)

            val key = _state.value.currentKey.trim()
            container.keyStore.setKey(provider.apiKeyName, key.ifBlank { null })
            _state.value = _state.value.copy(saved = true)
        }
    }

    fun clear() {
        viewModelScope.launch {
            val providerName = targetProviderName ?: container.prefs.selectedAIProvider.first() ?: AIProvider.GEMINI.apiKeyName
            val provider = runCatching {
                AIProvider.valueOf(
                    providerName.uppercase()
                        .replace(" ", "_")
                        .replace("-", "_")
                )
            }.getOrDefault(AIProvider.GEMINI)

            container.keyStore.setKey(provider.apiKeyName, null)
            _state.value = _state.value.copy(currentKey = "", saved = false)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(container: AppContainer, targetProvider: String? = null, onBack: () -> Unit) {
    val vm: ApiKeyViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        ApiKeyViewModel(container, targetProvider)
    }
    val state by vm.state.collectAsState()
    var showKey by remember { mutableStateOf(false) }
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
                "API Key",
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
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            // Provider label
            Text(
                "Provider: ${state.providerDisplayName}",
                style = MaterialTheme.typography.bodyMedium,
                color = CyanAccent
            )

            // Key field
            OutlinedTextField(
                value = state.currentKey,
                onValueChange = vm::setKey,
                label = { Text("API Key", color = TextSecondary) },
                placeholder = { Text("Paste your API key here", color = TextMuted) },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "Hide key" else "Show key",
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

            // Info text
            Text(
                "Your key is stored encrypted on this device only. It is never sent to ChiefMunch servers.\n\n" +
                    "Have more than one key? Paste them separated by commas and ChiefMunch " +
                    "moves to the next one when a key hits its rate limit.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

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
                    if (state.saved) "Saved ✓" else "Save Key",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Clear button (only show when key exists)
            if (state.currentKey.isNotBlank()) {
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
                        "Remove Key",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
