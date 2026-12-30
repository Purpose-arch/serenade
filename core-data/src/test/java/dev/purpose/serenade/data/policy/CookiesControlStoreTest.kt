package dev.purpose.serenade.data.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookiesControlStoreTest {

    @Test
    fun respectsPerHostOverridesAndGlobalDefault() {
        val store = CookiesControlStore()
        assertFalse(store.shouldAllowThirdPartyCookies("site.invalid", globalBlockThirdParty = true))
        assertTrue(store.shouldAllowThirdPartyCookies("site.invalid", globalBlockThirdParty = false))

        store.setMode("site.invalid", CookieMode.ALLOW)
        assertTrue(store.shouldAllowThirdPartyCookies("site.invalid", globalBlockThirdParty = true))

        store.setMode("site.invalid", CookieMode.BLOCK)
        assertFalse(store.shouldAllowThirdPartyCookies("site.invalid", globalBlockThirdParty = false))
    }

    @Test
    fun tempAuthCookieExpiresAfterTtl() {
        val store = CookiesControlStore()
        store.allowAuthCookiesTemporarily("sso.invalid", ttlMs = 1_000L)
        assertTrue(store.isAuthCookieTemporarilyAllowed("sso.invalid", nowMs = System.currentTimeMillis()))
        assertFalse(store.isAuthCookieTemporarilyAllowed("sso.invalid", nowMs = System.currentTimeMillis() + 5_000L))
    }
}
