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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// Recent Meals — shows recent + favorite entries to re-log
// ─────────────────────────────────────────────────────────────

@Composable
fun RecentMealsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: RecentMealsViewModel = viewModel { RecentMealsViewModel(container) }
    val entries by vm.entries.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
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
                "Recent Meals",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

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
        Text("+", color = CyanAccent, fontWeight = FontWeight.Bold)
    }
}
