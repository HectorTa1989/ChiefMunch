package com.hectorta.chiefmunch.ui.search

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// Food Search — Open Food Facts text search
// ─────────────────────────────────────────────────────────────

@Composable
fun FoodSearchScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: FoodSearchViewModel = viewModel { FoodSearchViewModel(container) }
    val uiState by vm.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.clearError()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
            .padding(16.dp)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text(
                "Search Food",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        // Search bar
        OutlinedTextField(
            value = uiState.query,
            onValueChange = vm::onQueryChange,
            placeholder = { Text("Search for food...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { vm.onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    scope.launch { vm.search() }
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanAccent,
                unfocusedBorderColor = BgOverlay,
                focusedContainerColor = BgSurface,
                unfocusedContainerColor = BgSurface,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))

        // Results
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                uiState.results.isEmpty() && uiState.hasSearched -> {
                    Text(
                        "No results found",
                        color = TextMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.results, key = { it.entry.id }) { result ->
                            SearchResultCard(
                                result = result,
                                onClick = {
                                    scope.launch {
                                        vm.saveEntry(result.entry)
                                        Toast.makeText(context, "${result.entry.name} added", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(result: SearchResult, onClick: () -> Unit) {
    val entry = result.entry
    val sourceBadgeColor = when (result.source) {
        "FatSecret"     -> androidx.compose.ui.graphics.Color(0xFF7C4DFF)
        "USDA"          -> androidx.compose.ui.graphics.Color(0xFF00897B)
        else            -> CyanAccent  // OpenFoodFacts
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = sourceBadgeColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        result.source,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = sourceBadgeColor
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                "%.0f kcal · P:%.1fg · C:%.1fg · F:%.1fg".format(
                    entry.calories.toDouble(), entry.protein, entry.carbs, entry.fat
                ),
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text("+", color = CyanAccent, fontWeight = FontWeight.Bold)
    }
}
