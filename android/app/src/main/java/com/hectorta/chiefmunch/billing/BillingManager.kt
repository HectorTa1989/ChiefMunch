package com.hectorta.chiefmunch.billing

import android.app.Activity
import android.content.Context
import com.hectorta.chiefmunch.BuildConfig
import com.revenuecat.purchases.CustomerInfo
import com.revenuecat.purchases.Offering
import com.revenuecat.purchases.Package
import com.revenuecat.purchases.PackageType
import com.revenuecat.purchases.PurchaseParams
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.getCustomerInfoWith
import com.revenuecat.purchases.getOfferingsWith
import com.revenuecat.purchases.interfaces.UpdatedCustomerInfoListener
import com.revenuecat.purchases.models.Period
import com.revenuecat.purchases.models.StoreTransaction
import com.revenuecat.purchases.purchaseWith
import com.revenuecat.purchases.restorePurchasesWith
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How purchases are being handled in this build. */
enum class BillingMode {
    /** RevenueCat is configured with a real API key. */
    REVENUECAT,

    /**
     * Debug build with no RevenueCat key: a local stand-in store so the paywall,
     * Plus tier and cancellation flow can be exercised end to end. Never
     * available in release builds, and labelled as a test store in the UI.
     */
    DEBUG_TEST_STORE,

    /** Release build with no key: subscriptions are simply unavailable. */
    UNAVAILABLE
}

enum class PlanPeriod { YEARLY, MONTHLY, WEEKLY, OTHER }

/** One purchasable plan, as shown on the paywall. */
data class ChiefMunchProduct(
    val id: String,
    val period: PlanPeriod,
    val title: String,
    val displayPrice: String,
    /** Price with its billing period, e.g. "$29.99 / year". */
    val detail: String,
    val badge: String?,
    /**
     * Free-trial or intro-offer terms, e.g. "7-day free trial, then $29.99 / year".
     * Store policies require these to be stated before purchase, so the paywall
     * shows this verbatim when present.
     */
    val offerTerms: String?,
    internal val rcPackage: Package?
)

/**
 * Application-scoped purchases facade and the single source of truth for
 * entitlement state.
 *
 * Entitlement ID: "plus". Plans come from the RevenueCat *current* offering.
 *
 * Lives in [com.hectorta.chiefmunch.AppContainer] rather than a ViewModel
 * because non-UI code needs it too: [EntitlementGate] meters AI usage by tier
 * and [ProxyAuthInterceptor] tells the proxy which tier to verify.
 */
class BillingManager(context: Context) {

    companion object {
        const val ENTITLEMENT_PLUS = "plus"
        private const val TEST_STORE_PREFS = "chiefmunch_test_store"
        private const val TEST_STORE_ACTIVE = "plusActive"
        private const val TEST_STORE_PLAN = "plusPlan"
    }

    private val testStorePrefs = context.applicationContext
        .getSharedPreferences(TEST_STORE_PREFS, Context.MODE_PRIVATE)

    private val _products = MutableStateFlow<List<ChiefMunchProduct>>(emptyList())
    val products: StateFlow<List<ChiefMunchProduct>> = _products.asStateFlow()

    /** The current RevenueCat offering, used to render a dashboard-designed paywall. */
    private val _currentOffering = MutableStateFlow<Offering?>(null)
    val currentOffering: StateFlow<Offering?> = _currentOffering.asStateFlow()

    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    /** Title of the active plan ("Yearly"), when known. */
    private val _activePlan = MutableStateFlow<String?>(null)
    val activePlan: StateFlow<String?> = _activePlan.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing: StateFlow<Boolean> = _isPurchasing.asStateFlow()

    private val _purchaseError = MutableStateFlow<String?>(null)
    val purchaseError: StateFlow<String?> = _purchaseError.asStateFlow()

    val mode: BillingMode
        get() = when {
            Purchases.isConfigured -> BillingMode.REVENUECAT
            BuildConfig.DEBUG      -> BillingMode.DEBUG_TEST_STORE
            else                   -> BillingMode.UNAVAILABLE
        }

