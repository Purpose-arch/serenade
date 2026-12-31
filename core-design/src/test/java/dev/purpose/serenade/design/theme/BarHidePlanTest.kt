package dev.purpose.serenade.design.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarHidePlanTest {
    @Test
    fun onScroll_collapsesOnDownScrollAndResetsAtTop() {
        val initial = BarHideState(collapseFraction = 0f, lastScrollY = 0)
        val collapsed = BarHidePlan.onScroll(initial, newScrollY = 100, maxBarHeightPx = 100f)
        assertEquals(1f, collapsed.collapseFraction, 0.001f)
        assertTrue(collapsed.isFullyCollapsed)

        val expanded = BarHidePlan.onScroll(collapsed, newScrollY = 0, maxBarHeightPx = 100f)
        assertEquals(0f, expanded.collapseFraction, 0.001f)
        assertTrue(expanded.isFullyExpanded)
    }

    @Test
    fun onScroll_freezesCollapseWhileImeAnimating() {
        val state = BarHideState(collapseFraction = 0.25f, lastScrollY = 50, isImeAnimating = true)
        val next = BarHidePlan.onScroll(state, newScrollY = 300, maxBarHeightPx = 100f)
        assertEquals(0.25f, next.collapseFraction, 0.001f)
        assertEquals(300, next.lastScrollY)
    }

    @Test
    fun settleFraction_respectsVelocityProjection() {
        assertEquals(0f, BarHidePlan.settleFraction(currentFraction = 0.8f, velocityY = -500f), 0.001f)
        assertEquals(1f, BarHidePlan.settleFraction(currentFraction = 0.2f, velocityY = 500f), 0.001f)
        assertEquals(1f, BarHidePlan.settleFraction(currentFraction = 0.6f, velocityY = 0f), 0.001f)
        assertEquals(0f, BarHidePlan.settleFraction(currentFraction = 0.4f, velocityY = 0f), 0.001f)
    }
}
