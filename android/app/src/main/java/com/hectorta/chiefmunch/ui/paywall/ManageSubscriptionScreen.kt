package com.hectorta.chiefmunch.ui.paywall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.billing.BillingMode
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.customercenter.CustomerCenterListener
import com.revenuecat.purchases.ui.revenuecatui.customercenter.CustomerCenter
import com.revenuecat.purchases.ui.revenuecatui.customercenter.CustomerCenterOptions

/**
 * Self-service subscription management: cancel, restore, get help.
 *
 * Uses RevenueCat's Customer Center, so the user never has to hunt through
 * Play Store settings to cancel — the "cancel in one tap" half of the
 * no-dark-patterns promise the paywall makes.
 */
@Composable
fun ManageSubscriptionScreen(container: AppContainer, onDismiss: () -> Unit) {
    val billing = container.billing
    when (billing.mode) {
        BillingMode.REVENUECAT -> CustomerCenter(
            modifier = Modifier.fillMaxSize(),
            options = CustomerCenterOptions.Builder()
                .setListener(object : CustomerCenterListener {
                    override fun onRestoreCompleted(customerInfo: CustomerInfo) =
                        billing.applyCustomerInfo(customerInfo)
                })
                .build(),
            onDismiss = {
                // Pick up a cancellation or refund made inside Customer Center.
                billing.refresh()
                onDismiss()
            }
        )
        BillingMode.DEBUG_TEST_STORE -> TestStoreManage(container, onDismiss)
        BillingMode.UNAVAILABLE -> LaunchedEffect(Unit) { onDismiss() }
    }
}

@Composable
private fun TestStoreManage(container: AppContainer, onDismiss: () -> Unit) {
    val billing = container.billing
    val isSubscribed by billing.isSubscribed.collectAsState()
    val plan by billing.activePlan.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "Manage subscription",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Test store (debug build): no real charges.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Text(
            if (isSubscribed) "ChiefMunch Plus · ${plan ?: "active"}" else "No active subscription",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        if (isSubscribed) {
            OutlinedButton(onClick = { billing.cancelTestSubscription() }, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel subscription")
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}
