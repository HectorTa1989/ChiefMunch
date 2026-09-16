package com.hectorta.chiefmunch.ui.privacy

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Privacy / data-use disclosure.
 *
 * This activity exists for two separate reasons and both are required:
 *
 *  1. **Health Connect.** Google requires any app declaring Health Connect
 *     permissions to handle `ACTION_SHOW_PERMISSIONS_RATIONALE` (and, on
 *     Android 14+, `VIEW_PERMISSION_USAGE` with the HEALTH_PERMISSIONS
 *     category). Without it the app is rejected.
 *  2. **Play Data Safety.** The store listing needs a policy URL, and users
 *     need somewhere in-app to read what actually leaves their device.
 */
class PrivacyPolicyActivity : ComponentActivity() {

    companion object {
        /**
         * Publicly hosted copy of this policy. Play requires a reachable URL on
         * the store listing, and it must say the same things this screen does.
         */
        const val POLICY_URL = "https://chiefmunch-email-worker.hectorta1989.workers.dev/privacy"

        /** Terms of Use, served by the same Worker. */
        const val TERMS_URL = "https://chiefmunch-email-worker.hectorta1989.workers.dev/terms"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    PrivacyPolicyContent(onClose = { finish() })
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicyContent(onClose: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            "Privacy & your data",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
        )
        Spacer(Modifier.height(16.dp))

        Section(
            "What leaves your device",
            "When you analyse a meal by photo, voice, or text, that photo or text is " +
                "sent to an AI provider to be analysed. Unless you supplied your own API " +
                "key, it goes through our processing service to Google Gemini or " +
                "Cloudflare Workers AI; with your own key, it goes directly to the provider " +
                "you chose. Either way it is processed under that provider's terms. " +
                "Barcode lookups query Open Food Facts, and nutrition lookups query USDA " +
                "FoodData Central and FatSecret."
        )
        Section(
            "What stays on your device",
            "Your food log, weight and body-fat history, goals, profile, and chat " +
                "history are stored only on this device. We have no account system and " +
                "no server-side copy of your log. Uninstalling the app deletes it."
        )
        Section(
            "Usage limits",
            "To enforce daily limits on AI requests that run on our service, we count " +
                "requests per day against a random app identifier and a one-way hash of " +
                "your network address that changes daily. We never store your IP address " +
                "itself, and we don't keep the photos or text you send. These counters are " +
                "deleted automatically within three days. Requests you make with your own " +
                "API key go straight to that provider and aren't counted."
        )
        Section(
            "Email logging (optional)",
            "If you forward receipts to your personal ChiefMunch address, we extract the " +
                "food items and hold them on our service until the app fetches them, for " +
                "at most seven days, then delete them."
        )
        Section(
            "Health Connect",
            "If you enable Health Connect, ChiefMunch reads steps, sleep, active " +
                "calories, weight and body fat to inform your targets and Coach, and " +
                "writes back nutrition, weight and body fat you log here. When you ask " +
                "the Coach something, today's steps, sleep and active calories are " +
                "included in that message to the AI provider. Health data is never " +
                "stored on our servers, used for advertising, or sold. You can revoke " +
                "access at any time in Health Connect."
        )
        Section(
            "Location",
            "Only if you tap to add restaurant context and grant location access: " +
                "your current position is looked up with the device's geocoding service " +
                "(Google Play services) to find the restaurant you're at, and that " +
                "restaurant's name is sent with your meal to the AI provider. Coordinates " +
                "are not stored and are never sent to our servers. The feature is optional " +
                "and the app works fully without it."
        )
        Section(
            "Subscriptions",
            "Purchases are processed by Google Play (or the App Store) and managed by " +
                "RevenueCat, which receives a random app user ID and your purchase " +
                "history to confirm your subscription. We never see your payment details. " +
                "Our AI service checks that same random ID with RevenueCat to apply your " +
                "plan's limits."
        )
        Section(
            "API keys",
            "Any API key you enter is encrypted on-device and is sent only to the " +
                "provider it belongs to. We never receive it."
        )
        Section(
            "What we don't do",
            "No advertising, no analytics SDKs, no selling or sharing of personal data, " +
                "and no third-party tracking."
        )

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(PrivacyPolicyActivity.POLICY_URL))
            )
        }) { Text("Read the full policy online") }

        Spacer(Modifier.height(16.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Section(title: String, body: String) {
    Spacer(Modifier.height(16.dp))
    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
    Spacer(Modifier.height(4.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium)
}
