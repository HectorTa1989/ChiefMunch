package com.hectorta.chiefmunch.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun EmailLoggingScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var syncToken by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val existingToken = container.prefs.emailSyncToken.first()
        if (existingToken.isNullOrBlank()) {
            val newToken = UUID.randomUUID().toString().substring(0, 8)
            container.prefs.setEmailSyncToken(newToken)
            syncToken = newToken
        } else {
            syncToken = existingToken
        }
    }

    val forwardingEmail = "log+$syncToken@log.chiefmunch.app"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 56.dp, end = 20.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Email Logging",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold, color = TextPrimary
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Hero card explanation
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = BgSurface,
                border = BorderStroke(1.dp, BgOverlay),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        "Zero-UI Logging",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimary)
                    )
                    Text(
                        "Forward receipt confirmation emails from UberEats, DoorDash, Grubhub, or restaurants to your personal email inbox below, and ChiefMunch will automatically parse the dishes, compute macros, and log them into your diary.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )
                }
            }

            // Inbox address card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "YOUR PERSONAL DIARY EMAIL",
                    style = MaterialTheme.typography.labelSmall.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgSurface)
                        .border(1.dp, CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                        .clickable {
                            clipboardManager.setText(AnnotatedString(forwardingEmail))
                            Toast.makeText(context, "Email copied to clipboard!", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = forwardingEmail,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold, color = TextPrimary
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap to copy address",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Actions card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BgSurface,
                border = BorderStroke(1.dp, BgOverlay),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "Diary Sync Status",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, color = TextPrimary)
                    )
                    Text(
                        "Forwarded receipts can take up to 2 minutes to parse. You can trigger a manual check here to sync immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Button(
                        onClick = {
                            if (syncToken.isNotBlank()) {
                                scope.launch {
                                    isSyncing = true
                                    try {
                                        val count = container.foodRepository.syncEmailIngestedEntries(syncToken)
                                        if (count > 0) {
                                            Toast.makeText(context, "Success! Ingested and logged $count meals.", Toast.LENGTH_LONG).show()
                                        } else {
                                            Toast.makeText(context, "No new parsed meals found in queue.", Toast.LENGTH_SHORT).show()
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Sync failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isSyncing = false
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        enabled = !isSyncing
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(color = BgBase, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sync Forwarded Receipts", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }

            // Tips Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "TIPS FOR BEST PARSING",
                    style = MaterialTheme.typography.labelSmall.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                )
                
                BulletRow("Forward the original official email receipt (not screenshots or print-outs).")
                BulletRow("Currently supports UberEats, DoorDash, Starbucks, and major restaurant email confirmations.")
                BulletRow("Macros are calculated using Gemini AI; you can edit serving quantities in your history if they need tweaking.")
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun BulletRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("•", style = MaterialTheme.typography.bodyMedium, color = CyanAccent)
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextSecondary, lineHeight = 18.sp)
    }
}