    /**
     * Call once, right after `Purchases.configure`. Keeps [isSubscribed] live as
     * renewals, expirations, refunds and purchases made elsewhere arrive —
     * without it, a lapsed subscriber would keep Plus until the next launch.
     */
    fun attachToRevenueCat() {
        if (!Purchases.isConfigured) return
        Purchases.sharedInstance.updatedCustomerInfoListener =
            UpdatedCustomerInfoListener { info -> applyCustomerInfo(info) }
        refresh()
    }

    /** Refresh plans and entitlement state. Safe to call repeatedly. */
    fun refresh() {
        when (mode) {
            BillingMode.REVENUECAT -> {
                loadOfferings()
                Purchases.sharedInstance.getCustomerInfoWith(
                    onError = { /* keep the last known state */ },
                    onSuccess = ::applyCustomerInfo
                )
            }
            BillingMode.DEBUG_TEST_STORE -> {
                _products.value = testStoreProducts()
                val active = testStorePrefs.getBoolean(TEST_STORE_ACTIVE, false)
                _isSubscribed.value = active
                _activePlan.value = if (active) testStorePrefs.getString(TEST_STORE_PLAN, null) else null
            }
            BillingMode.UNAVAILABLE -> {
                _products.value = emptyList()
            }
        }
    }

    fun clearError() {
        _purchaseError.value = null
    }

    /** Called by RevenueCat's own paywall and Customer Center after they change state. */
    fun applyCustomerInfo(info: CustomerInfo) {
        val entitlement = info.entitlements[ENTITLEMENT_PLUS]
        _isSubscribed.value = entitlement?.isActive == true
        _activePlan.value = entitlement?.takeIf { it.isActive }?.productIdentifier?.let(::titleForProductId)
    }

    // ── Offerings ────────────────────────────────────────────────────────

    private fun loadOfferings() {
        Purchases.sharedInstance.getOfferingsWith(
            onError = { error -> _purchaseError.value = error.message },
            onSuccess = { offerings ->
                val current = offerings.current
                _currentOffering.value = current
                _products.value = current?.availablePackages.orEmpty()
                    .map(::toProduct)
                    .sortedBy { it.period.ordinal }
            }
        )
    }

    private fun toProduct(pkg: Package): ChiefMunchProduct {
        val product = pkg.product
        val period = when (pkg.packageType) {
            PackageType.ANNUAL  -> PlanPeriod.YEARLY
            PackageType.MONTHLY -> PlanPeriod.MONTHLY
            PackageType.WEEKLY  -> PlanPeriod.WEEKLY
            else                -> periodFrom(product.period)
        }
        val price = product.price.formatted
        val detail = "$price / ${periodNoun(period)}"

        val option = product.defaultOption
        val offerTerms = option?.freePhase?.let { free ->
            "${describe(free.billingPeriod)} free trial, then $detail"
        } ?: option?.introPhase?.let { intro ->
            "${intro.price.formatted} for ${describe(intro.billingPeriod)}, then $detail"
        }

        return ChiefMunchProduct(
            id           = product.id,
            period       = period,
            title        = titleFor(period, product.title),
            displayPrice = price,
            detail       = detail,
            badge        = if (period == PlanPeriod.YEARLY) "Best Value" else null,
            offerTerms   = offerTerms,
            rcPackage    = pkg
        )
    }

    // ── Purchase ─────────────────────────────────────────────────────────

