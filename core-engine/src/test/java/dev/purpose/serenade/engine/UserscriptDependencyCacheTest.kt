package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserscriptDependencyCacheTest {

    @Test
    fun `rejects http and mismatched sha256 hashes`() {
        val cache = UserscriptDependencyCache(maxAgeMs = 10_000L)
        assertFalse(cache.putIfValid("http://insecure.test/lib.js", "console.log(1);"))
        val payload = "window.lib = 1;"
        val hash = UserscriptDependencyCache.sha256Hex(payload)
        assertFalse(cache.putIfValid("https://cdn.test/lib.js", payload, expectedSha256Hex = "deadbeef"))
        assertTrue(cache.putIfValid("https://cdn.test/lib.js", payload, expectedSha256Hex = hash, nowMs = 1_000L))
        assertNotNull(cache.getFresh("https://cdn.test/lib.js", nowMs = 5_000L))
        assertEquals(payload, cache.getFresh("https://cdn.test/lib.js", nowMs = 5_000L)?.content)
        assertNull(cache.getFresh("https://cdn.test/lib.js", nowMs = 15_000L))
    }
}
