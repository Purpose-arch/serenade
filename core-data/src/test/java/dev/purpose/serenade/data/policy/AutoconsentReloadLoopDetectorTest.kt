package dev.purpose.serenade.data.policy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoconsentReloadLoopDetectorTest {

    @Test
    fun triggersPauseAfterThresholdWithinWindow() {
        val detector = AutoconsentReloadLoopDetector(maxReloadsPerWindow = 2, windowMs = 10_000L)
        assertFalse(detector.recordAndShouldPause("site.invalid", nowMs = 1_000L))
        assertTrue(detector.recordAndShouldPause("site.invalid", nowMs = 3_000L))
    }

    @Test
    fun resetsCountAfterWindowExpires() {
        val detector = AutoconsentReloadLoopDetector(maxReloadsPerWindow = 2, windowMs = 5_000L)
        assertFalse(detector.recordAndShouldPause("site.invalid", nowMs = 1_000L))
        assertFalse(detector.recordAndShouldPause("site.invalid", nowMs = 10_000L))
    }
}
