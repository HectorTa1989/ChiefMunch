package com.hectorta.chiefmunch.services.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ApiKeyRotationTest {

    // ── Splitting what the user pasted ───────────────────────────────────

    @Test
    fun `splits on commas, semicolons and newlines, trimming blanks`() {
        assertEquals(
            listOf("AIza1", "AIza2", "AIza3"),
            ApiKeyRotation.split(" AIza1 , AIza2\n\nAIza3 ; ")
        )
    }

    @Test
    fun `a single key stays a single key and duplicates collapse`() {
        assertEquals(listOf("AIza1"), ApiKeyRotation.split("AIza1"))
        assertEquals(listOf("AIza1"), ApiKeyRotation.split("AIza1,AIza1"))
        assertEquals(emptyList<String>(), ApiKeyRotation.split(null))
        assertEquals(emptyList<String>(), ApiKeyRotation.split("  ,  "))
    }

    // ── Which failures a different key could fix ─────────────────────────

    @Test
    fun `rotates on rate limits, auth failures and provider outages`() {
        assertTrue(ApiKeyRotation.shouldRotate(ProviderHttpException(429, "Resource exhausted")))
        assertTrue(ApiKeyRotation.shouldRotate(ProviderHttpException(401, "Unauthorized")))
        assertTrue(ApiKeyRotation.shouldRotate(ProviderHttpException(403, "PERMISSION_DENIED")))
        assertTrue(ApiKeyRotation.shouldRotate(ProviderHttpException(503, "overloaded")))
    }

    @Test
    fun `rotates on the 400 Gemini uses for an invalid key`() {
        val body = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.",
                       "status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"""
        assertTrue(ApiKeyRotation.shouldRotate(ProviderHttpException(400, body)))
    }

    @Test
    fun `does not rotate on an ordinary bad request`() {
        // Every key would fail this the same way; rotating would burn the others.
        val body = """{"error":{"code":400,"message":"Unable to process input image"}}"""
        assertFalse(ApiKeyRotation.shouldRotate(ProviderHttpException(400, body)))
        assertFalse(ApiKeyRotation.shouldRotate(ProviderHttpException(404, "model not found")))
        assertFalse(ApiKeyRotation.shouldRotate(IOException("offline")))
    }

    // ── Trying the keys ──────────────────────────────────────────────────

    @Test
    fun `falls through to the first key that works`() = runBlocking {
        val tried = mutableListOf<String>()
        var remembered = -1
        val result = withKeyRotation(
            keys = listOf("k1", "k2", "k3"),
            onKeyWorked = { remembered = it }
        ) { key ->
            tried += key
            if (key != "k3") throw ProviderHttpException(429, "rate limited")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf("k1", "k2", "k3"), tried)
        assertEquals(2, remembered)
    }

    @Test
    fun `starts at the key that worked last and wraps around`() = runBlocking {
        val tried = mutableListOf<String>()
        val result = withKeyRotation(keys = listOf("k1", "k2", "k3"), startIndex = 2) { key ->
            tried += key
            if (key == "k1") "ok" else throw ProviderHttpException(429, "rate limited")
        }
        assertEquals("ok", result)
        assertEquals(listOf("k3", "k1"), tried)
    }

    @Test
    fun `does not record a new key when the first one still works`() = runBlocking {
        var remembered = -1
        withKeyRotation(keys = listOf("k1", "k2"), onKeyWorked = { remembered = it }) { "ok" }
        assertEquals(-1, remembered)
    }

    @Test
    fun `stops immediately on an error another key cannot fix`() = runBlocking {
        val tried = mutableListOf<String>()
        val error = runCatching {
            withKeyRotation(keys = listOf("k1", "k2", "k3")) { key ->
                tried += key
                throw ProviderHttpException(400, "Unable to process input image")
            }
        }.exceptionOrNull()
        assertTrue(error is ProviderHttpException)
        assertEquals(listOf("k1"), tried)
    }

    @Test
    fun `reports the last failure when every key is spent`() = runBlocking {
        val tried = mutableListOf<String>()
        val error = runCatching {
            withKeyRotation(keys = listOf("k1", "k2")) { key ->
                tried += key
                throw ProviderHttpException(429, "quota exhausted for $key")
            }
        }.exceptionOrNull() as ProviderHttpException
        assertEquals(listOf("k1", "k2"), tried)
        assertEquals(429, error.code)
        assertTrue(error.body.contains("k2"))
    }
}
