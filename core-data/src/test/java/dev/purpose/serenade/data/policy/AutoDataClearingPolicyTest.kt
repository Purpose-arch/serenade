package dev.purpose.serenade.data.policy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDataClearingPolicyTest {

    @Test
    fun `respects preserved hosts including subdomains`() {
        val policy = AutoDataClearingPolicy(
            clearOnExit = true,
            preservedHosts = setOf("keep.test"),
            scheduleIntervalHours = 24,
        )
        assertFalse(policy.shouldClearHost("keep.test"))
        assertFalse(policy.shouldClearHost("sub.keep.test"))
        assertTrue(policy.shouldClearHost("other.test"))
    }

    @Test
    fun `checks scheduled interval correctly`() {
        val policy = AutoDataClearingPolicy(scheduleIntervalHours = 6)
        val start = 1_000_000L
        assertFalse(policy.shouldRunScheduled(start, start + 5 * 3_600_000L))
        assertTrue(policy.shouldRunScheduled(start, start + 6 * 3_600_000L))
    }
}
