package dev.purpose.serenade.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import dev.purpose.serenade.design.theme.SereneDockPhysics
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Universal, scroll-friendly pull-to-reload container for WebView:
 * - Only arms when the touch STARTS in the upper half of the screen AND strictly at the top
 *   (`scrollY <= 0` and `!canScrollVertically(-1)`).
 * - Uses shared `SereneDockPhysics.rubberBand()` (0.55f resistance) across all overdrags.
 * - Fires `onThresholdCrossed()` once with ±12% hysteresis (`0.68f` vs `0.68f * 0.88f`).
 * - Cooperates with the page's universal JS scroll/overlay guard (`SerenadePageBridge` `ptr_state`).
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
    private val armDeadZonePx = (touchSlop * 1.7f).coerceAtLeast(14f * density)

    private var startX = 0f
    private var startY = 0f
    private var pullAnchorY = 0f
    private var canPull = false
    private var isPulling = false
    private var currentFraction = 0f
    private var crossedThreshold = false
    private var sawWebViewScroll = false

    private fun isStrictlyAtTop(): Boolean =
        webView.scrollY <= 0 && !webView.canScrollVertically(-1)

    private fun isInUpperHalf(y: Float): Boolean =
        height <= 0 || y <= height * UPPER_HALF_FRACTION

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                pullAnchorY = ev.y
                isPulling = false
                crossedThreshold = false
                currentFraction = 0f
                sawWebViewScroll = false
                getOrCreatePageFlag(webView).set(true)
                canPull = ev.pointerCount == 1 && isInUpperHalf(ev.y) && isStrictlyAtTop()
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
                    sawWebViewScroll = true
                    canPull = false
                    return false
                }
                if (sawWebViewScroll || !getOrCreatePageFlag(webView).get()) {
                    canPull = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy < -touchSlop * 0.5f || (abs(dx) > touchSlop * 1.1f && abs(dx) >= abs(dy) * 0.85f)) {
                    canPull = false
                    return false
                }
                if (dy > armDeadZonePx && dy > abs(dx) * 1.9f) {
                    isPulling = true
                    pullAnchorY = ev.y
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                canPull = false
                isPulling = false
                sawWebViewScroll = false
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
        sawWebViewScroll = false
        currentFraction = 0f
        onPullFractionChanged(0f)
        if (trigger) {
            onTriggerReload()
        }
    }

    companion object {
        const val TRIGGER_THRESHOLD_FRACTION = 0.68f
        private const val HYSTERESIS_RATIO = 0.12f
        private const val UPPER_HALF_FRACTION = 0.50f

        private val pageAllowMap: MutableMap<WebView, AtomicBoolean> =
            Collections.synchronizedMap(WeakHashMap())

        private fun getOrCreatePageFlag(webView: WebView): AtomicBoolean =
            synchronized(pageAllowMap) {
                pageAllowMap.getOrPut(webView) { AtomicBoolean(true) }
            }

        fun setPageAllowsPull(webView: WebView, allowed: Boolean) {
            getOrCreatePageFlag(webView).set(allowed)
        }
    }
}
