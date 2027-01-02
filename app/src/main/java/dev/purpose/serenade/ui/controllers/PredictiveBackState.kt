package dev.purpose.serenade.ui.controllers

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode

/**
 * Coordinates 1:1 Android Predictive Back (`BackEventCompat`) progress across
 * sheets, menus, tab switcher, and WebView history navigation (TODO.md §7).
 */
@Stable
class PredictiveBackState {
    /** Normalized gesture progress in `0f..1f`. */
    var progress: Float by mutableFloatStateOf(0f)
        private set

    /** Swipe edge: `0` = left edge, `1` = right edge. */
    var swipeEdge: Int by mutableIntStateOf(0)
        private set

    /** True while the user is actively dragging a predictive back gesture. */
    var isActive: Boolean by mutableStateOf(false)
        private set

    fun onBackStarted(edge: Int) {
        swipeEdge = edge
        progress = 0f
        isActive = true
    }

    fun onBackProgressed(rawProgress: Float, edge: Int, mode: SereneMotionMode = SereneMotionMode.FULL) {
        swipeEdge = edge
        progress = if (mode == SereneMotionMode.OFF) 0f else rawProgress.coerceIn(0f, 1f)
        if (!isActive) isActive = true
    }

    fun onBackCancelled() {
        isActive = false
    }

    fun onBackInvoked() {
        isActive = false
    }

    /** Push-back scale factor for layer 0 (`1.0 → 0.94` matching §0.4). */
    fun layerScale(mode: SereneMotionMode, smoothedProgress: Float = progress): Float =
        if (mode != SereneMotionMode.FULL) 1f else 1f - 0.06f * smoothedProgress

    /** Horizontal preview shift for back/forward history swipe. */
    fun layerTranslationX(
        viewportWidthPx: Float,
        mode: SereneMotionMode,
        smoothedProgress: Float = progress,
    ): Float {
        if (mode != SereneMotionMode.FULL) return 0f
        val dir = if (swipeEdge == 1) -1f else 1f
        return dir * smoothedProgress * viewportWidthPx * 0.14f
    }

    /** Leading corner radius (`0 → 24dp`) during active predictive back pull. */
    fun layerCornerRadiusDp(mode: SereneMotionMode, smoothedProgress: Float = progress): Float =
        if (mode != SereneMotionMode.FULL) {
            0f
        } else {
            (smoothedProgress * SereneMotion.CornerLeadMultiplier).coerceIn(0f, 1f) * 24f
        }
}
