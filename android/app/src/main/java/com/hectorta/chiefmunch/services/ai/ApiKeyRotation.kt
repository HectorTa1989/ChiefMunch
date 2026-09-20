package com.hectorta.chiefmunch.services.ai

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * A non-2xx response from an AI provider. Typed so key rotation can tell a
 * spent key from a bad request.
 */
class ProviderHttpException(val code: Int, val body: String) :
    Exception("AI request failed $code: ${body.take(300)}")

/**
 * Present in the coroutine context while a call is being retried across the
 * user's other API keys. The HTTP layer then skips its own backoff for rate
 * limits and server errors: trying the next key is faster than waiting.
 */
class RotatingKeys : CoroutineContext.Element {
    companion object Key : CoroutineContext.Key<RotatingKeys>
    override val key: CoroutineContext.Key<RotatingKeys> get() = Key
}

/**
 * Users may paste several API keys for one provider so the app can fall back
 * when one is rate-limited or revoked. Keys are tried in order, starting from
 * the one that worked last.
 */
object ApiKeyRotation {

    /** Split a stored key field into individual keys (comma, semicolon or newline separated). */
    fun split(raw: String?): List<String> =
        raw.orEmpty()
            .split(',', ';', '\n', '\r')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /**
     * Whether trying a different key could help.
     *
     * Rate limits, quota exhaustion, auth failures and provider outages are
     * per-key or transient. An ordinary 400 is the request's fault — the photo,
     * the prompt, the model name — and every key would fail it identically, so
     * rotating would just waste the user's other quotas.
     */
    fun shouldRotate(error: Throwable): Boolean {
        val http = error as? ProviderHttpException ?: return false
        return when {
            http.code == 429 -> true                       // rate limit / quota
            http.code == 401 || http.code == 403 -> true    // revoked, disabled, wrong project
            http.code >= 500 -> true                        // provider trouble
            http.code == 400 -> looksLikeKeyProblem(http.body)  // Gemini reports bad keys as 400
            else -> false
        }
    }

    /** Gemini, OpenAI and friends all word this differently. */
    private fun looksLikeKeyProblem(body: String): Boolean {
        val text = body.lowercase()
        return listOf(
            "api_key_invalid",
            "api key not valid",
            "api key expired",
            "invalid api key",
            "incorrect api key",
            "invalid_api_key",
            "unauthorized",
            "permission_denied",
        ).any { it in text }
    }
}

/**
 * Run [call] with each key in turn until one succeeds.
 *
 * Starts at [startIndex] (the key that worked last) and wraps around. Stops at
 * the first error that rotating can't fix. When a later key succeeds,
 * [onKeyWorked] records it so the next request starts there instead of
 * retrying the exhausted key every time.
 */
suspend fun <T> withKeyRotation(
    keys: List<String>,
    startIndex: Int = 0,
    onKeyWorked: suspend (Int) -> Unit = {},
    call: suspend (String) -> T
): T {
    require(keys.isNotEmpty()) { "No API key configured" }
    if (keys.size == 1) return call(keys[0])

    val begin = startIndex.coerceIn(0, keys.lastIndex)
    var lastError: Throwable? = null

    for (offset in keys.indices) {
        val index = (begin + offset) % keys.size
        try {
            // Tell the HTTP layer not to spend its retry budget: we have another key.
            val result = withContext(RotatingKeys()) { call(keys[index]) }
            if (index != begin) onKeyWorked(index)
            return result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!ApiKeyRotation.shouldRotate(e)) throw e
            // println, not android.util.Log: this file is plain Kotlin so it can
            // be unit tested on the JVM. Android routes stdout to logcat anyway.
            println("ApiKeyRotation: key ${index + 1}/${keys.size} failed " +
                "(${(e as? ProviderHttpException)?.code}); trying the next one")
            lastError = e
        }
    }
    throw lastError ?: IllegalStateException("No API key configured")
}

/** True while the current call is inside [withKeyRotation]. */
internal suspend fun isRotatingKeys(): Boolean = coroutineContext[RotatingKeys] != null
