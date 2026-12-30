package dev.purpose.serenade.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipAspectRatioTest {

    @Test
    fun `clamps extreme aspect ratios into safe android bounds`() {
        val (wNum, wDen) = PipAspectRatio.safeRatioPair(4000, 100)
        val (tNum, tDen) = PipAspectRatio.safeRatioPair(100, 4000)
        assertTrue(wNum.toFloat() / wDen <= PipAspectRatio.MAX_RATIO + 0.001f)
        assertTrue(tNum.toFloat() / tDen >= PipAspectRatio.MIN_RATIO - 0.001f)
    }

    @Test
    fun `falls back to 16_9 for invalid dimensions`() {
        val (num, den) = PipAspectRatio.safeRatioPair(0, 0)
        assertEquals(16, num)
        assertEquals(9, den)
    }

    @Test
    fun `cycles playback speeds cleanly`() {
        assertEquals(1.25f, PipAspectRatio.nextSpeed(1.0f), 0.001f)
        assertEquals(1.5f, PipAspectRatio.nextSpeed(1.25f), 0.001f)
        assertEquals(2.0f, PipAspectRatio.nextSpeed(1.5f), 0.001f)
        assertEquals(1.0f, PipAspectRatio.nextSpeed(2.0f), 0.001f)
    }
}
