package dev.purpose.serenade.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import dev.purpose.serenade.design.theme.SereneDockPhysics
import kotlin.math.abs

/**
 * Lightweight, zero-IPC pull-to-reload container for WebView:
 * - Only arms when the touch STARTS in the upper portion of the screen AND strictly at the top
 *   (`scrollY <= 0` and `!canScrollVertically(-1)`).
 * - Never blocks on JS IPC round-trips, keeping scrolling instantaneous and rock-solid.
 * - Uses shared `SereneDockPhysics.rubberBand()` (0.55f resistance) across all overdrags.
 * - Fires `onThresholdCrossed()` once with ±12% hysteresis.
 */
class PullToReloadContainer(
    context: Context,
    private val webView: WebView,
    private val onPullFractionChanged: (Float) -> Unit,
    private val onTriggerReload: () -> Unit,
    private val onThresholdCrossed: () -> Unit,
) : FrameLayout(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val density = context.resources.displayMetrics.density
    private val maxPullPx = 112f * density
    private val armDeadZonePx = (touchSlop * 1.6f).coerceAtLeast(16f * density)

    private var startX = 0f
    private var startY = 0f
    private var pullAnchorY = 0f
    private var canPull = false
    private var isPulling = false
    private var currentFraction = 0f
    private var crossedThreshold = false

    private fun isStrictlyAtTop(): Boolean =
        webView.scrollY <= 0 && !webView.canScrollVertically(-1)

    private fun isInUpperZone(y: Float): Boolean =
        height <= 0 || y <= height * UPPER_ZONE_FRACTION

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                pullAnchorY = ev.y
                isPulling = false
                crossedThreshold = false
                currentFraction = 0f
                canPull = ev.pointerCount == 1 && isInUpperZone(ev.y) && isStrictlyAtTop()
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                canPull = false
                if (isPulling) resetPull(trigger = false)
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!canPull || ev.pointerCount > 1) return false
                if (!isStrictlyAtTop()) {
                    canPull = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy < -touchSlop * 0.5f || (abs(dx) > touchSlop * 1.1f && abs(dx) >= abs(dy) * 0.85f)) {
                    canPull = false
                    return false
                }
                if (dy > armDeadZonePx && dy > abs(dx) * 1.85f) {
                    isPulling = true
                    pullAnchorY = ev.y
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                canPull = false
                isPulling = false
                return false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isPulling) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                resetPull(trigger = false)
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = (event.y - pullAnchorY).coerceAtLeast(0f)
                val banded = SereneDockPhysics.rubberBand(dy, maxPullPx)
                currentFraction = (banded / maxPullPx).coerceIn(0f, 1.05f)
                onPullFractionChanged(currentFraction)

                if (currentFraction >= TRIGGER_THRESHOLD_FRACTION && !crossedThreshold) {
                    crossedThreshold = true
                    onThresholdCrossed()
                } else if (currentFraction < TRIGGER_THRESHOLD_FRACTION * (1f - HYSTERESIS_RATIO) && crossedThreshold) {
                    crossedThreshold = false
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                resetPull(trigger = currentFraction >= TRIGGER_THRESHOLD_FRACTION)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                resetPull(trigger = false)
                return true
            }
        }
        return true
    }

    private fun resetPull(trigger: Boolean) {
        canPull = false
        isPulling = false
        crossedThreshold = false
        currentFraction = 0f
        onPullFractionChanged(0f)
        if (trigger) {
            onTriggerReload()
        }
    }

    companion object {
        const val TRIGGER_THRESHOLD_FRACTION = 0.40f
        private const val HYSTERESIS_RATIO = 0.12f
        private const val UPPER_ZONE_FRACTION = 0.35f
    }
}
