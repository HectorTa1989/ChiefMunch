package com.hectorta.chiefmunch.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.navigation.NavController
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.ui.theme.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────
// Home Screen — matches stitch fud_ai_dashboard_alternative_1
// Obsidian dark · Cyan accent
// ─────────────────────────────────────────────────────────────

@Composable
fun HomeScreen(container: AppContainer, nav: NavController) {
    val vm: HomeViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        HomeViewModel(container)
    }
    val uiState by vm.uiState.collectAsState()
    var showLogSheet by remember { mutableStateOf(false) }
    var showWeightSliderDialog by remember { mutableStateOf(false) }
    var galleryUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            galleryUri = uri
            nav.currentBackStackEntry?.savedStateHandle?.set("gallery_uri", uri.toString())
            nav.navigate("camera_scan")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            // ── App title + streak badge
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ChiefMunch",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.width(10.dp))
                    val hasStreak = uiState.logStreak >= 1
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (hasStreak) Color(0xFFFF6B35).copy(alpha = 0.15f) else BgOverlay,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (hasStreak) "🔥" else "🔥", style = MaterialTheme.typography.labelLarge, modifier = Modifier.drawBehind {
                                if (!hasStreak) {
                                    // Make it look grayed out
                                    drawRect(Color.Gray, alpha = 0.4f, blendMode = BlendMode.Saturation)
                                }
                            })
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "${uiState.logStreak}d",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (hasStreak) Color(0xFFFF6B35) else TextMuted
                                )
                            )
                        }
                    }
                }
            }

            // ── Week strip
            item {
                WeekStripRow(
                    selectedDate = uiState.selectedDate,
                    caloriesForDate = { date -> vm.caloriesForDate(date) },
                    onDateSelected = vm::selectDate,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item { Spacer(Modifier.height(8.dp)) }

            // ── Feature 5: Health insight banner
            val insight = uiState.healthInsight
            if (insight != null && !uiState.healthInsightDismissed) {
                item {
                    HealthInsightBanner(
                        insight = insight,
                        onDismiss = vm::dismissHealthInsight,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }
            } else {
                item { Spacer(Modifier.height(8.dp)) }
            }

            // ── Calorie card
            item {
                CalorieCard(
                    consumed = uiState.totalCalories,
                    goal = uiState.displayCalorieGoal,
                    remaining = uiState.remainingCalories,
                    weeklyRolling = uiState.weeklyRolling,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            // ── Macro rings row
            item {
                MacroRingsRow(
                    protein = uiState.totalProtein,
                    proteinGoal = uiState.proteinGoal,
                    carbs = uiState.totalCarbs,
                    carbsGoal = uiState.carbsGoal,
                    fat = uiState.totalFat,
                    fatGoal = uiState.fatGoal,
                    fiber = uiState.totalFiber,
                    fiberGoal = uiState.fiberGoal,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item { Spacer(Modifier.height(12.dp)) }

            // ── Health Score card
            item {
                HealthScoreCard(
                    score = uiState.healthScore,
                    grade = uiState.healthGrade,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item { Spacer(Modifier.height(14.dp)) }

            // ── Feature: Quick Track Row (Water and Weight)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Water card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BgSurface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalDrink,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Water Intake",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary
                                    )
                                )
                            }

                            // Glass progression drawing
                            val waterGoal = 2000
                            val waterPct = (uiState.waterIntakeMl.toFloat() / waterGoal).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .size(width = 60.dp, height = 70.dp)
                                    .drawBehind {
                                        // Draw a simple glass outline
                                        val glassPath = Path().apply {
                                            moveTo(10f, 10f)
                                            lineTo(15f, size.height - 10f)
                                            lineTo(size.width - 15f, size.height - 10f)
                                            lineTo(size.width - 10f, 10f)
                                        }
                                        drawPath(
                                            path = glassPath,
                                            color = BgOverlay,
                                            style = Stroke(width = 4f, cap = StrokeCap.Round)
                                        )

                                        // Draw the water level
                                        if (waterPct > 0f) {
                                            val waterHeight = (size.height - 20f) * waterPct
                                            val waterY = size.height - 10f - waterHeight
                                            val leftX = 15f - (5f * waterPct)
                                            val rightX = size.width - 15f + (5f * waterPct)

                                            val waterPath = Path().apply {
                                                moveTo(leftX, waterY)
                                                lineTo(15f, size.height - 10f)
                                                lineTo(size.width - 15f, size.height - 10f)
                                                lineTo(rightX, waterY)
                                                close()
                                            }
                                            drawPath(
                                                path = waterPath,
                                                color = CyanAccent.copy(alpha = 0.6f)
                                            )
                                        }
                                    }
                            )

                            Text(
                                text = "${uiState.waterIntakeMl} ml",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextPrimary
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { vm.logWater(250) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanAccentBg,
                                        contentColor = CyanAccent
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.weight(1f).height(32.dp)
                                ) {
                                    Text("+250", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                }
                                Button(
                                    onClick = { vm.logWater(500) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanAccentBg,
                                        contentColor = CyanAccent
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp),
                                    modifier = Modifier.weight(1f).height(32.dp)
                                ) {
                                    Text("+500", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }

                    // Weight card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BgSurface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MonitorWeight,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Weight Log",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary
                                    )
                                )
                            }

                            Spacer(Modifier.height(4.dp))
                            val weightVal = uiState.weightLogKg
                            Text(
                                text = if (weightVal != null) "%.1f kg".format(weightVal) else "No weight",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Black,
                                    color = TextPrimary,
                                    fontSize = 24.sp
                                )
                            )
                            Spacer(Modifier.height(4.dp))

                            Button(
                                onClick = { showWeightSliderDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanAccent,
                                    contentColor = BgBase
                                ),
                                shape = RoundedCornerShape(10.dp),
                                // "Record Weight" doesn't fit this third-width card and
                                // truncated to "Recor"; the card is already titled Weight Log.
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text(
                                    "Record",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                    // Exercise card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BgSurface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                            .clickable { nav.navigate("exercise") }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FitnessCenter,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Exercise",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary
                                    )
                                )
                            }
                            Text(
                                text = if (uiState.exerciseCalsBurned > 0) "-${uiState.exerciseCalsBurned} kcal" else "Log workout",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (uiState.exerciseCalsBurned > 0) CyanAccent else TextMuted
                                )
                            )
                            Text(
                                text = if (uiState.exerciseCalsBurned > 0) "burned today" else "Tap to add",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }

            // ── Meal sections
            MealType.entries.forEach { meal ->
                val entries = uiState.entriesByMeal[meal] ?: emptyList()
                item {
                    MealSection(
                        meal = meal,
                        entries = entries,
                        onEntryClick = vm::onEntryClick,
                        onAddClick = { showLogSheet = true },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        // ── FAB
        FloatingActionButton(
            onClick = { showLogSheet = true },
            containerColor = CyanAccent,
            contentColor = BgBase,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp)
                .size(56.dp),
            shape = CircleShape
        ) {
            Icon(Icons.Default.Add, contentDescription = "Log food", modifier = Modifier.size(28.dp))
        }

        var showQuickAddDialog by remember { mutableStateOf(false) }

        // ── Log food bottom sheet
        if (showLogSheet) {
            LogFoodSheet(
                onDismiss = { showLogSheet = false },
                onPhotoScan = { showLogSheet = false; nav.navigate("camera_scan") },
                onGallery   = { showLogSheet = false; galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onBarcode   = { showLogSheet = false; nav.navigate("barcode_scan") },
                onVoice     = { showLogSheet = false; nav.navigate("voice_entry") },
                onManual    = { showLogSheet = false; nav.navigate("food_search") },
                onRecent    = { showLogSheet = false; nav.navigate("recent_meals") },
                onQuickAdd  = { showLogSheet = false; showQuickAddDialog = true },
                onRecipe    = { showLogSheet = false; nav.navigate("recipe_parser") }
            )
        }

        if (showQuickAddDialog) {
            QuickAddDialog(
                onSave = { name, calories, protein, carbs, fat, mealType ->
                    vm.quickAddFood(name, calories, protein, carbs, fat, mealType)
                    showQuickAddDialog = false
                },
                onDismiss = { showQuickAddDialog = false }
            )
        }

        if (showWeightSliderDialog) {
            WeightSliderDialog(
                currentWeight = uiState.weightLogKg,
                onSave = { kg ->
                    vm.logWeight(kg)
                    showWeightSliderDialog = false
                },
                onDismiss = { showWeightSliderDialog = false }
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Week Strip
// ─────────────────────────────────────────────────────────────

@Composable
private fun WeekStripRow(
    selectedDate: LocalDate,
    caloriesForDate: (LocalDate) -> Int,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val weekDates = remember(today) {
        val monday = today.minusDays(today.dayOfWeek.value.toLong() - 1)
        (0..6).map { monday.plusDays(it.toLong()) }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        weekDates.forEach { date ->
            val isSelected = date == selectedDate
            val isToday = date == today
            val dayLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                .take(1).uppercase()
            val dayNum = date.dayOfMonth

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isSelected) Modifier.background(CyanAccent.copy(alpha = 0.15f))
                        else Modifier
                    )
                    .clickable { onDateSelected(date) }
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected || isToday) CyanAccent else TextMuted
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .then(
                            if (isSelected) Modifier
                                .background(CyanAccent, CircleShape)
                                .drawBehind {
                                    // cyan glow ring
                                    drawCircle(
                                        color = CyanGlow.copy(alpha = 0.35f),
                                        radius = 22f,
                                        style = Stroke(width = 6f)
                                    )
                                }
                            else if (isToday) Modifier.border(1.5.dp, CyanAccent, CircleShape)
                            else Modifier
                        )
                ) {
                    Text(
                        text = dayNum.toString(),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) BgBase else if (isToday) CyanAccent else TextPrimary
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Calorie Card  (Feature 3: weekly rolling support)
// ─────────────────────────────────────────────────────────────

@Composable
fun CalorieCard(
    consumed: Int,
    goal: Int,
    remaining: Int,
    weeklyRolling: WeeklyRollingState = WeeklyRollingState(),
    modifier: Modifier = Modifier
) {
    val progress = if (goal > 0) (consumed.toFloat() / goal).coerceIn(0f, 1f) else 0f
    val isRebalanced = weeklyRolling.enabled && weeklyRolling.adjustedDailyGoal > 0
        && weeklyRolling.adjustedDailyGoal != (weeklyRolling.weekBudget / 7)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
            .padding(20.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Calories",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    // Feature 3: Rebalanced badge
                    if (isRebalanced) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ColorWarning.copy(alpha = 0.15f)
                        ) {
                            Text(
                                "Rebalanced ✔️",
                                style = MaterialTheme.typography.labelSmall,
                                color = ColorWarning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "%,d".format(consumed),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
            )
            Text(
                "of %,d kcal".format(goal),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Spacer(Modifier.height(14.dp))

            // Progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(BgSurface3)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            Brush.horizontalGradient(listOf(CyanAccent, CyanGlow))
                        )
                )
            }
            Spacer(Modifier.height(8.dp))

            // Feature 3: empathetic message instead of red "over budget"
            if (weeklyRolling.enabled && weeklyRolling.rebalancedMessage.isNotEmpty()) {
                Text(
                    weeklyRolling.rebalancedMessage,
                    style = MaterialTheme.typography.bodySmall.copy(color = if (weeklyRolling.isOver) ColorWarning else ColorSuccess)
                )
            } else {
                Row {
                    Text(
                        "%,d kcal".format(remaining),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        " Remaining",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Macro Rings Row
// ─────────────────────────────────────────────────────────────

@Composable
fun MacroRingsRow(
    protein: Int, proteinGoal: Int,
    carbs: Int,   carbsGoal: Int,
    fat: Int,     fatGoal: Int,
    fiber: Double = 0.0, fiberGoal: Int = 28,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
            .padding(vertical = 20.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MacroRing("Protein", protein, proteinGoal, "g")
            MacroRing("Carbs",   carbs,   carbsGoal,   "g")
            MacroRing("Fats",    fat,     fatGoal,      "g")
        }
        // Fiber progress bar
        Column(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fiber", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Text(
                    "${"%.1f".format(fiber)}g / ${fiberGoal}g",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (fiber >= fiberGoal) CyanAccent else TextMuted
                )
            }
            LinearProgressIndicator(
                progress = { (fiber / fiberGoal).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = CyanAccent,
                trackColor = BgOverlay
            )
        }
    }
}

@Composable
private fun MacroRing(label: String, amount: Int, goal: Int, unit: String) {
    val fraction = if (goal > 0) (amount.toFloat() / goal).coerceIn(0f, 1f) else 0f
    val pct = (fraction * 100).toInt()
    val strokePx = 10f
    val ringColor = CyanAccent

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(80.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val diameter = size.minDimension - strokePx
                val topLeft = Offset(strokePx / 2, strokePx / 2)
                val arcSize = Size(diameter, diameter)

                // Track
                drawArc(
                    color = BgSurface3,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                // Progress with glow
                if (fraction > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(ringColor, CyanGlow),
                            center = Offset(size.width / 2, size.height / 2)
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary
        )
        Text(
            "$amount/${goal}$unit",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            "${maxOf(0, goal - amount)}$unit remaining",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

// ─────────────────────────────────────────────────────────────
// Meal Section  (Daily Food Log History design)
// ─────────────────────────────────────────────────────────────

@Composable
fun MealSection(
    meal: MealType,
    entries: List<FoodEntry>,
    onEntryClick: (FoodEntry) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCal = entries.sumOf { it.calories }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
    ) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = meal.displayName,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent
                )
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (totalCal > 0) {
                    Text(
                        "Total: %,d kcal".format(totalCal),
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanAccent
                    )
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(
                    onClick = onAddClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add", tint = CyanAccent, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Entries
        entries.forEachIndexed { idx, entry ->
            if (idx > 0) HorizontalDivider(color = BgOverlay, thickness = 0.5.dp)
            FoodEntryRow(entry = entry, onClick = { onEntryClick(entry) })
        }

        if (entries.isEmpty()) {
            Text(
                "Tap + to log ${meal.displayName.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun FoodEntryRow(entry: FoodEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            val fiberStr = entry.fiber?.let { " · Fb: ${it.toInt()}g" } ?: ""
            Text(
                "P: ${entry.protein.toInt()}g · C: ${entry.carbs.toInt()}g · F: ${entry.fat.toInt()}g$fiberStr",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Text(
            "%,d kcal".format(entry.calories),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = CyanAccent
            )
        )
    }
}

// ─────────────────────────────────────────────────────────────
// Log Food Bottom Sheet  (log_food_options_1 design)
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogFoodSheet(
    onDismiss: () -> Unit,
    onPhotoScan: () -> Unit,
    onGallery: () -> Unit,
    onBarcode: () -> Unit,
    onVoice: () -> Unit,
    onManual: () -> Unit,
    onRecent: () -> Unit,
    onQuickAdd: () -> Unit,
    onRecipe: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        scrimColor = BgBase.copy(alpha = 0.7f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                "ChiefMunch Log Food",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))

            LogOption(Icons.Default.CameraAlt,      "AI Photo Scanner",    onPhotoScan)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.PhotoLibrary,   "Photo from Gallery",  onGallery)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.QrCodeScanner,  "Barcode Scan",        onBarcode)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.Mic,            "Voice Entry",         onVoice)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.MenuBook,       "Recipe Parser",       onRecipe)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.Search,         "Manual Search",       onManual)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.Add,            "Quick Add",           onQuickAdd)
            HorizontalDivider(color = BgOverlay)
            LogOption(Icons.Default.RestaurantMenu, "Recent Meals",        onRecent)
            HorizontalDivider(color = BgOverlay)

            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Close", color = CyanAccent, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun LogOption(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .background(CyanAccent, CircleShape)
        ) {
            Icon(icon, contentDescription = null, tint = BgBase, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary
        )
    }
}

// ─────────────────────────────────────────────────────────────
// Feature 5: Health Insight Banner
// ─────────────────────────────────────────────────────────────

@Composable
fun HealthInsightBanner(
    insight: HealthInsight,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BgSurface)
            .border(1.dp, CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(insight.emoji, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                insight.message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold, color = TextPrimary
                )
            )
            Text(
                insight.suggestion,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Dismiss",
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun WeightSliderDialog(
    currentWeight: Double?,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val initialWeight = currentWeight ?: 70.0
    var weightState by remember { mutableStateOf(initialWeight.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                text = "Log Weight",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "%.1f kg".format(weightState),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = CyanAccent
                    )
                )
                Slider(
                    value = weightState,
                    onValueChange = { weightState = it },
                    valueRange = (initialWeight.toFloat() - 15f).coerceAtLeast(30f)..(initialWeight.toFloat() + 15f),
                    colors = SliderDefaults.colors(
                        thumbColor = CyanAccent,
                        activeTrackColor = CyanAccent,
                        inactiveTrackColor = BgSurface3
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(weightState.toDouble()) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddDialog(
    onSave: (String, Int, Double, Double, Double, MealType) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var calories by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var selectedMeal by remember { mutableStateOf(MealType.BREAKFAST) }
    var expandedMealDropdown by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                "Quick Add",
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
                    label = { Text("Food Name (optional)", color = TextMuted) },
                    placeholder = { Text("Quick Add", color = TextMuted) },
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

                ExposedDropdownMenuBox(
                    expanded = expandedMealDropdown,
                    onExpandedChange = { expandedMealDropdown = !expandedMealDropdown },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        readOnly = true,
                        value = selectedMeal.name.lowercase().replaceFirstChar { it.uppercase() },
                        onValueChange = {},
                        label = { Text("Meal", color = TextMuted) },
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
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        calories.toIntOrNull() ?: 0,
                        protein.toDoubleOrNull() ?: 0.0,
                        carbs.toDoubleOrNull() ?: 0.0,
                        fat.toDoubleOrNull() ?: 0.0,
                        selectedMeal
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase)
            ) {
                Text("Add to Log", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}

// ─────────────────────────────────────────────────────────────
// Health Score Card
// ─────────────────────────────────────────────────────────────

@Composable
fun HealthScoreCard(
    score: Int,
    grade: String,
    modifier: Modifier = Modifier
) {
    val gradeColor = when (grade) {
        "A" -> Color(0xFF4ECDC4)
        "B" -> CyanAccent
        "C" -> Color(0xFFFFC857)
        "D" -> Color(0xFFFF6B35)
        else -> Color(0xFFEE4B6A)
    }
    val animatedScore by animateFloatAsState(
        targetValue = score.toFloat(),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "health_score"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Daily Health Score", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Text(
                "${animatedScore.toInt()} / 100",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
            )
            LinearProgressIndicator(
                progress = { (animatedScore / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.width(180.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = gradeColor,
                trackColor = BgOverlay
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .background(gradeColor.copy(alpha = 0.15f), CircleShape)
        ) {
            Text(
                grade,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = gradeColor
                )
            )
        }
    }
}
