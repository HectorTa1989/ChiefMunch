package com.hectorta.chiefmunch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionalNutrientGoalsScreen(container: AppContainer, onBack: () -> Unit) {
    Scaffold(
        containerColor = BgBase,
        topBar = {
            TopAppBar(
                title = { Text("Optional Nutrient Goals", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = CyanAccent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgSurface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgBase)
                .padding(padding)
        ) {
            Text(
                "Optional nutrient goals (fiber, sodium, vitamins, etc.) coming in v1.1.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}
