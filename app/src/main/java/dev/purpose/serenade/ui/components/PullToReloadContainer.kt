package dev.purpose.serenade.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Strict, scroll-friendly pull-to-reload container for WebView:
 * - Only arms when the touch STARTS strictly at the very top (`scrollY == 0` and
 *   `!canScrollVertically(-1)`). Scrolling up from mid-page into the top NEVER triggers reload.
 * - Immediately disarms for the entire gesture on any upward move, horizontal swipe, or multi-touch.
 * - Requires deliberate downward effort with smooth tanh rubber-band resistance.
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
    private val maxPullPx = 148f * density
    private val triggerThresholdFraction = 0.78f
    private val armDeadZonePx = (touchSlop * 2.4f).coerceAtLeast(22f * density)

    private var startX = 0f
    private var startY = 0f
    private var pullAnchorY = 0f
    private var canPull = false
    private var isPulling = false
    private var currentFraction = 0f
    private var crossedThreshold = false

    private fun isStrictlyAtTop(): Boolean =
        webView.scrollY <= 0 && !webView.canScrollVertically(-1)

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                pullAnchorY = ev.y
                isPulling = false
                crossedThreshold = false
                currentFraction = 0f
                canPull = ev.pointerCount == 1 && isStrictlyAtTop()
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
                // Any upward scroll or horizontal gesture permanently disarms pull for this touch.
                if (dy < -touchSlop * 0.5f || (abs(dx) > touchSlop * 1.1f && abs(dx) >= abs(dy) * 0.85f)) {
                    canPull = false
                    return false
                }
                if (dy > armDeadZonePx && dy > abs(dx) * 2.2f) {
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
                val eased = tanh((dy / (maxPullPx * 1.95f)).toDouble()).toFloat()
                currentFraction = eased.coerceIn(0f, 1.05f)
                onPullFractionChanged(currentFraction)

                if (currentFraction >= triggerThresholdFraction && !crossedThreshold) {
                    crossedThreshold = true
                    onThresholdCrossed()
                } else if (currentFraction < triggerThresholdFraction * 0.86f && crossedThreshold) {
                    crossedThreshold = false
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                resetPull(trigger = currentFraction >= triggerThresholdFraction)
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
}
