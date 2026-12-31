package dev.purpose.serenade.design.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabFanGeometryTest {
    @Test
    fun activeCardHasHighestZIndexAndUnitScale() {
        val active = TabFanGeometry.transformForCard(index = 2, activeScrollIndex = 2f, viewportHeightPx = 2000f)
        val behind = TabFanGeometry.transformForCard(index = 4, activeScrollIndex = 2f, viewportHeightPx = 2000f)
        assertEquals(1f, active.scale, 0.001f)
        assertEquals(0f, active.translationY, 0.001f)
        assertEquals(1f, active.alpha, 0.001f)
        assertTrue(active.zIndex > behind.zIndex)
        assertTrue(behind.scale < active.scale)
    }

    @Test
    fun edgeRubberBand_clampsOverscrollSmoothly() {
        val below = TabFanGeometry.applyEdgeRubberBand(rawScrollIndex = -2f, lastIndex = 3)
        val above = TabFanGeometry.applyEdgeRubberBand(rawScrollIndex = 5f, lastIndex = 3)
        assertTrue(below < 0f && below > -0.42f)
        assertTrue(above > 3f && above < 3.42f)
        assertEquals(1.5f, TabFanGeometry.applyEdgeRubberBand(1.5f, lastIndex = 3), 0.001f)
    }
}
