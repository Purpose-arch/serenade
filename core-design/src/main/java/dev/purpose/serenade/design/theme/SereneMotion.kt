package dev.purpose.serenade.design.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

object SereneMotionState {
    var preset: AnimationPreset by mutableStateOf(AnimationPreset.FULL)
}

/**
 * Classic Safari (iOS 7–14) motion tokens:
 * - Critically damped springs (ζ = 0.94–1.0) — zero cartoon overshoot or jelly wobble.
 * - Asymmetric timing: exits are tighter and faster than entrances.
 * - Exact reference baselines from amerhukic/Browser & UISpringTimingParameters.
 */
object SereneMotion {
    // Classic iOS / CoreAnimation easing curves
    val EaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
    val EaseOutCubic = CubicBezierEasing(0.25f, 0.95f, 0.35f, 1.0f)
    val EaseInCubic = CubicBezierEasing(0.55f, 0.055f, 0.675f, 0.19f)
    val EaseOutBack = EaseOutCubic // Zero cartoon bounce overshoot
    val BloomCurve = EaseOut
    val ButterEase = EaseOut

    // Classic Safari durations (ms)
    const val STATE_DURATION_MS = 120
    const val OVERLAY_FADE_MS = 180
    const val COLLAPSE_DURATION_MS = 200
    const val TAB_SLIDE_MS = 280
    const val EXPAND_DURATION_MS = 260
    const val BLOOM_CLOSE_MS = 190
    const val SEARCH_SETTLE_MS = 280
    const val OUTBOUND_MORPH_MS = 260
    const val BLOOM_SPAN_MS = 260

    // Classic Safari critically-damped springs (no wobble)
    val SearchOpenSpring = spring<Float>(dampingRatio = 1.0f, stiffness = 440f)
    val SearchCloseSpring = spring<Float>(dampingRatio = 1.0f, stiffness = 540f)
    val SearchMorphSpring = spring<Float>(dampingRatio = 0.98f, stiffness = 420f)
    val SearchOpenOffsetSpring = spring<IntOffset>(dampingRatio = 1.0f, stiffness = 440f)
    val SearchCloseOffsetSpring = spring<IntOffset>(dampingRatio = 1.0f, stiffness = 540f)

    // Color & surface specs
    val ColorTween = tween<Color>(durationMillis = OVERLAY_FADE_MS, easing = EaseOut)
    val AdaptiveBarColorTween = tween<Color>(durationMillis = OUTBOUND_MORPH_MS, easing = EaseOut)

    // UI physics specs (calm, precise, interruptible)
    val SpatialFast = spring<Float>(dampingRatio = 0.96f, stiffness = 540f)
    val PanelResize = spring<Float>(dampingRatio = 0.98f, stiffness = 420f)
    val SoftResize = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)
    val PressReturn = spring<Float>(dampingRatio = 0.94f, stiffness = 560f)

    // Reusable overlay / sheet transitions (exit faster than enter)
    fun <T> enterSpec(durationMillis: Int = TAB_SLIDE_MS) =
        tween<T>(durationMillis = durationMillis, easing = EaseOut)

    fun <T> exitSpec(durationMillis: Int = OVERLAY_FADE_MS) =
        tween<T>(durationMillis = durationMillis, easing = EaseInCubic)
}

@Composable
fun rememberPrefersReducedMotion(): Boolean {
    if (SereneMotionState.preset == AnimationPreset.OFF ||
        SereneMotionState.preset == AnimationPreset.REDUCED
    ) {
        return true
    }
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale <= 0.01f
    }
}
