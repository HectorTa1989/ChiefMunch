package com.hectorta.chiefmunch.billing

import android.content.Context
import com.revenuecat.purchases.Purchases
import okhttp3.Interceptor
import okhttp3.Response
import java.util.UUID

/**
 * Identifies this install to the ChiefMunch AI proxy so it can meter usage
 * server-side (see chiefmunch-email-worker/src/metering.ts).
 *
 * Headers are attached **only** to requests bound for our own Worker. Requests
 * a BYOK user sends straight to OpenAI, Anthropic and so on never carry them.
 *
 *  - `X-ChiefMunch-User` — the RevenueCat app user ID when purchases are
 *    configured, so the Worker can look the user up in RevenueCat; otherwise
 *    a random per-install ID.
 *  - `X-ChiefMunch-Tier` — "plus" or "free". Only a hint: the Worker verifies
 *    any Plus claim with RevenueCat before granting the Plus budget.
 */
class ProxyAuthInterceptor(
    context: Context,
    private val billing: BillingManager
) : Interceptor {

    companion object {
        const val PROXY_HOST = "chiefmunch-email-worker.hectorta1989.workers.dev"
        const val HEADER_USER = "X-ChiefMunch-User"
        const val HEADER_TIER = "X-ChiefMunch-Tier"

        private const val PREFS = "chiefmunch_install"
        private const val KEY_INSTALL_ID = "installId"
    }

    private val installPrefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Random, not derived from anything about the device or user. Read lazily
     * on the first proxy request, which runs on an OkHttp worker thread.
     */
    private val installId: String by lazy {
        installPrefs.getString(KEY_INSTALL_ID, null)
            ?: UUID.randomUUID().toString().also {
                installPrefs.edit().putString(KEY_INSTALL_ID, it).apply()
            }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != PROXY_HOST) return chain.proceed(request)

        val userId = if (Purchases.isConfigured) Purchases.sharedInstance.appUserID else installId
        val tier = if (billing.isSubscribed.value) "plus" else "free"

        return chain.proceed(
            request.newBuilder()
                .header(HEADER_USER, userId)
                .header(HEADER_TIER, tier)
                .build()
        )
    }
}
