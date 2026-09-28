package com.hectorta.chiefmunch.ui.paywall

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.billing.BillingMode
import com.hectorta.chiefmunch.billing.ChiefMunchProduct
import com.hectorta.chiefmunch.billing.PlanPeriod
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Offering
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.ui.revenuecatui.Paywall
import com.revenuecat.purchases.ui.revenuecatui.PaywallListener
import com.revenuecat.purchases.ui.revenuecatui.PaywallOptions
import com.hectorta.chiefmunch.billing.EntitlementGate
import com.hectorta.chiefmunch.ui.theme.AppColors

/**
 * Full-screen paywall, shown when a free user exhausts the daily AI allowance
 * or taps Upgrade in Settings.
 *
 * The BYOK escape hatch at the bottom is deliberate and load-bearing, not a
 * footnote: ChiefMunch's pitch is that you can always opt out of paying by
 * supplying your own API key. A paywall that hides that would make the claim
 * dishonest.
 */
@Composable
fun PaywallScreen(
    container: AppContainer,
    onDismiss: () -> Unit,
    onUseOwnKey: () -> Unit
) {
    val billing = container.billing
    val offering by billing.currentOffering.collectAsState()
    val isSubscribed by billing.isSubscribed.collectAsState()

    // Refresh on entry so a subscription bought on another device shows up.
    LaunchedEffect(Unit) { billing.refresh() }

    // Dismiss automatically after successful purchase
    LaunchedEffect(isSubscribed) {
        if (isSubscribed) onDismiss()
    }

    // With RevenueCat configured, the paywall is the one designed in the
    // RevenueCat dashboard (or RevenueCat's default layout until one is), so
    // copy, layout and pricing can change — and be A/B tested with
    // Experiments — without an app update. The custom screen covers the debug
    // test store and key-less builds.
    val current = offering
    if (billing.mode == BillingMode.REVENUECAT && current != null) {
        DashboardPaywall(container, current, onDismiss, onUseOwnKey)
    } else if (billing.mode == BillingMode.REVENUECAT) {
        // Offerings still loading: RevenueCat resolves the current one itself.
        DashboardPaywall(container, null, onDismiss, onUseOwnKey)
    } else {
        CustomPaywall(container, onDismiss, onUseOwnKey)
    }
}

