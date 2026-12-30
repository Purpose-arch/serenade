package dev.purpose.serenade.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupGuardPolicyTest {

    @Test
    fun `blocks popup without user gesture or in fullscreen`() {
        val policy = PopupGuardPolicy(windowMs = 5_000L, maxPopupsPerWindow = 2)
        assertFalse(policy.allowNewWindow("site.test", hasUserGesture = false, isFullscreen = false, nowMs = 1_000L))
        assertFalse(policy.allowNewWindow("site.test", hasUserGesture = true, isFullscreen = true, nowMs = 1_000L))
    }

    @Test
    fun `rate limits rapid popups per host and recovers after window`() {
        val policy = PopupGuardPolicy(windowMs = 5_000L, maxPopupsPerWindow = 2)
        assertTrue(policy.allowNewWindow("site.test", hasUserGesture = true, nowMs = 1_000L))
        assertTrue(policy.allowNewWindow("site.test", hasUserGesture = true, nowMs = 2_000L))
        assertFalse(policy.allowNewWindow("site.test", hasUserGesture = true, nowMs = 3_000L))
        assertTrue(policy.allowNewWindow("site.test", hasUserGesture = true, nowMs = 7_500L))
    }
}
