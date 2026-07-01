package com.hectorta.chiefmunch.ui.exercise

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.ActivityType
import com.hectorta.chiefmunch.models.ExerciseEntry
import com.hectorta.chiefmunch.models.ExerciseIntensity
import com.hectorta.chiefmunch.ui.theme.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ─────────────────────────────────────────────────────────────
// Exercise Screen — log workouts & track calories burned
// Obsidian dark · Cyan accent
// ─────────────────────────────────────────────────────────────

@Composable
fun ExerciseScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: ExerciseViewModel = viewModel { ExerciseViewModel(container) }
    val state by vm.state.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 52.dp, start = 8.dp, end = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Text(
                    "Exercise Log",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                )
            }
        }

        // Today's burn summary
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BgSurface)
                    .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Today's Burn", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(
                        "${state.todayBurned} kcal",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Black,
                            color = CyanAccent,
                            fontSize = 28.sp
                        )
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .background(CyanAccentBg, CircleShape)
                ) {
                    Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Log New Exercise Card
        item {
            LogExerciseCard(state = state, vm = vm)
            Spacer(Modifier.height(20.dp))
        }

        // History
        if (state.logs.isNotEmpty()) {
            item {
                Text(
                    "History",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextSecondary),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            items(state.logs, key = { it.id.toString() }) { entry ->
                ExerciseHistoryRow(entry = entry, onDelete = { vm.deleteEntry(entry) })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LogExerciseCard(state: ExerciseUiState, vm: ExerciseViewModel) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Log Exercise",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = CyanAccent)
        )

        // Activity type selector
        Text("Activity", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        val activities = ActivityType.entries
        val cols = 4
        val rows = (activities.size + cols - 1) / cols
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in 0 until rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until cols) {
                        val idx = row * cols + col
                        if (idx < activities.size) {
                            val act = activities[idx]
                            val selected = act == state.selectedActivity
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) CyanAccent else BgOverlay)
                                    .clickable { vm.setActivity(act) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    act.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) BgBase else TextSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Duration slider
        Text(
            "Duration: ${state.durationMinutes} min",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
        Slider(
            value = state.durationMinutes.toFloat(),
            onValueChange = { vm.setDuration(it.toInt()) },
            valueRange = 5f..120f,
            steps = 22,
            colors = SliderDefaults.colors(
                thumbColor = CyanAccent,
                activeTrackColor = CyanAccent,
                inactiveTrackColor = BgOverlay
            )
        )

        // Intensity selector
        Text("Intensity", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExerciseIntensity.entries.forEach { intensity ->
                val sel = intensity == state.intensity
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) CyanAccent else BgOverlay)
                        .clickable { vm.setIntensity(intensity) }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        intensity.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (sel) BgBase else TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Estimated calories preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CyanAccentBg)
                .padding(vertical = 12.dp, horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Estimated Burn", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(
                "~${state.estimatedCalories} kcal",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, color = CyanAccent)
            )
        }

        // Log button
        Button(
            onClick = { vm.logExercise() },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase)
        ) {
            Text(
                "Add to Today's Log",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold)
            )
        }
    }
}

@Composable
private fun ExerciseHistoryRow(entry: ExerciseEntry, onDelete: () -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("MMM d · h:mm a")
    val zone = ZoneId.systemDefault()
    val dateStr = entry.timestamp.atZone(zone).format(formatter)
    val activityLabel = runCatching { ActivityType.valueOf(entry.activityType).displayName }.getOrDefault(entry.activityType)
    val intensityLabel = runCatching { ExerciseIntensity.valueOf(entry.intensity).label }.getOrDefault(entry.intensity)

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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                activityLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = TextPrimary)
            )
            Text(
                "$dateStr · ${entry.durationMinutes} min · $intensityLabel",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Text(
            "-${entry.caloriesBurned} kcal",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = CyanAccent)
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TextMuted, modifier = Modifier.size(18.dp))
        }
    }
}