@Composable
private fun DashboardPaywall(
    container: AppContainer,
    offering: Offering?,
    onDismiss: () -> Unit,
    onUseOwnKey: () -> Unit
) {
    val billing = container.billing
    val options = remember(offering) {
        PaywallOptions.Builder(dismissRequest = onDismiss)
            .apply { if (offering != null) setOffering(offering) }
            .setShouldDisplayDismissButton(true)
            .setListener(object : PaywallListener {
                override fun onPurchaseCompleted(customerInfo: CustomerInfo, storeTransaction: StoreTransaction) =
                    billing.applyCustomerInfo(customerInfo)
                override fun onRestoreCompleted(customerInfo: CustomerInfo) =
                    billing.applyCustomerInfo(customerInfo)
            })
            .build()
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Paywall(options)
        }
        // The BYOK escape hatch can't be placed inside a dashboard paywall,
        // so it sits beneath it rather than being dropped.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Don't want to subscribe?",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onUseOwnKey) {
                Text("Use my own API key", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CustomPaywall(
    container: AppContainer,
    onDismiss: () -> Unit,
    onUseOwnKey: () -> Unit
) {
    val billing = container.billing
    val products by billing.products.collectAsState()
    val isPurchasing by billing.isPurchasing.collectAsState()
    val error by billing.purchaseError.collectAsState()

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var selected by remember { mutableStateOf<ChiefMunchProduct?>(null) }

    // Auto-select yearly (best value) when products load
    LaunchedEffect(products) {
        if (selected == null) {
            selected = products.firstOrNull { it.period == PlanPeriod.YEARLY }
                ?: products.firstOrNull()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Close button
            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Spacer(Modifier.height(8.dp))

            // Hero icon + title
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(listOf(AppColors.Accent, AppColors.AccentGlow))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "ChiefMunch Plus",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "No API key needed. Higher daily AI limits, with\nGemini 2.5 Flash first for scans and your Coach.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            // Product cards, or an honest explanation when there is nothing to show.
            when {
                products.isNotEmpty() -> {
                    if (billing.mode == BillingMode.DEBUG_TEST_STORE) {
                        UnavailableNotice("Test store (debug build): no real charges.")
                        Spacer(Modifier.height(10.dp))
                    }
                    products.forEach { product ->
                        ProductCard(
                            product = product,
                            isSelected = selected?.id == product.id,
                            onClick = { selected = product }
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
                billing.mode == BillingMode.UNAVAILABLE -> {
                    UnavailableNotice(
                        "Subscriptions aren't available in this build. " +
                            "You can still use ChiefMunch with your own API key."
                    )
                }
                error != null -> {
                    UnavailableNotice("Couldn't load subscription options. $error")
                }
                else -> {
                    CircularProgressIndicator(color = AppColors.Calorie)
                }
            }

            Spacer(Modifier.height(20.dp))

            // Feature list. Numbers come from EntitlementGate so the paywall
            // can't drift out of sync with what the app actually enforces.
            listOf(
                // Only what Plus actually adds. Health Connect, widgets and the
                // rest of the app are free for everyone, so they aren't listed.
                "${EntitlementGate.PLUS_SCANS_PER_DAY} AI food scans per day (free: ${EntitlementGate.FREE_SCANS_PER_DAY})",
                "${EntitlementGate.PLUS_COACH_PER_DAY} Coach messages per day (free: ${EntitlementGate.FREE_COACH_PER_DAY})",
                "Gemini 2.5 Flash first for photo analysis and Coach",
                "No API key or AI account needed"
            ).forEach { FeatureRow(it) }

            Spacer(Modifier.height(24.dp))

            // Error (shown alongside products; the empty-state above covers the rest)
            if (error != null && products.isNotEmpty()) {
                Text(
                    text = error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
            }

            // Subscribe button
            Button(
                onClick = {
                    val act = activity ?: return@Button
                    selected?.let { billing.purchase(act, it) }
                },
                enabled = selected != null && !isPurchasing && activity != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Calorie)
            ) {
                if (isPurchasing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = when {
                            selected?.offerTerms != null -> "Start free trial"
                            selected != null -> "Subscribe · ${selected!!.displayPrice}"
                            else -> "Subscribe"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Restore purchases
            TextButton(onClick = { billing.restorePurchases() }) {
                Text(
                    text = "Restore Purchases",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Spacer(Modifier.height(16.dp))

            // ── The escape hatch ──────────────────────────────────────────
            Text(
                text = "Don't want to subscribe?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Add your own AI provider key and ChiefMunch is free and " +
                    "unlimited — forever. You pay the provider directly, we take nothing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onUseOwnKey,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Use my own API key", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(12.dp))

            // Store policies require the price, billing period and any trial
            // terms to be stated clearly next to the purchase button.
            Text(
                text = listOfNotNull(
                    // Trial terms carry no full stop of their own, and without one
                    // this ran into the next sentence: "…/ year Renews automatically".
                    selected?.let { (it.offerTerms ?: it.detail).trimEnd('.') + "." },
                    if (selected?.period == PlanPeriod.LIFETIME) {
                        "A one-off purchase, not a subscription: nothing renews."
                    } else {
                        "Renews automatically until cancelled. Cancel anytime in Google Play " +
                            "subscriptions, at least 24 hours before renewal to avoid the next charge."
                    }
                ).joinToString(" "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Walks the ContextWrapper chain to find the hosting Activity. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun UnavailableNotice(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun ProductCard(
    product: ChiefMunchProduct,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) AppColors.Calorie else MaterialTheme.colorScheme.outline
    val bg = if (isSelected)
        AppColors.Calorie.copy(alpha = 0.08f)
    else
        MaterialTheme.colorScheme.surface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(product.title, fontWeight = FontWeight.SemiBold)
                if (product.badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppColors.Calorie)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            product.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                product.offerTerms ?: product.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            product.displayPrice,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) AppColors.Calorie else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun FeatureRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = AppColors.Calorie,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
