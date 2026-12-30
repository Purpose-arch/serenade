package dev.purpose.serenade.design.theme

import kotlin.math.abs

/**
 * Extracted motion state holder for BrowserScreen gestures:
 * horizontal tab swipe parallax, vertical overscroll pull-to-refresh progress
 * (backed by shared `SereneDockPhysics.rubberBand`), IME freeze guard,
 * and address bar collapse fraction.
 */
data class BrowserMotionSnapshot(
    val swipeOffsetX: Float = 0f,
    val swipeProgress: Float = 0f,
    val pullToRefreshPx: Float = 0f,
    val pullTriggered: Boolean = false,
    val barHideState: BarHideState = BarHideState(),
    val isGestureActive: Boolean = false,
)

class BrowserMotionState(
    private val pullTriggerThresholdPx: Float = 160f,
    private val maxPullPx: Float = 240f,
    private val tabSwipeCommitFraction: Float = 0.28f,
) {
    var snapshot: BrowserMotionSnapshot = BrowserMotionSnapshot()
        private set

    fun beginGesture() {
        snapshot = snapshot.copy(isGestureActive = true)
    }

    fun updateHorizontalSwipe(deltaX: Float, viewportWidthPx: Float): BrowserMotionSnapshot {
        val width = viewportWidthPx.coerceAtLeast(1f)
        val nextOffset = (snapshot.swipeOffsetX + deltaX).coerceIn(-width, width)
        val progress = (abs(nextOffset) / width).coerceIn(0f, 1f)
        snapshot = snapshot.copy(
            swipeOffsetX = nextOffset,
            swipeProgress = progress,
            isGestureActive = true,
        )
        return snapshot
    }

    /**
     * Returns -1 to switch to previous tab, +1 to switch to next tab, or 0 to cancel.
     */
    fun finishHorizontalSwipe(velocityX: Float = 0f): Int {
        val offset = snapshot.swipeOffsetX
        val progress = snapshot.swipeProgress
        val direction = when {
            velocityX > 800f || (offset > 0f && progress >= tabSwipeCommitFraction) -> -1
            velocityX < -800f || (offset < 0f && progress >= tabSwipeCommitFraction) -> 1
            else -> 0
        }
        snapshot = snapshot.copy(swipeOffsetX = 0f, swipeProgress = 0f, isGestureActive = false)
        return direction
    }

    fun updatePullToRefresh(rawDragY: Float): BrowserMotionSnapshot {
        val damped = if (rawDragY <= 0f) 0f else SereneDockPhysics.rubberBand(rawDragY, maxPullPx)
        val triggered = damped >= pullTriggerThresholdPx
        snapshot = snapshot.copy(pullToRefreshPx = damped, pullTriggered = triggered)
        return snapshot
    }

    fun finishPullToRefresh(): Boolean {
        val shouldRefresh = snapshot.pullTriggered
        snapshot = snapshot.copy(pullToRefreshPx = 0f, pullTriggered = false, isGestureActive = false)
        return shouldRefresh
    }

    fun updateScroll(newScrollY: Int, maxBarHeightPx: Float, canScrollVertically: Boolean): BarHideState {
        val next = BarHidePlan.onScroll(
            state = snapshot.barHideState,
            newScrollY = newScrollY,
            maxBarHeightPx = maxBarHeightPx,
            canScrollVertically = canScrollVertically,
        )
        snapshot = snapshot.copy(barHideState = next)
        return next
    }

    fun setImeAnimating(animating: Boolean) {
        snapshot = snapshot.copy(
            barHideState = snapshot.barHideState.copy(isImeAnimating = animating),
        )
    }

    fun lockBarExpanded(locked: Boolean) {
        snapshot = snapshot.copy(
            barHideState = snapshot.barHideState.copy(
                isLockedExpanded = locked,
                collapseFraction = if (locked) 0f else snapshot.barHideState.collapseFraction,
            ),
        )
    }

    fun reset() {
        snapshot = BrowserMotionSnapshot()
    }
}
