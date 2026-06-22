package com.hectorta.chiefmunch.ui.progress

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.foundation.Canvas
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*
import com.hectorta.chiefmunch.ui.home.WeightSliderDialog
import com.hectorta.chiefmunch.models.WeightEntry
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ChevronRight
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ─────────────────────────────────────────────────────────────
// Progress Screen — matches progress_and_insights stitch
// Obsidian dark · Cyan charts · time-filter tabs
// ─────────────────────────────────────────────────────────────

private enum class TimeRange(val label: String) { W1("1W"), M1("1M"), M3("3M"), ALL("All") }

@Composable
fun ProgressScreen(container: AppContainer) {
    val vm: ProgressViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        ProgressViewModel(container)
    }
    val uiState by vm.uiState.collectAsState()
    var selectedRange by remember { mutableStateOf(TimeRange.M1) }
    var showLogWeightDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        // Header
        Text(
            "Progress & Insights",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            ),
            modifier = Modifier.padding(start = 20.dp, top = 56.dp, end = 20.dp, bottom = 16.dp)
        )

        // Time range pill selector (matches stitch)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgSurface)
                .border(1.dp, BgOverlay, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TimeRange.entries.forEach { range ->
                val isSelected = range == selectedRange
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) CyanAccent else BgSurface)
                        .clickable { selectedRange = range; vm.setRange(range.name) }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        range.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) BgBase else TextSecondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp)
        ) {
            // ── Weight card
            ProgressCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Weight", style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold, color = TextPrimary
                    ))
                    Button(
                        onClick = { showLogWeightDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                        shape = RoundedCornerShape(100.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = BgBase, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Log Weight", color = BgBase, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(16.dp))

                // Weight line chart
                if (uiState.weightData.isNotEmpty()) {
                    WeightLineChart(
                        data = uiState.weightData,
                        modifier = Modifier.fillMaxWidth().height(140.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    // X-axis labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        uiState.weightXLabels.forEach { label ->
                            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().height(100.dp)
                    ) {
                        Text("No weight data yet", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Column {
                        Text(uiState.currentWeight, style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold, color = TextPrimary
                        ))
                        Text("Current", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(uiState.goalWeight, style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold, color = TextSecondary
                        ))
                        Text("Goal", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = BgOverlay)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showHistoryDialog = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Weight History", style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold, color = TextPrimary
                        ))
                        Text("${uiState.weightEntryCount} entries – tap to view or delete",
                            style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted)
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Calories bar chart card
            ProgressCard {
                Text("Calories", style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold, color = TextPrimary
                ))
                Spacer(Modifier.height(16.dp))
                if (uiState.calorieData.isNotEmpty()) {
                    CalorieBarChart(
                        data = uiState.calorieData,
                        avg = uiState.calorieAvg,
                        goal = uiState.calorieGoal,
                        modifier = Modifier.fillMaxWidth().height(180.dp)
                    )
                } else {
                    Box(contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().height(120.dp)) {
                        Text("No calorie data yet", color = TextMuted)
                    }
                }
            }

            Spacer(Modifier.height(100.dp))
        }

        if (showLogWeightDialog) {
            val latestWeight = uiState.rawWeightEntries.lastOrNull()?.weightKg ?: 70.0
            WeightSliderDialog(
                currentWeight = latestWeight,
                onSave = { kg ->
                    vm.logWeight(kg)
                    showLogWeightDialog = false
                },
                onDismiss = { showLogWeightDialog = false }
            )
        }

        if (showHistoryDialog) {
            WeightHistoryDialog(
                entries = uiState.rawWeightEntries,
                useMetric = uiState.useMetric,
                onDelete = { entry ->
                    vm.deleteWeightEntry(entry)
                },
                onDismiss = { showHistoryDialog = false }
            )
        }
    }
}

@Composable
fun WeightHistoryDialog(
    entries: List<WeightEntry>,
    useMetric: Boolean,
    onDelete: (WeightEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a") }
    val zone = remember { ZoneId.systemDefault() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = {
            Text(
                text = "Weight History",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            if (entries.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(100.dp)
                ) {
                    Text("No history yet", color = TextMuted)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries.sortedByDescending { it.date }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(BgSurface2)
                                .border(1.dp, BgOverlay, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val weightVal = if (useMetric) entry.weightKg else entry.weightKg * 2.20462
                                val unitStr = if (useMetric) "kg" else "lb"
                                Text(
                                    text = "%.1f $unitStr".format(weightVal),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                )
                                Text(
                                    text = entry.date.atZone(zone).format(formatter),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            IconButton(onClick = { onDelete(entry) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = CyanAccent, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ProgressCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
            .padding(20.dp),
        content = content
    )
}

// ─────────────────────────────────────────────────────────────
// Weight line chart — cyan line with gradient fill
// ─────────────────────────────────────────────────────────────

@Composable
fun WeightLineChart(data: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (data.size < 2) return@Canvas
        val min = data.min()
        val max = data.max()
        val range = if (max > min) max - min else 1f

        val xStep = size.width / (data.size - 1)
        val pts = data.mapIndexed { i, v ->
            val x = i * xStep
            val y = size.height - ((v - min) / range) * size.height * 0.85f - size.height * 0.05f
            androidx.compose.ui.geometry.Offset(x, y)
        }

        // Gradient fill under line
        val fillPath = Path().apply {
            moveTo(pts.first().x, size.height)
            pts.forEach { lineTo(it.x, it.y) }
            lineTo(pts.last().x, size.height)
            close()
        }
        drawPath(
            fillPath,
            brush = Brush.verticalGradient(
                listOf(CyanAccent.copy(alpha = 0.25f), CyanAccent.copy(alpha = 0f))
            )
        )

        // Line
        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(
            linePath,
            color = CyanAccent,
            style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Dots
        pts.forEach { pt ->
            drawCircle(color = BgSurface, radius = 5f, center = pt)
            drawCircle(color = CyanAccent, radius = 4f, center = pt,
                style = Stroke(width = 1.5f))
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Calorie bar chart — cyan bars with avg dashed line
// ─────────────────────────────────────────────────────────────

@Composable
fun CalorieBarChart(
    data: List<Int>,
    avg: Int,
    goal: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (data.isEmpty()) return@Canvas
        val maxVal = (data.max() * 1.1f).coerceAtLeast(1f)
        val barWidth = (size.width / data.size) * 0.6f
        val gap      = (size.width / data.size) * 0.4f
        val chartH   = size.height * 0.85f
        val baseY    = size.height

        data.forEachIndexed { i, v ->
            val x   = i * (size.width / data.size) + gap / 2
            val barH = (v / maxVal) * chartH
            val top  = baseY - barH
            drawRoundRect(
                color = CyanAccent,
                topLeft = androidx.compose.ui.geometry.Offset(x, top),
                size = androidx.compose.ui.geometry.Size(barWidth, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
            )
        }

        // Avg dashed line
        if (avg > 0) {
            val avgY = baseY - (avg / maxVal) * chartH
            val dashLen = 12f
            val gap2 = 8f
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = TextMuted,
                    start = androidx.compose.ui.geometry.Offset(x, avgY),
                    end   = androidx.compose.ui.geometry.Offset((x + dashLen).coerceAtMost(size.width), avgY),
                    strokeWidth = 1.5f
                )
                x += dashLen + gap2
            }
        }
    }
}
