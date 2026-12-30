package dev.purpose.serenade.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebInterferenceDetectorTest {
    @Test
    fun flagsRepeatedForbiddenResponsesWithCooldown() {
        val detector = WebInterferenceDetector()
        assertFalse(detector.recordMainFrameHttpError("example.com", 403, nowMs = 1_000L))
        assertTrue(detector.recordMainFrameHttpError("example.com", 403, nowMs = 2_000L))
        assertFalse(detector.recordMainFrameHttpError("example.com", 403, nowMs = 3_000L))
    }

    @Test
    fun flagsRapidRedirectLoop() {
        val detector = WebInterferenceDetector()
        assertFalse(detector.recordRedirect("loop.example", nowMs = 100L))
        assertFalse(detector.recordRedirect("loop.example", nowMs = 200L))
        assertFalse(detector.recordRedirect("loop.example", nowMs = 300L))
        assertTrue(detector.recordRedirect("loop.example", nowMs = 400L))
    }
}
