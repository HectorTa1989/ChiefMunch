package com.hectorta.chiefmunch.ui.voice

import android.Manifest
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// Voice Entry — Speech-to-text → AI analysis
// Feature 6: Recipe / Batch Cooking Splitter integrated
// ─────────────────────────────────────────────────────────────

@Composable
fun VoiceEntryScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: VoiceEntryViewModel = viewModel { VoiceEntryViewModel(container) }
    val uiState by vm.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) {
        vm.toastEvent.collectLatest { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ── Top bar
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
                "Voice Entry",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        if (!hasPermission) {
            Text("Microphone permission required", color = TextMuted, modifier = Modifier.padding(32.dp))
            return@Column
        }

        // ── Mode Toggle (Single Food / Batch Recipe)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BgSurface)
                .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            VoiceMode.entries.forEach { mode ->
                val active = mode == uiState.mode
                val label = when (mode) {
                    VoiceMode.SINGLE_FOOD  -> "🍽️  Single Food"
                    VoiceMode.BATCH_RECIPE -> "🫕  Batch Recipe"
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) CyanAccent else BgSurface,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { vm.setMode(mode) }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) BgBase else TextMuted
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Hint text per mode
        Text(
            text = when (uiState.mode) {
                VoiceMode.SINGLE_FOOD  -> "Say what you ate, e.g.\n\"Two scrambled eggs with toast\""
                VoiceMode.BATCH_RECIPE -> "Describe all ingredients in the WHOLE batch,\ne.g. \"2 lbs beef, 2 cans beans, 1 can tomatoes\""
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // ── Portions stepper (Batch Recipe mode only)
        AnimatedVisibility(
            visible = uiState.mode == VoiceMode.BATCH_RECIPE,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgSurface)
                    .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    "How many portions does this batch make?",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilledIconButton(
                        onClick = { vm.setPortions(uiState.portions - 1) },
                        modifier = Modifier.size(40.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = BgSurface2, contentColor = TextPrimary)
                    ) { Text("−", style = MaterialTheme.typography.titleMedium) }

                    Text(
                        text = uiState.portions.toString(),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Black,
                            color = CyanAccent
                        ),
                        modifier = Modifier
                            .widthIn(min = 80.dp)
                            .padding(horizontal = 16.dp),
                        textAlign = TextAlign.Center
                    )

                    FilledIconButton(
                        onClick = { vm.setPortions(uiState.portions + 1) },
                        modifier = Modifier.size(40.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = CyanAccent, contentColor = BgBase)
                    ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "You'll get macros for 1 of ${uiState.portions} portions",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ── Transcript bubble
        if (uiState.transcript.isNotEmpty()) {
            Text(
                "\"${uiState.transcript}\"",
                color = TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgSurface)
                    .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
        }

        if (uiState.isListening) {
            Text("Listening...", color = CyanAccent, fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))
        }

        if (uiState.isAnalyzing) {
            CircularProgressIndicator(color = CyanAccent)
            Spacer(Modifier.height(12.dp))
            Text(
                if (uiState.mode == VoiceMode.BATCH_RECIPE) "Calculating per-portion macros..." else "Analyzing...",
                color = CyanAccent,
                fontSize = 14.sp
            )
        }

        // ── Mic button
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(if (uiState.isListening) ColorError else CyanAccent)
                .clickable {
                    if (uiState.isListening) vm.stopListening()
                    else vm.startListening(context)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (uiState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = if (uiState.isListening) "Stop" else "Record",
                tint = BgBase,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(Modifier.height(24.dp))

        // ── Result card
        if (uiState.results.isNotEmpty()) {
            VoiceResultCard(
                entries = uiState.results,
                mode = uiState.mode,
                portions = uiState.portions,
                onSave = { selectedEntries ->
                    scope.launch {
                        selectedEntries.forEach { scaledEntry ->
                            container.foodRepository.addEntry(scaledEntry)
                        }
                        val itemsText = if (selectedEntries.size == 1) "item" else "items"
                        Toast.makeText(context, "${selectedEntries.size} $itemsText logged successfully", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                onRetry = { vm.retry() }
            )
        }

        uiState.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = ColorError, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp), textAlign = TextAlign.Center)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Voice Result Card — premium layout matching CameraScreen pattern
// ─────────────────────────────────────────────────────────────

@Composable
private fun VoiceResultCard(
    entries: List<FoodEntry>,
    mode: VoiceMode,
    portions: Int,
    onSave: (List<FoodEntry>) -> Unit,
    onRetry: () -> Unit
) {
    var selectedMeal by remember { mutableStateOf(MealType.currentMeal) }

    // Track states of items
    val checkedMap = remember(entries) {
        mutableStateMapOf<String, Boolean>().apply {
            entries.forEach { this[it.id.toString()] = true }
        }
    }
    val quantityMap = remember(entries) {
        mutableStateMapOf<String, Float>().apply {
            entries.forEach { this[it.id.toString()] = 1f }
        }
    }
    val editedMap = remember(entries) {
        mutableStateMapOf<String, FoodEntry>().apply {
            entries.forEach { this[it.id.toString()] = it }
        }
    }

    var editingEntryId by remember { mutableStateOf<String?>(null) }

    // Calculate totals
    var totalCalories = 0
    var totalProtein = 0.0
    var totalCarbs = 0.0
    var totalFat = 0.0

    entries.forEach { item ->
        val idStr = item.id.toString()
        if (checkedMap[idStr] == true) {
            val q = quantityMap[idStr] ?: 1f
            val baseItem = editedMap[idStr] ?: item
            totalCalories += (baseItem.calories * q).toInt()
            totalProtein += baseItem.protein * q
            totalCarbs += baseItem.carbs * q
            totalFat += baseItem.fat * q
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Platter emoji
        Text("🍱", fontSize = 52.sp)

        // Summary details
        Text(
            text = "$totalCalories",
            style = MaterialTheme.typography.displayMedium.copy(
                fontWeight = FontWeight.Black, color = CyanAccent, fontSize = 56.sp
            )
        )
        Text("TOTAL CALORIES", style = MaterialTheme.typography.labelLarge.copy(
            color = TextMuted, letterSpacing = 3.sp
        ))

        // Macros summary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MacroPill("Protein", "%.1f g".format(totalProtein))
            MacroPill("Carbs",   "%.1f g".format(totalCarbs))
            MacroPill("Fat",     "%.1f g".format(totalFat))
        }

        if (mode == VoiceMode.BATCH_RECIPE) {
            Surface(shape = RoundedCornerShape(20.dp), color = CyanAccentBg) {
                Text(
                    "Recipe portion splits (1 of $portions portions)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Detected Items",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = TextSecondary,
            modifier = Modifier.align(Alignment.Start)
        )

        // Items list
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            entries.forEach { originalItem ->
                val idStr = originalItem.id.toString()
                val currentItem = editedMap[idStr] ?: originalItem
                val checked = checkedMap[idStr] ?: true
                val qty = quantityMap[idStr] ?: 1f

                Card(
                    colors = CardDefaults.cardColors(containerColor = BgSurface2),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { checkedMap[idStr] = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CyanAccent,
                                    uncheckedColor = TextMuted
                                )
                            )
                            Text(currentItem.emoji ?: "🍽️", fontSize = 24.sp, modifier = Modifier.padding(horizontal = 4.dp))
                            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(
                                    currentItem.name,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                val fiberPart = currentItem.fiber?.let { " • Fb: ${(it * qty).toInt()}g" } ?: ""
                                Text(
                                    "P: ${(currentItem.protein * qty).toInt()}g • C: ${(currentItem.carbs * qty).toInt()}g • F: ${(currentItem.fat * qty).toInt()}g$fiberPart",
                                    color = TextMuted,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text(
                                "${(currentItem.calories * qty).toInt()} kcal",
                                color = CyanAccent,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        if (checked) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Stepper
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BgSurface,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable {
                                                if (qty > 0.5f) {
                                                    quantityMap[idStr] = (qty - 0.5f).coerceAtLeast(0.5f)
                                                }
                                            },
                                        border = BorderStroke(1.dp, BgOverlay)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("-", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        }
                                    }
                                    Text(
                                        text = "${"%.1f".format(qty)}x",
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BgSurface,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable {
                                                quantityMap[idStr] = qty + 0.5f
                                            },
                                        border = BorderStroke(1.dp, BgOverlay)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("+", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        }
                                    }
                                }

                                // Edit button
                                Text(
                                    "Edit",
                                    color = CyanAccent,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { editingEntryId = idStr }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Meal type chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MealType.entries.forEach { meal ->
                val active = meal == selectedMeal
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) CyanAccent else BgSurface2,
                    modifier = Modifier.weight(1f).clickable { selectedMeal = meal }
                ) {
                    Text(
                        meal.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) BgBase else TextMuted
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                    )
                }
            }
        }

        // Log Button
        val checkedCount = entries.count { checkedMap[it.id.toString()] == true }
        Button(
            onClick = {
                val toSave = entries.filter { checkedMap[it.id.toString()] == true }.map { item ->
                    val idStr = item.id.toString()
                    val q = quantityMap[idStr] ?: 1f
                    val current = editedMap[idStr] ?: item
                    current.copy(
                        calories = (current.calories * q).toInt(),
                        protein = current.protein * q,
                        carbs = current.carbs * q,
                        fat = current.fat * q,
                        sugar = current.sugar?.let { it * q },
                        fiber = current.fiber?.let { it * q },
                        sodium = current.sodium?.let { it * q },
                        servingSizeGrams = current.servingSizeGrams?.let { it * q },
                        mealType = selectedMeal
                    )
                }
                onSave(toSave)
            },
            enabled = checkedCount > 0,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
            shape = RoundedCornerShape(14.dp)
        ) {
            val label = if (checkedCount == 1) "Log 1 Item" else "Log $checkedCount Items"
            Text("$label • $totalCalories kcal", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        }

        TextButton(onClick = onRetry) {
            Text("Try Again", color = TextMuted)
        }
    }

    // Edit Item Dialog
    editingEntryId?.let { idStr ->
        val itemToEdit = editedMap[idStr] ?: return@let
        var editableName by remember { mutableStateOf(itemToEdit.name) }
        var editableCalories by remember { mutableStateOf(itemToEdit.calories.toString()) }
        var editableProtein by remember { mutableStateOf(itemToEdit.protein.toString()) }
        var editableCarbs by remember { mutableStateOf(itemToEdit.carbs.toString()) }
        var editableFat by remember { mutableStateOf(itemToEdit.fat.toString()) }

        AlertDialog(
            onDismissRequest = { editingEntryId = null },
            title = { Text("Edit Item", color = TextPrimary, fontWeight = FontWeight.Bold) },
            containerColor = BgSurface,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableName,
                        onValueChange = { editableName = it },
                        label = { Text("Name", color = TextSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = BgSurface2,
                            unfocusedContainerColor = BgSurface2
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editableCalories,
                        onValueChange = { editableCalories = it },
                        label = { Text("Calories (kcal)", color = TextSecondary) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = BgSurface2,
                            unfocusedContainerColor = BgSurface2
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editableProtein,
                            onValueChange = { editableProtein = it },
                            label = { Text("Protein (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editableCarbs,
                            onValueChange = { editableCarbs = it },
                            label = { Text("Carbs (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editableFat,
                            onValueChange = { editableFat = it },
                            label = { Text("Fat (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val calories = editableCalories.toIntOrNull() ?: itemToEdit.calories
                        val protein = editableProtein.toDoubleOrNull() ?: itemToEdit.protein
                        val carbs = editableCarbs.toDoubleOrNull() ?: itemToEdit.carbs
                        val fat = editableFat.toDoubleOrNull() ?: itemToEdit.fat

                        editedMap[idStr] = itemToEdit.copy(
                            name = editableName,
                            calories = calories,
                            protein = protein,
                            carbs = carbs,
                            fat = fat
                        )
                        editingEntryId = null
                    }
                ) {
                    Text("Save", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntryId = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun MacroPill(label: String, value: String) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface2)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimary))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}
