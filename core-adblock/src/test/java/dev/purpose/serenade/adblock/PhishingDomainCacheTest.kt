package dev.purpose.serenade.adblock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhishingDomainCacheTest {
    @Test
    fun matchesExactAndSubdomainEntries() {
        val cache = PhishingDomainCache()
        cache.replaceAll(listOf("||bad.example^", "! comment", "scam.test"))
        assertTrue(cache.isBlocked("bad.example"))
        assertTrue(cache.isBlocked("login.bad.example"))
        assertTrue(cache.isBlocked("scam.test"))
        assertFalse(cache.isBlocked("good.example"))
    }
}
