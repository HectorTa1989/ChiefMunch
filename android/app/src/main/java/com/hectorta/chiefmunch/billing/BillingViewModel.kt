package com.hectorta.chiefmunch.billing

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesError
import com.revenuecat.purchases.getOfferingsWith
import com.revenuecat.purchases.interfaces.ReceiveCustomerInfoCallback
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.purchaseWith
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Product data shown on the paywall card.
 */
data class ChiefMunchProduct(
    val productId: String,
    val title: String,
    val displayPrice: String,
    val detail: String,
    val badge: String?,
    internal val rcPackage: Package
)

/**
 * RevenueCat-backed billing ViewModel.
 *
 * Entitlement ID: "plus"
 * Offering ID   : "default"  (configured in RevenueCat dashboard)
 *
 * If RevenueCat SDK was not configured (no key in local.properties),
 * [products] stays empty and [isSubscribed] stays false — BYOK mode.
 */
class BillingViewModel : ViewModel() {

    companion object {
        const val ENTITLEMENT_PLUS = "plus"
    }

    private val _products = MutableStateFlow<List<ChiefMunchProduct>>(emptyList())
    val products: StateFlow<List<ChiefMunchProduct>> = _products.asStateFlow()

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing: StateFlow<Boolean> = _isPurchasing.asStateFlow()

    private val _purchaseError = MutableStateFlow<String?>(null)
    val purchaseError: StateFlow<String?> = _purchaseError.asStateFlow()

    init {
        loadOfferings()
        checkEntitlements()
    }

    // -------------------------------------------------------------------------
    // Load offerings
    // -------------------------------------------------------------------------

    private fun loadOfferings() {
        if (!Purchases.isConfigured) return
        Purchases.sharedInstance.getOfferingsWith(
            onError = { error -> _purchaseError.value = error.message },
            onSuccess = { offerings ->
                val default = offerings.current ?: return@getOfferingsWith
                val mapped = default.availablePackages.mapNotNull { pkg ->
                    val product = pkg.product
                    ChiefMunchProduct(
                        productId    = product.id,
                        title        = titleForId(product.id),
                        displayPrice = product.price.formatted,
                        detail       = detailForId(product.id, product.price.formatted),
                        badge        = badgeForId(product.id),
                        rcPackage    = pkg
                    )
                }.sortedBy { sortOrder(it.productId) }
                _products.value = mapped
            }
        )
    }

    // -------------------------------------------------------------------------
    // Entitlement check
    // -------------------------------------------------------------------------

    private fun checkEntitlements() {
        if (!Purchases.isConfigured) return
        Purchases.sharedInstance.getCustomerInfo(object : ReceiveCustomerInfoCallback {
            override fun onReceived(customerInfo: CustomerInfo) {
                _isSubscribed.value = customerInfo.entitlements[ENTITLEMENT_PLUS]?.isActive == true
            }
            override fun onError(error: PurchasesError) {
                // No-op: user stays on free tier
            }
        })
    }

    // -------------------------------------------------------------------------
    // Purchase
    // -------------------------------------------------------------------------

    fun purchase(product: ChiefMunchProduct, activity: Activity? = null) {
        if (!Purchases.isConfigured || activity == null) return
        _isPurchasing.value = true
        _purchaseError.value = null
        Purchases.sharedInstance.purchaseWith(
            purchaseParams = com.revenuecat.purchases.PurchaseParams.Builder(activity, product.rcPackage).build(),
            onError = { error, userCancelled ->
                _isPurchasing.value = false
                if (!userCancelled) _purchaseError.value = error.message
            },
            onSuccess = { _: StoreTransaction?, customerInfo: CustomerInfo ->
                _isPurchasing.value = false
                _isSubscribed.value = customerInfo.entitlements[ENTITLEMENT_PLUS]?.isActive == true
            }
        )
    }

    // -------------------------------------------------------------------------
    // Restore
    // -------------------------------------------------------------------------

    fun restorePurchases() {
        if (!Purchases.isConfigured) return
        viewModelScope.launch {
            Purchases.sharedInstance.getCustomerInfo(object : ReceiveCustomerInfoCallback {
                override fun onReceived(customerInfo: CustomerInfo) {
                    _isSubscribed.value = customerInfo.entitlements[ENTITLEMENT_PLUS]?.isActive == true
                }
                override fun onError(error: PurchasesError) {
                    _purchaseError.value = error.message
                }
            })
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun titleForId(id: String) = when {
        id.contains("yearly")  -> "Yearly"
        id.contains("monthly") -> "Monthly"
        id.contains("weekly")  -> "Weekly"
        else                   -> id
    }

    private fun badgeForId(id: String): String? = when {
        id.contains("yearly") -> "Best Value"
        else                  -> null
    }

    private fun detailForId(id: String, price: String) = when {
        id.contains("yearly")  -> "$price / year · save ~50%"
        id.contains("monthly") -> "$price / month"
        id.contains("weekly")  -> "$price / week"
        else                   -> price
    }

    private fun sortOrder(id: String) = when {
        id.contains("yearly")  -> 0
        id.contains("monthly") -> 1
        id.contains("weekly")  -> 2
        else                   -> 3
    }
}
