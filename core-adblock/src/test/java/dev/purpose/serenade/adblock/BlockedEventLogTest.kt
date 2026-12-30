package dev.purpose.serenade.adblock

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockedEventLogTest {

    @Test
    fun recordsAndBoundsRecentEventsPerTab() {
        val log = BlockedEventLog()
        log.record("tab1", "ads.invalid", "script", isRedirect = false)
        log.record("tab1", "track.invalid", "image", isRedirect = true)
        assertEquals(2, log.countForTab("tab1"))
        val recent = log.recentForTab("tab1")
        assertEquals(2, recent.size)
        assertEquals("track.invalid", recent.first().host)
        log.resetTab("tab1")
        assertEquals(0, log.countForTab("tab1"))
    }
}
