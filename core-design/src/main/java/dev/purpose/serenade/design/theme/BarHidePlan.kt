package dev.purpose.serenade.design.theme

import kotlin.math.abs

/**
 * Pure scroll-driven address bar collapse/expand planner.
 * Computes smooth translation fraction [0f = expanded, 1f = collapsed]
 * with hysteresis, velocity-projected settle, and IME freeze guard (TODO.md §0.5).
 */
data class BarHideState(
    val collapseFraction: Float = 0f,
    val lastScrollY: Int = 0,
    val isLockedExpanded: Boolean = false,
    val isImeAnimating: Boolean = false,
) {
    val isFullyExpanded: Boolean get() = collapseFraction <= 0.001f
    val isFullyCollapsed: Boolean get() = collapseFraction >= 0.999f
}

object BarHidePlan {
    private const val MIN_SCROLL_DELTA_PX = 2
    private const val SNAP_THRESHOLD = 0.5f

    fun onScroll(
        state: BarHideState,
        newScrollY: Int,
        maxBarHeightPx: Float,
        canScrollVertically: Boolean = true,
    ): BarHideState {
        // Freeze BarHidePlan while WindowInsetsAnimationCallback drives the IME transition (§0.5).
        if (state.isImeAnimating) {
            return state.copy(lastScrollY = newScrollY.coerceAtLeast(0))
        }
        if (state.isLockedExpanded || !canScrollVertically || maxBarHeightPx <= 0f) {
            return state.copy(collapseFraction = 0f, lastScrollY = newScrollY.coerceAtLeast(0))
        }
        val clampedY = newScrollY.coerceAtLeast(0)
        if (clampedY == 0) {
            return state.copy(collapseFraction = 0f, lastScrollY = 0)
        }
        val deltaY = clampedY - state.lastScrollY
        if (abs(deltaY) < MIN_SCROLL_DELTA_PX) {
            return state.copy(lastScrollY = clampedY)
        }
        val deltaFraction = deltaY / maxBarHeightPx
        val nextFraction = (state.collapseFraction + deltaFraction).coerceIn(0f, 1f)
        return state.copy(collapseFraction = nextFraction, lastScrollY = clampedY)
    }

    fun settleFraction(currentFraction: Float, velocityY: Float = 0f): Float {
        if (velocityY < -400f) return 0f
        if (velocityY > 400f) return 1f
        return if (currentFraction >= SNAP_THRESHOLD) 1f else 0f
    }

    fun offsetPx(collapseFraction: Float, maxBarHeightPx: Float, hideUpward: Boolean = false): Float {
        val clamped = collapseFraction.coerceIn(0f, 1f)
        return if (hideUpward) -clamped * maxBarHeightPx else clamped * maxBarHeightPx
    }

    /** Text scale interpolation synced 1:1 with finger scroll collapse. */
    fun textScale(collapseFraction: Float): Float = 1f - 0.16f * collapseFraction.coerceIn(0f, 1f)

    /** Action icon alpha fades smoothly out as bar collapses. */
    fun iconAlpha(collapseFraction: Float): Float = (1f - collapseFraction.coerceIn(0f, 1f) * 1.45f).coerceIn(0f, 1f)
}
