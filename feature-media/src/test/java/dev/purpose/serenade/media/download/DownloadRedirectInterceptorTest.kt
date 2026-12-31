package dev.purpose.serenade.media.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRedirectInterceptorTest {
    @Test
    fun downgrade_stripsCookieAuthorizationAndReferer() {
        val decision = DownloadRedirectInterceptor.decideRedirectPolicy(
            prevIsHttps = true,
            nextIsHttps = false,
            prevHost = "example.com",
            nextHost = "example.com",
            sameRegistrableDomain = true,
            statusCode = 302,
            method = "GET",
        )
        assertTrue(decision.stripCookie)
        assertTrue(decision.stripAuthorization)
        assertTrue(decision.stripReferer)
        assertFalse(decision.convertPostToGet)
    }

    @Test
    fun sameDomainSubdomainShift_keepsCookieButStripsAuthorization() {
        val decision = DownloadRedirectInterceptor.decideRedirectPolicy(
            prevIsHttps = true,
            nextIsHttps = true,
            prevHost = "app.example.com",
            nextHost = "cdn.example.com",
            sameRegistrableDomain = true,
            statusCode = 302,
            method = "GET",
        )
        assertFalse(decision.stripCookie)
        assertTrue(decision.stripAuthorization)
        assertFalse(decision.stripReferer)
    }

    @Test
    fun crossDomainRedirect_stripsCookieAndAuthorization() {
        val decision = DownloadRedirectInterceptor.decideRedirectPolicy(
            prevIsHttps = true,
            nextIsHttps = true,
            prevHost = "a.example",
            nextHost = "b.example",
            sameRegistrableDomain = false,
            statusCode = 302,
            method = "GET",
        )
        assertTrue(decision.stripCookie)
        assertTrue(decision.stripAuthorization)
    }

    @Test
    fun postOn303Or302_convertsToGet() {
        assertTrue(
            DownloadRedirectInterceptor.decideRedirectPolicy(
                prevIsHttps = true,
                nextIsHttps = true,
                prevHost = "example.com",
                nextHost = "example.com",
                sameRegistrableDomain = true,
                statusCode = 303,
                method = "POST",
            ).convertPostToGet,
        )
        assertTrue(
            DownloadRedirectInterceptor.decideRedirectPolicy(
                prevIsHttps = true,
                nextIsHttps = true,
                prevHost = "example.com",
                nextHost = "example.com",
                sameRegistrableDomain = true,
                statusCode = 302,
                method = "POST",
            ).convertPostToGet,
        )
    }
}
