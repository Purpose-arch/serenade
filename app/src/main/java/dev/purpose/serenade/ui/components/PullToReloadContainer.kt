package dev.purpose.serenade.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import dev.purpose.serenade.design.theme.SereneDockPhysics
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Universal, scroll-friendly pull-to-reload container for WebView:
 * - Only arms when the touch STARTS in the upper 28% of the screen AND strictly at the top
 *   (`scrollY <= 0` and `!canScrollVertically(-1)`).
 * - Waits briefly for `ptr_state` from `spa_observer.js` to avoid mid-page SPA scroll hitches,
 *   but falls back gracefully after an extended downward drag if JS never responds.
 * - Uses shared `SereneDockPhysics.rubberBand()` (0.55f resistance) across all overdrags.
 * - Fires `onThresholdCrossed()` once with ±12% hysteresis (`0.40f` ≈ 136dp drag vs `0.40f * 0.88f`).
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
    private val armDeadZonePx = (touchSlop * 1.5f).coerceAtLeast(14f * density)
    private val pendingFallbackPx = armDeadZonePx * 1.25f

    private var startX = 0f
    private var startY = 0f
    private var downTimeMs = 0L
    private var pullAnchorY = 0f
    private var canPull = false
    private var isPulling = false
    private var currentFraction = 0f
    private var crossedThreshold = false
    private var sawWebViewScroll = false

    private var isGestureActive = false
    private var lastTouchWindowTop = 0
    private var touchOffsetY = 0f
    private val windowLocation = IntArray(2)

    private fun isStrictlyAtTop(): Boolean =
        webView.scrollY <= 0 && !webView.canScrollVertically(-1)

    private fun isInUpperZone(y: Float): Boolean =
        height <= 0 || y <= height * UPPER_ZONE_FRACTION

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                getLocationInWindow(windowLocation)
                lastTouchWindowTop = windowLocation[1]
                touchOffsetY = 0f
                isGestureActive = true
                return super.dispatchTouchEvent(ev)
            }
            MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            -> {
                if (isGestureActive) {
                    getLocationInWindow(windowLocation)
                    val currentTop = windowLocation[1]
                    val deltaTop = currentTop - lastTouchWindowTop
                    if (deltaTop != 0) {
                        touchOffsetY += deltaTop.toFloat()
                        lastTouchWindowTop = currentTop
                    }
                }
                val handled = if (touchOffsetY != 0f) {
                    val adjusted = MotionEvent.obtain(ev)
                    try {
                        adjusted.offsetLocation(0f, touchOffsetY)
                        super.dispatchTouchEvent(adjusted)
                    } finally {
                        adjusted.recycle()
                    }
                } else {
                    super.dispatchTouchEvent(ev)
                }
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    isGestureActive = false
                    touchOffsetY = 0f
                }
                return handled
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                downTimeMs = ev.eventTime
                pullAnchorY = ev.y
                isPulling = false
                crossedThreshold = false
                currentFraction = 0f
                sawWebViewScroll = false
                // Wait for JS confirmation first so inner scrollable containers can block PTR.
                getOrCreatePageGate(webView).set(GATE_PENDING)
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
                    sawWebViewScroll = true
                    canPull = false
                    return false
                }
                val gate = getOrCreatePageGate(webView).get()
                if (sawWebViewScroll || gate == GATE_BLOCKED) {
                    canPull = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy < -touchSlop * 0.5f || (abs(dx) > touchSlop * 1.1f && abs(dx) >= abs(dy) * 0.85f)) {
                    canPull = false
                    return false
                }
                // Wait for JS to allow/block during the initial IPC window so fast flick scrolls
                // inside inner containers (e.g. chat feeds) can never beat the JS reply.
                // Only fall back on slow intentional pulls if JS never responds (no-JS pages).
                val elapsedMs = ev.eventTime - downTimeMs
                if (gate == GATE_PENDING && (elapsedMs < PENDING_FALLBACK_DELAY_MS || dy <= pendingFallbackPx)) {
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
                sawWebViewScroll = false
                return false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isPulling) return super.onTouchEvent(event)
        // If the page signals a scroll/block mid-pull, abort cleanly without jarring the user.
        if (getOrCreatePageGate(webView).get() == GATE_BLOCKED) {
            resetPull(trigger = false)
            return false
        }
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
        const val TRIGGER_THRESHOLD_FRACTION = 0.40f
        private const val HYSTERESIS_RATIO = 0.12f
        private const val UPPER_ZONE_FRACTION = 0.78f
        private const val PENDING_FALLBACK_DELAY_MS = 60L

        private const val GATE_PENDING = 0
        private const val GATE_ALLOWED = 1
        private const val GATE_BLOCKED = 2

        private val pageGateMap: MutableMap<WebView, AtomicInteger> =
            Collections.synchronizedMap(WeakHashMap())

        private fun getOrCreatePageGate(webView: WebView): AtomicInteger =
            synchronized(pageGateMap) {
                pageGateMap.getOrPut(webView) { AtomicInteger(GATE_PENDING) }
            }

        fun setPageAllowsPull(webView: WebView, allowed: Boolean) {
            getOrCreatePageGate(webView).set(if (allowed) GATE_ALLOWED else GATE_BLOCKED)
        }
    }
}
