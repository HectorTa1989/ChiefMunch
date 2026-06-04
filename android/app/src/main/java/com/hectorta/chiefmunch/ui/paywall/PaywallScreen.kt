package com.hectorta.chiefmunch.ui.paywall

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.billing.BillingViewModel
import com.hectorta.chiefmunch.billing.ChiefMunchProduct
import com.hectorta.chiefmunch.ui.theme.AppColors

/**
 * Full-screen paywall shown when:
 *  - Free user exhausts their 4 lifetime food-scan quota, or
 *  - User navigates to Upgrade in Settings.
 *
 * Product data is loaded from RevenueCat via [BillingViewModel].
 * If RevenueCat returns no products (SDK not configured, no network),
 * the screen shows a spinner until [BillingViewModel.products] resolves
 * or [BillingViewModel.error] is set.
 */
@Composable
fun PaywallScreen(
    billingViewModel: BillingViewModel,
    onDismiss: () -> Unit
) {
    val products by billingViewModel.products.collectAsState()
    val isPurchasing by billingViewModel.isPurchasing.collectAsState()
    val isSubscribed by billingViewModel.isSubscribed.collectAsState()
    val error by billingViewModel.purchaseError.collectAsState()

    var selected by remember { mutableStateOf<ChiefMunchProduct?>(null) }

    // Auto-select yearly (best value) when products load
    LaunchedEffect(products) {
        if (selected == null) {
            selected = products.firstOrNull { it.productId.contains("yearly") }
                ?: products.firstOrNull()
        }
    }

    // Dismiss automatically after successful purchase
    LaunchedEffect(isSubscribed) {
        if (isSubscribed) onDismiss()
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
                text = "No API key needed. Unlimited AI food analysis,\nvoice logging, and your personal nutrition Coach.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            // Product cards
            if (products.isEmpty()) {
                CircularProgressIndicator(color = AppColors.Calorie)
            } else {
                products.forEach { product ->
                    ProductCard(
                        product = product,
                        isSelected = selected?.productId == product.productId,
                        onClick = { selected = product }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            Spacer(Modifier.height(20.dp))

            // Feature list
            listOf(
                "30 AI food photo scans per day",
                "20 voice transcriptions per day",
                "20 Coach messages per day",
                "Health Connect & HealthKit sync",
                "Home-screen widgets",
                "Switch back to BYOK anytime"
            ).forEach { FeatureRow(it) }

            Spacer(Modifier.height(24.dp))

            // Error
            if (error != null) {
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
                    selected?.let { billingViewModel.purchase(it) }
                },
                enabled = selected != null && !isPurchasing,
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
                        text = selected?.let { "Subscribe · ${it.displayPrice}" } ?: "Subscribe",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Restore purchases
            TextButton(onClick = { billingViewModel.restorePurchases() }) {
                Text(
                    text = "Restore Purchases",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Subscription auto-renews. Cancel anytime in your Store account.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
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
                product.detail,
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
