package dev.purpose.serenade.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResolverTest {
    @Test
    fun resolvesDefaultSearchWithoutAi() {
        val url = SearchResolver.resolve("kotlin coroutines", "en")
        assertTrue(url.contains("google.com/search?q="))
        assertTrue(url.endsWith("&udm=14"))
    }

    @Test
    fun resolvesBangs() {
        assertTrue(SearchResolver.resolve("!gh adblock-rust").endsWith("/search?q=adblock-rust"))
        assertTrue(SearchResolver.resolve("!yt serenade").endsWith("/results?search_query=serenade"))
        assertTrue(SearchResolver.resolve("!w android", "ru").contains("ru.wikipedia.org"))
    }

    @Test
    fun detectsLanHosts() {
        assertTrue(SearchResolver.isLocalOrLanHost("localhost"))
        assertTrue(SearchResolver.isLocalOrLanHost("127.0.0.1"))
        assertTrue(SearchResolver.isLocalOrLanHost("192.168.1.1"))
        assertTrue(SearchResolver.isLocalOrLanHost("10.0.0.5"))
        assertTrue(SearchResolver.isLocalOrLanHost("printer.local"))
        assertFalse(SearchResolver.isLocalOrLanHost("github.com"))
    }
}
