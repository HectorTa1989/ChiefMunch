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
        Text("v${com.hectorta.chiefmunch.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

        Spacer(Modifier.height(32.dp))

        // Links section
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AboutRow(
                icon = Icons.Outlined.PrivacyTip,
                label = "Privacy Policy",
                subtitle = "What leaves your device, and what doesn't",
                onClick = {
                    context.startActivity(
                        android.content.Intent(
                            context,
                            com.hectorta.chiefmunch.ui.privacy.PrivacyPolicyActivity::class.java
                        )
                    )
                }
            )
            AboutRow(
                icon = Icons.Outlined.Gavel,
                label = "Terms of Use",
                subtitle = "Subscriptions, AI estimates and your responsibilities",
                onClick = {
                    openUrl(context, com.hectorta.chiefmunch.ui.privacy.PrivacyPolicyActivity.TERMS_URL)
                }
            )
            // Hidden until a support address is configured, so no dead row ships.
            if (com.hectorta.chiefmunch.BuildConfig.SUPPORT_EMAIL.isNotBlank()) {
                AboutRow(
                    icon = Icons.Outlined.Feedback,
                    label = "Send Feedback",
                    subtitle = com.hectorta.chiefmunch.BuildConfig.SUPPORT_EMAIL,
                    onClick = {
                        openUrl(context, "mailto:${com.hectorta.chiefmunch.BuildConfig.SUPPORT_EMAIL}?subject=ChiefMunch%20feedback")
                    }
                )
            }
            AboutRow(
                icon = Icons.Outlined.Star,
                label = "Rate on Google Play",
                subtitle = "Help others discover ChiefMunch",
                onClick = {
                    val id = context.packageName
                    if (!openUrl(context, "market://details?id=$id")) {
                        openUrl(context, "https://play.google.com/store/apps/details?id=$id")
                    }
                }
            )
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
private fun AboutRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgSurface)
            .border(1.dp, BgOverlay, RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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

/** Opens [url] in whatever app handles it. Returns false when nothing can. */
private fun openUrl(context: android.content.Context, url: String): Boolean = try {
    context.startActivity(
        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    true
} catch (e: android.content.ActivityNotFoundException) {
    false
}
