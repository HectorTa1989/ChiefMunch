package com.hectorta.chiefmunch.ui.recent

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// Recent Meals — shows recent + custom entries to re-log
// ─────────────────────────────────────────────────────────────

@Composable
fun RecentMealsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: RecentMealsViewModel = viewModel { RecentMealsViewModel(container) }
    val entries by vm.entries.collectAsState()
    val customFoods by vm.customFoods.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(0) } // 0 = Recent, 1 = Custom Foods
    var showCreateCustomDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AppColors.AppBg,
        floatingActionButton = {
            if (activeTab == 1) {
                FloatingActionButton(
                    onClick = { showCreateCustomDialog = true },
                    containerColor = CyanAccent,
                    contentColor = BgBase
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add custom food")
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text(
                    "My Food Library",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            // Tab row
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = BgSurface,
                contentColor = CyanAccent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                        color = CyanAccent
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Recent Meals", color = if (activeTab == 0) TextPrimary else TextMuted, fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Custom Foods", color = if (activeTab == 1) TextPrimary else TextMuted, fontWeight = FontWeight.Bold) }
                )
            }

            if (activeTab == 0) {
                if (entries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No meals logged yet", color = TextMuted)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(entries, key = { it.id }) { entry ->
                            RecentMealCard(
                                entry = entry,
                                onClick = {
                                    scope.launch {
                                        vm.relog(entry)
                                        Toast.makeText(context, "${entry.name} added", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                if (customFoods.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No custom foods created yet", color = TextMuted)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(customFoods, key = { it.id }) { entry ->
                            CustomFoodCard(
                                entry = entry,
                                onClick = {
                                    scope.launch {
                                        vm.relog(entry)
                                        Toast.makeText(context, "${entry.name} added", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    }
                                },
                                onDelete = {
                                    vm.deleteCustomFood(entry)
                                    Toast.makeText(context, "${entry.name} deleted", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateCustomDialog) {
        CreateCustomFoodDialog(
            onSave = { name, calories, protein, carbs, fat ->
                vm.addCustomFood(name, calories, protein, carbs, fat)
                showCreateCustomDialog = false
            },
            onDismiss = { showCreateCustomDialog = false }
        )
    }
}

@Composable
private fun RecentMealCard(entry: FoodEntry, onClick: () -> Unit) {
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
            Text(entry.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(
                "%.0f kcal · P:%.1fg · C:%.1fg · F:%.1fg".format(
                    entry.calories.toDouble(), entry.protein, entry.carbs, entry.fat
                ),
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text("+", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

@Composable
private fun CustomFoodCard(
    entry: FoodEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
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
            Text(entry.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(
                "%.0f kcal · P:%.1fg · C:%.1fg · F:%.1fg".format(
                    entry.calories.toDouble(), entry.protein, entry.carbs, entry.fat
                ),
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = "Delete custom food", tint = TextMuted)
        }
        Spacer(Modifier.width(8.dp))
        Text("+", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCustomFoodDialog(
    onSave: (String, Int, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var calories by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                "Create Custom Food",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Food Name", color = TextMuted) },
                    placeholder = { Text("e.g. My Protein Shake", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = BgOverlay
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = calories,
                        onValueChange = { calories = it.filter { char -> char.isDigit() } },
                        label = { Text("Calories", color = TextMuted) },
                        placeholder = { Text("0", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = protein,
                        onValueChange = { protein = it.filter { char -> char.isDigit() || char == '.' } },
                        label = { Text("Protein (g)", color = TextMuted) },
                        placeholder = { Text("0", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = carbs,
                        onValueChange = { carbs = it.filter { char -> char.isDigit() || char == '.' } },
                        label = { Text("Carbs (g)", color = TextMuted) },
                        placeholder = { Text("0", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = fat,
                        onValueChange = { fat = it.filter { char -> char.isDigit() || char == '.' } },
                        label = { Text("Fat (g)", color = TextMuted) },
                        placeholder = { Text("0", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            name,
                            calories.toIntOrNull() ?: 0,
                            protein.toDoubleOrNull() ?: 0.0,
                            carbs.toDoubleOrNull() ?: 0.0,
                            fat.toDoubleOrNull() ?: 0.0
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                enabled = name.isNotBlank()
            ) {
                Text("Save Template", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
