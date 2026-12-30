package dev.purpose.serenade.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpsUpgradeCacheTest {
    @Test
    fun cachesHttpOnlyHostUntilTtlExpires() {
        val cache = HttpsUpgradeCache(ttlMs = 1_000L)
        cache.markHttpOnly("Legacy.Example.COM", nowMs = 100L)
        assertTrue(cache.isHttpOnly("legacy.example.com", nowMs = 500L))
        assertFalse(cache.isHttpOnly("legacy.example.com", nowMs = 1_100L))
    }

    @Test
    fun clearHostRemovesEntry() {
        val cache = HttpsUpgradeCache()
        cache.markHttpOnly("example.org", nowMs = 0L)
        cache.clearHost("EXAMPLE.ORG")
        assertFalse(cache.isHttpOnly("example.org", nowMs = 10L))
    }
}
