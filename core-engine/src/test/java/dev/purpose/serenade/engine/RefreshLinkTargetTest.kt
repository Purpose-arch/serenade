package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshLinkTargetTest {

    @Test
    fun `clamps negative scroll coordinates to zero`() {
        val target = RefreshLinkTarget.capture("https://site.test/page", scrollX = -15, scrollY = -40)
        assertEquals(0, target.scrollX)
        assertEquals(0, target.scrollY)
    }

    @Test
    fun `allows pull to refresh only at top outside fullscreen and inner scroller`() {
        assertTrue(RefreshLinkTarget.shouldAllowPullToRefresh(true, scrollY = 0, isDraggingInnerScroller = false, isFullscreen = false))
        assertFalse(RefreshLinkTarget.shouldAllowPullToRefresh(false, scrollY = 0, isDraggingInnerScroller = false, isFullscreen = false))
        assertFalse(RefreshLinkTarget.shouldAllowPullToRefresh(true, scrollY = 12, isDraggingInnerScroller = false, isFullscreen = false))
        assertFalse(RefreshLinkTarget.shouldAllowPullToRefresh(true, scrollY = 0, isDraggingInnerScroller = true, isFullscreen = false))
        assertFalse(RefreshLinkTarget.shouldAllowPullToRefresh(true, scrollY = 0, isDraggingInnerScroller = false, isFullscreen = true))
    }
}
