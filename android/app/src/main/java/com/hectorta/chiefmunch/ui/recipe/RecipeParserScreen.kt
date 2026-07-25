package com.hectorta.chiefmunch.ui.recipe

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeParserScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var recipeText by remember { mutableStateOf("") }
    var portions by remember { mutableIntStateOf(2) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var parsedEntries by remember { mutableStateOf<List<FoodEntry>>(emptyList()) }
    var selectedMeal by remember { mutableStateOf(MealType.BREAKFAST) }
    var expandedMealDropdown by remember { mutableStateOf(false) }

    val totalCalories = parsedEntries.sumOf { it.calories }
    val totalProtein = parsedEntries.sumOf { it.protein }
    val totalCarbs = parsedEntries.sumOf { it.carbs }
    val totalFat = parsedEntries.sumOf { it.fat }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp)
    ) {
        // ── Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text(
                "Recipe Parser",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        if (parsedEntries.isEmpty()) {
            // Input view
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    "Paste recipe ingredients or describe a batch meal, and specify how many portions/servings it makes. We will estimate nutrients per serving.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = recipeText,
                    onValueChange = { recipeText = it },
                    label = { Text("Ingredients List / Recipe", color = TextMuted) },
                    placeholder = { Text("e.g.\n400g Chicken Breast\n2 cups White Rice\n1 tbsp Olive Oil\n200g Broccoli", color = TextMuted) },
                    minLines = 6,
                    maxLines = 10,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = BgOverlay
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Portions Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Portions / Servings", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("Divide recipe into parts", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        IconButton(
                            onClick = { if (portions > 1) portions-- },
                            modifier = Modifier
                                .size(36.dp)
                                .background(BgOverlay, CircleShape)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = TextPrimary)
                        }

                        Text(
                            "$portions",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )

                        IconButton(
                            onClick = { if (portions < 50) portions++ },
                            modifier = Modifier
                                .size(36.dp)
                                .background(BgOverlay, CircleShape)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase", tint = TextPrimary)
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        color = Color(0xFFEF4444),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        if (recipeText.isBlank()) {
                            errorMessage = "Please enter recipe ingredients"
                            return@Button
                        }
                        scope.launch {
                            isAnalyzing = true
                            errorMessage = null
                            try {
                                val list = container.foodAnalysis.analyzeRecipe(recipeText, portions)
                                parsedEntries = list.map { analysis ->
                                    FoodEntry(
                                        name = analysis.name,
                                        calories = analysis.calories,
                                        protein = analysis.protein,
                                        carbs = analysis.carbs,
                                        fat = analysis.fat,
                                        emoji = analysis.emoji,
                                        sugar = analysis.sugar,
                                        fiber = analysis.fiber,
                                        sodium = analysis.sodium,
                                        servingSizeGrams = analysis.servingSizeGrams,
                                        confidence = analysis.confidence,
                                        source = com.hectorta.chiefmunch.models.FoodSource.TEXT_INPUT,
                                        mealType = selectedMeal
                                    )
                                }
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "Failed to parse recipe ingredients. Check Settings API keys."
                            } finally {
                                isAnalyzing = false
                            }
                        }
                    },
                    enabled = !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(color = BgBase, modifier = Modifier.size(24.dp))
                    } else {
                        Text("Analyze Recipe", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            // Results view
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Card showing calories per portion
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("ESTIMATED NUTRIENTS PER PORTION", style = MaterialTheme.typography.labelSmall, color = TextMuted, textAlign = TextAlign.Center)

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "$totalCalories",
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
                            color = CyanAccent
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "kcal",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MacroCol("Protein", totalProtein, Color(0xFF34D399))
                        MacroCol("Carbs", totalCarbs, Color(0xFF60A5FA))
                        MacroCol("Fat", totalFat, Color(0xFFFBBF24))
                    }
                }

                // Parsed Items List
                Text("Recipe Breakdown (1 Serving)", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)

                parsedEntries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(BgSurface)
                            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(entry.emoji ?: "🍱", fontSize = 24.sp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(entry.name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text("${entry.calories} kcal | P: ${entry.protein}g C: ${entry.carbs}g F: ${entry.fat}g", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Meal Type selector card
                ExposedDropdownMenuBox(
                    expanded = expandedMealDropdown,
                    onExpandedChange = { expandedMealDropdown = !expandedMealDropdown },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        readOnly = true,
                        value = selectedMeal.name.lowercase().replaceFirstChar { it.uppercase() },
                        onValueChange = {},
                        label = { Text("Log to Meal", color = TextMuted) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedMealDropdown) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedMealDropdown,
                        onDismissRequest = { expandedMealDropdown = false }
                    ) {
                        MealType.entries.forEach { meal ->
                            DropdownMenuItem(
                                text = { Text(meal.name.lowercase().replaceFirstChar { it.uppercase() }, color = TextPrimary) },
                                onClick = {
                                    selectedMeal = meal
                                    expandedMealDropdown = false
                                    parsedEntries = parsedEntries.map { it.copy(mealType = meal) }
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { parsedEntries = emptyList() },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text("Reset")
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    parsedEntries.forEach { entry ->
                                        container.foodRepository.addEntry(entry)
                                    }
                                    Toast.makeText(context, "Recipe portion logged successfully", Toast.LENGTH_SHORT).show()
                                    onBack()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed to save: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                        modifier = Modifier.weight(1.5f).height(50.dp)
                    ) {
                        Text("Log Portion", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroCol(label: String, grams: Double, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text("%.1fg".format(grams), style = MaterialTheme.typography.bodyLarge, color = color, fontWeight = FontWeight.Bold)
    }
}
