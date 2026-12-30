package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WebViewSslPolicyTest {

    @Test
    fun `cancels subresource error on different host`() {
        val policy = WebViewSslPolicy(promptCooldownMs = 5_000L)
        val action = policy.decide(
            errorHost = "cdn.other.test",
            mainFrameHost = "app.main.test",
            nowMs = 1_000L,
        )
        assertEquals(WebViewSslPolicy.Action.CANCEL_SUBRESOURCE, action)
    }

    @Test
    fun `prompts once and suppresses duplicate within cooldown`() {
        val policy = WebViewSslPolicy(promptCooldownMs = 10_000L)
        val first = policy.decide("site.test", "site.test", nowMs = 1_000L)
        val second = policy.decide("site.test", "site.test", nowMs = 5_000L)
        val third = policy.decide("site.test", "site.test", nowMs = 12_000L)

        assertEquals(WebViewSslPolicy.Action.PROMPT_USER, first)
        assertEquals(WebViewSslPolicy.Action.CANCEL_DUPLICATE, second)
        assertEquals(WebViewSslPolicy.Action.PROMPT_USER, third)
    }

    @Test
    fun `clearHost allows immediate re-prompt`() {
        val policy = WebViewSslPolicy(promptCooldownMs = 60_000L)
        assertEquals(WebViewSslPolicy.Action.PROMPT_USER, policy.decide("site.test", "site.test", 1_000L))
        policy.clearHost("SITE.TEST")
        assertEquals(WebViewSslPolicy.Action.PROMPT_USER, policy.decide("site.test", "site.test", 2_000L))
    }
}
