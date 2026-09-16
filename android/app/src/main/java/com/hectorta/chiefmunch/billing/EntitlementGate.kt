package com.hectorta.chiefmunch.billing

import com.hectorta.chiefmunch.data.AiUsage
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.models.AIProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** Which pricing tier the user is currently in. Drives quota and model routing. */
enum class AiTier { FREE, BYOK, PLUS }

/** What kind of AI request is being metered. */
enum class AiRequestKind { SCAN, COACH }

/** Result of a quota check. */
sealed interface QuotaDecision {
    /** Request may proceed. [remaining] is null when the tier is unmetered. */
    data class Allowed(val remaining: Int?) : QuotaDecision

    /** Daily allowance is spent. The caller should route to the paywall. */
    data class Exhausted(val tier: AiTier, val limit: Int, val kind: AiRequestKind) : QuotaDecision
}

private fun quotaMessage(kind: AiRequestKind, limit: Int): String = when (kind) {
    AiRequestKind.SCAN  -> "You've used all $limit AI scans for today."
    AiRequestKind.COACH -> "You've used all $limit Coach messages for today."
}

/**
 * Thrown when an AI request is refused because the daily allowance is spent.
 * Callers don't need to handle this specially — the gate also emits on
 * [EntitlementGate.paywallRequests], which the nav host turns into a paywall.
 */
class QuotaExceededException(
    val tier: AiTier,
    val limit: Int,
    val kind: AiRequestKind,
    message: String = quotaMessage(kind, limit)
) : Exception(message)

/**
 * The AI proxy refused a request for quota (HTTP 402). [code] is the server's
 * reason: `quota_exceeded`, `network_quota_exceeded` or `free_capacity_reached`.
 *
 * Raised by the HTTP layer. [EntitlementGate.metered] converts it into a
 * [QuotaExceededException] and raises the paywall, so the app and the server
 * agree about what's left.
 */
class ServerQuotaException(val code: String) : Exception(
    when (code) {
        "network_quota_exceeded" -> "Today's free AI allowance for your network is used up."
        "free_capacity_reached"  ->
            "Free AI capacity is used up for today. Try again tomorrow, subscribe, or use your own API key."
        else                     -> "You've reached today's AI limit."
    }
) {
    companion object {
        /** From a 402 body like `{"code":"quota_exceeded"}`. Tolerates anything else. */
        fun fromBody(body: String): ServerQuotaException = ServerQuotaException(
            runCatching { Json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.content }
                .getOrNull() ?: "quota_exceeded"
        )
    }
}

/**
 * Decides whether an AI request is within the user's daily allowance.
 *
 * Three tiers, deliberately mirroring the pricing story:
 *
 *  - **BYOK**  — the user supplied their own API key. Requests cost us nothing,
 *                so they are never metered. This holds whether or not the user
 *                also subscribes: charging quota against someone spending their
 *                own money would contradict the whole pitch.
 *  - **PLUS**  — an active `plus` entitlement. Generous daily caps, routed to
 *                the better model.
 *  - **FREE**  — a small daily allowance on our own keys.
 *
 * This is the client half of metering. It is a UX affordance, not a security
 * boundary — the proxy Worker enforces its own limits server-side, because
 * anything checked only on-device can be bypassed by a repackaged APK.
 */
