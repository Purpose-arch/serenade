package dev.purpose.serenade.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Lightweight FrameLayout wrapper providing smooth pull-to-reload for WebView
 * with strict gesture isolation:
 * - Only intercepts single-pointer downward pulls when WebView is strictly at top (`scrollY == 0`
 *   and `!canScrollVertically(-1)`).
 * - Immediately cancels on pinch-zoom (`pointerCount > 1`) or horizontal swipe.
 * - Releases cleanly if the user drags back upward.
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
    private val maxPullPx = 108f * density
    private val triggerThresholdFraction = 0.68f

    private var startX = 0f
    private var startY = 0f
    private var canPull = false
    private var isPulling = false
    private var currentFraction = 0f
    private var crossedThreshold = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                isPulling = false
                crossedThreshold = false
                canPull = ev.pointerCount == 1 &&
                    webView.scrollY == 0 &&
                    !webView.canScrollVertically(-1)
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                canPull = false
                if (isPulling) resetPull(trigger = false)
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!canPull || ev.pointerCount > 1) return false
                if (webView.scrollY > 0 || webView.canScrollVertically(-1)) {
                    canPull = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy > touchSlop * 1.35f && dy > abs(dx) * 1.6f) {
                    isPulling = true
                    startY = ev.y
                    return true
                }
                if (abs(dx) > touchSlop * 1.2f && abs(dx) > abs(dy)) {
                    canPull = false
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
                val dy = (event.y - startY).coerceAtLeast(0f)
                val eased = tanh((dy / (maxPullPx * 1.65f)).toDouble()).toFloat()
                currentFraction = eased.coerceIn(0f, 1.05f)
                onPullFractionChanged(currentFraction)

                if (currentFraction >= triggerThresholdFraction && !crossedThreshold) {
                    crossedThreshold = true
                    onThresholdCrossed()
                } else if (currentFraction < triggerThresholdFraction * 0.85f && crossedThreshold) {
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
