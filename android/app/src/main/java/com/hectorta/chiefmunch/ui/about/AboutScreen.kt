package com.hectorta.chiefmunch.ui.about

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.ui.theme.*

@Composable
fun AboutScreen(container: AppContainer) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(56.dp))

        // App icon placeholder
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CyanAccent)
        ) {
            Text("CM", fontSize = 32.sp, fontWeight = FontWeight.Black, color = BgBase)
        }

        Spacer(Modifier.height(16.dp))

        Text("ChiefMunch", style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.ExtraBold, color = TextPrimary
        ))
        Text("v1.0.0", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

        Spacer(Modifier.height(32.dp))

        // Links section
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AboutRow(icon = Icons.Outlined.Code,       label = "Source Code",      subtitle = "github.com/HectorTa1989/chiefmunch")
            AboutRow(icon = Icons.Outlined.PrivacyTip, label = "Privacy Policy",   subtitle = "No data collected or sold")
            AboutRow(icon = Icons.Outlined.Feedback,   label = "Send Feedback",    subtitle = "Open a GitHub issue")
            AboutRow(icon = Icons.Outlined.Star,       label = "Rate on Play Store", subtitle = "Help others discover ChiefMunch")
        }

        Spacer(Modifier.height(24.dp))

        // Open source credits
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BgSurface)
                .border(1.dp, BgOverlay, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Text("Built on open source", style = MaterialTheme.typography.labelLarge, color = CyanAccent)
            Spacer(Modifier.height(8.dp))
            Text(
                "ChiefMunch is a commercial white-label of fud-ai by Apoorv Darshan (MIT License). " +
                "Uses Open Food Facts (ODbL), Jetpack Compose, RevenueCat SDK, and Android Speech Recognition.",
                style = MaterialTheme.typography.bodySmall, color = TextSecondary
            )
        }

        Spacer(Modifier.height(100.dp))
    }
}

@Composable
private fun AboutRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}