class EntitlementGate(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore,
    private val billing: BillingManager
) {
    companion object {
        const val FREE_SCANS_PER_DAY = 3
        const val FREE_COACH_PER_DAY = 5
        const val PLUS_SCANS_PER_DAY = 30
        const val PLUS_COACH_PER_DAY = 50
    }

    private val _paywallRequests = MutableSharedFlow<AiRequestKind>(extraBufferCapacity = 1)

    /**
     * Emits whenever a request was refused for quota. The nav host collects
     * this and presents the paywall, so individual call sites don't each have
     * to know about billing.
     */
    val paywallRequests: SharedFlow<AiRequestKind> = _paywallRequests.asSharedFlow()

    // ── Credentials ──────────────────────────────────────────────────────

    /**
     * The provider to route to when the user supplied their own credentials,
     * or null when they supplied none — meaning our keys, and metered.
     *
     * This one definition decides both routing *and* whether a request is
     * metered, so the two can't disagree. They used to: an Ollama base URL the
     * user never selected counted as "own credentials" for metering, while
     * requests still went to our proxy.
     */
    suspend fun ownProvider(): AIProvider? {
        prefs.selectedAIProvider.first()?.let { name ->
            val selected = runCatching {
                AIProvider.valueOf(name.uppercase().replace(" ", "_").replace("-", "_"))
            }.getOrNull()
            if (selected != null && isConfigured(selected)) return selected
        }
        // Honour a key entered without touching the provider picker — otherwise
        // entering, say, an OpenAI key would appear to do nothing.
        return AIProvider.entries.firstOrNull { it.requiresApiKey && isConfigured(it) }
    }

    private fun isConfigured(provider: AIProvider): Boolean =
        if (provider.requiresApiKey) !keyStore.apiKey(provider).isNullOrBlank()
        else !keyStore.customBaseUrl(provider).isNullOrBlank()

    suspend fun hasOwnCredentials(): Boolean = ownProvider() != null

    /** The tier used for model routing and for what the UI displays. */
    suspend fun tier(): AiTier = when {
        billing.isSubscribed.value -> AiTier.PLUS
        hasOwnCredentials()        -> AiTier.BYOK
        else                       -> AiTier.FREE
    }

    // ── Quota ────────────────────────────────────────────────────────────

    private fun limitFor(tier: AiTier, kind: AiRequestKind): Int? = when (tier) {
        AiTier.BYOK -> null
        AiTier.PLUS -> when (kind) {
            AiRequestKind.SCAN  -> PLUS_SCANS_PER_DAY
            AiRequestKind.COACH -> PLUS_COACH_PER_DAY
        }
        AiTier.FREE -> when (kind) {
            AiRequestKind.SCAN  -> FREE_SCANS_PER_DAY
            AiRequestKind.COACH -> FREE_COACH_PER_DAY
        }
    }

    private fun used(usage: AiUsage, kind: AiRequestKind) = when (kind) {
        AiRequestKind.SCAN  -> usage.scans
        AiRequestKind.COACH -> usage.coach
    }

    private fun today(): String = LocalDate.now().toString()

    /**
     * Check the allowance without consuming it. Use this to decide whether to
     * even start an expensive flow (opening the camera, say).
     */
    suspend fun check(kind: AiRequestKind): QuotaDecision {
        // Own credentials are never metered, regardless of subscription state.
        if (hasOwnCredentials()) return QuotaDecision.Allowed(null)

        val tier = tier()
        val limit = limitFor(tier, kind) ?: return QuotaDecision.Allowed(null)
        val spent = used(prefs.aiUsageToday(today()), kind)
        return if (spent >= limit) QuotaDecision.Exhausted(tier, limit, kind)
        else QuotaDecision.Allowed(limit - spent)
    }

    /**
     * Consume one unit of the allowance, returning [QuotaDecision.Exhausted]
     * without consuming anything if the user is already over.
     *
     * Most callers want [metered] instead, which also refunds the unit if the
     * request fails.
     */
    suspend fun consume(kind: AiRequestKind): QuotaDecision {
        if (hasOwnCredentials()) return QuotaDecision.Allowed(null)

        val tier = tier()
        val limit = limitFor(tier, kind) ?: return QuotaDecision.Allowed(null)

        val day = today()
        val spent = used(prefs.aiUsageToday(day), kind)
        if (spent >= limit) return QuotaDecision.Exhausted(tier, limit, kind)

        val after = when (kind) {
            AiRequestKind.SCAN  -> prefs.recordAiUsage(day, scans = 1)
            AiRequestKind.COACH -> prefs.recordAiUsage(day, coach = 1)
        }
        return QuotaDecision.Allowed((limit - used(after, kind)).coerceAtLeast(0))
    }

    /**
     * Consume one unit or throw.
     *
     * Set [raisePaywall] false for work the user didn't just initiate — the
     * offline replay queue, for example. Those still consume quota, but
     * shouldn't throw a paywall in front of whatever the user is doing.
     */
    suspend fun requireQuota(kind: AiRequestKind, raisePaywall: Boolean = true) {
        when (val decision = consume(kind)) {
            is QuotaDecision.Allowed -> Unit
            is QuotaDecision.Exhausted -> {
                if (raisePaywall) _paywallRequests.tryEmit(kind)
                throw QuotaExceededException(decision.tier, decision.limit, decision.kind)
            }
        }
    }

    /**
     * Run one metered AI request. This is what the AI services use.
     *
     *  - Consumes a unit first, throwing (and raising the paywall) if none is left.
     *  - If the request fails for an ordinary reason — network, provider error,
     *    unparseable response, the user leaving the screen — gives the unit
     *    back, so a flaky connection doesn't eat the user's allowance.
     *  - If the *server* says the user is out of quota, trusts it: marks the
     *    local counter exhausted so the app and proxy agree, and raises the
     *    paywall.
     */
    suspend fun <T> metered(
        kind: AiRequestKind,
        raisePaywall: Boolean = true,
        block: suspend () -> T
    ): T {
        requireQuota(kind, raisePaywall)
        try {
            return block()
        } catch (e: ServerQuotaException) {
            val tier = tier()
            val limit = limitFor(tier, kind) ?: 0
            markExhausted(kind, limit)
            if (raisePaywall) _paywallRequests.tryEmit(kind)
            throw QuotaExceededException(tier, limit, kind, e.message ?: quotaMessage(kind, limit))
        } catch (e: CancellationException) {
            // No answer was delivered, so no charge. NonCancellable because
            // this coroutine is already cancelled and would skip the write.
            withContext(NonCancellable) { refund(kind) }
            throw e
        } catch (e: Exception) {
            refund(kind)
            throw e
        }
    }

    /** Give back one unit after a failed request. Called by [metered]. */
    suspend fun refund(kind: AiRequestKind) {
        if (hasOwnCredentials()) return
        val day = today()
        if (used(prefs.aiUsageToday(day), kind) <= 0) return
        when (kind) {
            AiRequestKind.SCAN  -> prefs.recordAiUsage(day, scans = -1)
            AiRequestKind.COACH -> prefs.recordAiUsage(day, coach = -1)
        }
    }

    /** Bring the local counter up to [limit] after the server reported exhaustion. */
    private suspend fun markExhausted(kind: AiRequestKind, limit: Int) {
        if (limit <= 0) return
        val day = today()
        val spent = used(prefs.aiUsageToday(day), kind)
        if (spent >= limit) return
        when (kind) {
            AiRequestKind.SCAN  -> prefs.recordAiUsage(day, scans = limit - spent)
            AiRequestKind.COACH -> prefs.recordAiUsage(day, coach = limit - spent)
        }
    }

    /** Remaining allowance for display, or null when unmetered. */
    suspend fun remaining(kind: AiRequestKind): Int? {
        if (hasOwnCredentials()) return null
        val limit = limitFor(tier(), kind) ?: return null
        val spent = used(prefs.aiUsageToday(today()), kind)
        return (limit - spent).coerceAtLeast(0)
    }
}