    /**
     * Launch the purchase flow. [activity] must be the Activity hosting the
     * paywall — the Play Billing library refuses an application context.
     */
    fun purchase(activity: Activity, product: ChiefMunchProduct) {
        _purchaseError.value = null
        when (mode) {
            BillingMode.REVENUECAT -> {
                val pkg = product.rcPackage ?: return
                _isPurchasing.value = true
                Purchases.sharedInstance.purchaseWith(
                    purchaseParams = PurchaseParams.Builder(activity, pkg).build(),
                    onError = { error, userCancelled ->
                        _isPurchasing.value = false
                        if (!userCancelled) _purchaseError.value = error.message
                    },
                    onSuccess = { _: StoreTransaction?, info: CustomerInfo ->
                        _isPurchasing.value = false
                        applyCustomerInfo(info)
                    }
                )
            }
            BillingMode.DEBUG_TEST_STORE -> {
                testStorePrefs.edit()
                    .putBoolean(TEST_STORE_ACTIVE, true)
                    .putString(TEST_STORE_PLAN, product.title)
                    .apply()
                refresh()
            }
            BillingMode.UNAVAILABLE ->
                _purchaseError.value = "Subscriptions aren't available in this build."
        }
    }

    // ── Restore ──────────────────────────────────────────────────────────

    fun restorePurchases() {
        _purchaseError.value = null
        when (mode) {
            BillingMode.REVENUECAT -> Purchases.sharedInstance.restorePurchasesWith(
                onError = { error -> _purchaseError.value = error.message },
                onSuccess = { info ->
                    applyCustomerInfo(info)
                    if (!_isSubscribed.value) {
                        _purchaseError.value = "No active subscription found for this Google account."
                    }
                }
            )
            BillingMode.DEBUG_TEST_STORE -> refresh()
            BillingMode.UNAVAILABLE ->
                _purchaseError.value = "Subscriptions aren't available in this build."
        }
    }

    /** Debug test store only: end the simulated subscription. */
    fun cancelTestSubscription() {
        if (mode != BillingMode.DEBUG_TEST_STORE) return
        testStorePrefs.edit().clear().apply()
        refresh()
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private fun testStoreProducts(): List<ChiefMunchProduct> = listOf(
        ChiefMunchProduct(
            id = "test.plus.yearly", period = PlanPeriod.YEARLY, title = "Yearly",
            displayPrice = "$29.99", detail = "$29.99 / year", badge = "Best Value",
            offerTerms = "7-day free trial, then $29.99 / year", rcPackage = null
        ),
        ChiefMunchProduct(
            id = "test.plus.monthly", period = PlanPeriod.MONTHLY, title = "Monthly",
            displayPrice = "$4.99", detail = "$4.99 / month", badge = null,
            offerTerms = null, rcPackage = null
        )
    )

    private fun periodFrom(period: Period?): PlanPeriod = when (period?.unit) {
        Period.Unit.YEAR  -> PlanPeriod.YEARLY
        Period.Unit.MONTH -> if (period.value == 12) PlanPeriod.YEARLY else PlanPeriod.MONTHLY
        Period.Unit.WEEK  -> PlanPeriod.WEEKLY
        else              -> PlanPeriod.OTHER
    }

    private fun titleFor(period: PlanPeriod, fallback: String) = when (period) {
        PlanPeriod.YEARLY  -> "Yearly"
        PlanPeriod.MONTHLY -> "Monthly"
        PlanPeriod.WEEKLY  -> "Weekly"
        PlanPeriod.OTHER   -> fallback
    }

    private fun periodNoun(period: PlanPeriod) = when (period) {
        PlanPeriod.YEARLY  -> "year"
        PlanPeriod.MONTHLY -> "month"
        PlanPeriod.WEEKLY  -> "week"
        PlanPeriod.OTHER   -> "period"
    }

    /** "7-day", "1-month", "2-week" — for trial and intro offer terms. */
    private fun describe(period: Period): String {
        val unit = when (period.unit) {
            Period.Unit.DAY   -> "day"
            Period.Unit.WEEK  -> "week"
            Period.Unit.MONTH -> "month"
            Period.Unit.YEAR  -> "year"
            else              -> "period"
        }
        return "${period.value}-$unit"
    }

    /** Best-effort plan title from a store product ID such as "chiefmunch_plus:yearly". */
    private fun titleForProductId(id: String): String? {
        val lower = id.lowercase()
        return when {
            "year" in lower || "annual" in lower -> "Yearly"
            "month" in lower                     -> "Monthly"
            "week" in lower                      -> "Weekly"
            else                                 -> null
        }
    }
}
