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
 * Serenade living motion tokens:
 * - Organic, responsive springs (ζ = 0.76–0.84 on interactive entrances for gentle life;
 *   ζ = 0.86–0.92 on exits so reverse transitions feel equally composed and unhurried).
 * - Classic iOS 15 push/pop horizontal springs for navigation sheets.
 * - GPU-friendly specs designed to stay smooth at 60/120/165 Hz.
 */
object SereneMotion {
    // Expressive easing curves
    val EaseOut = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
    val EaseOutCubic = CubicBezierEasing(0.22f, 0.96f, 0.34f, 1.0f)
    val EaseInCubic = CubicBezierEasing(0.45f, 0.05f, 0.65f, 0.25f)
    val EaseOutBack = CubicBezierEasing(0.18f, 1.18f, 0.34f, 1.0f)
    val BloomCurve = CubicBezierEasing(0.14f, 1.0f, 0.28f, 1.0f)
    val ButterEase = EaseOut

    // Durations (ms)
    const val STATE_DURATION_MS = 140
    const val OVERLAY_FADE_MS = 220
    const val COLLAPSE_DURATION_MS = 240
    const val TAB_SLIDE_MS = 320
    const val EXPAND_DURATION_MS = 320
    const val BLOOM_CLOSE_MS = 220
    const val SEARCH_SETTLE_MS = 300
    const val OUTBOUND_MORPH_MS = 340
    const val BLOOM_SPAN_MS = 320

    // Living springs — omnibox & search (both open & reverse feel deliberate)
    val SearchOpenSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 360f)
    val SearchCloseSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 460f)
    val SearchMorphSpring = spring<Float>(dampingRatio = 0.80f, stiffness = 380f)
    val SearchOpenOffsetSpring = spring<IntOffset>(dampingRatio = 0.78f, stiffness = 360f)
    val SearchCloseOffsetSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 460f)

    // Tab stack & iOS 15 navigation push/pop springs
    val TabStackEnterSpring = spring<Float>(dampingRatio = 0.78f, stiffness = 340f)
    val TabStackExitSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 440f)
    val TabStackEnterOffsetSpring = spring<IntOffset>(dampingRatio = 0.78f, stiffness = 340f)
    val TabStackExitOffsetSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 440f)
    val SheetSlideSpring = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 380f)
    val IosSheetEnterSpring = spring<IntOffset>(dampingRatio = 0.90f, stiffness = 390f)
    val IosSheetExitSpring = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 440f)

    // Color & surface transitions
    val ColorTween = tween<Color>(durationMillis = OVERLAY_FADE_MS, easing = EaseOut)
    val AdaptiveBarColorTween = tween<Color>(durationMillis = OUTBOUND_MORPH_MS, easing = EaseOut)

    // Interactive UI physics
    val SpatialFast = spring<Float>(dampingRatio = 0.74f, stiffness = 460f)
    val PanelResize = spring<Float>(dampingRatio = 0.82f, stiffness = 380f)
    val SoftResize = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 360f)
    val PressReturn = spring<Float>(dampingRatio = 0.66f, stiffness = 440f)
    val TactilePress = spring<Float>(dampingRatio = 0.72f, stiffness = 500f)
    val CardSwipeBack = spring<Float>(dampingRatio = 0.74f, stiffness = 360f)

    // Reusable overlay / sheet transitions
    fun <T> enterSpec(durationMillis: Int = TAB_SLIDE_MS) =
        tween<T>(durationMillis = durationMillis, easing = EaseOut)

    fun <T> exitSpec(durationMillis: Int = COLLAPSE_DURATION_MS) =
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
