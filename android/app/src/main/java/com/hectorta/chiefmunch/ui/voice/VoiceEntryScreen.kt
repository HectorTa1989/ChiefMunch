package com.hectorta.chiefmunch.ui.voice

import android.Manifest
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────
// Voice Entry — Speech-to-text → AI analysis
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

    // Permission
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
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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

        Spacer(Modifier.height(32.dp))

        if (!hasPermission) {
            Text("Microphone permission required", color = TextMuted)
        } else {
            // Transcript display
            if (uiState.transcript.isNotEmpty()) {
                Text(
                    "\"${uiState.transcript}\"",
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgSurface)
                        .padding(16.dp)
                )
                Spacer(Modifier.height(16.dp))
            }

            if (uiState.isListening) {
                Text("Listening...", color = CyanAccent)
                Spacer(Modifier.height(16.dp))
            }

            if (uiState.isAnalyzing) {
                CircularProgressIndicator(color = CyanAccent)
                Spacer(Modifier.height(16.dp))
                Text("Analyzing...", color = CyanAccent)
            }

            // Mic button
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(if (uiState.isListening) MaterialTheme.colorScheme.error else CyanAccent)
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
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(Modifier.height(24.dp))

            // Result
            uiState.result?.let { entry ->
                VoiceResultCard(
                    entry = entry,
                    onSave = {
                        scope.launch {
                            vm.saveResult()
                            onBack()
                        }
                    },
                    onRetry = { vm.retry() }
                )
            }

            uiState.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun VoiceResultCard(
    entry: FoodEntry,
    onSave: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgSurface)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(entry.name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("%.0f kcal".format(entry.calories.toDouble()), color = CyanAccent, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("P: %.1fg · C: %.1fg · F: %.1fg".format(entry.protein, entry.carbs, entry.fat), color = TextSecondary)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TextButton(onClick = onRetry) { Text("Retry", color = TextMuted) }
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase)
            ) {
                Text("Save")
            }
        }
    }
}
