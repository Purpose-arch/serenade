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
    // Expressive easing curves (softened & living)
    val EaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
    val EaseOutCubic = CubicBezierEasing(0.25f, 1.0f, 0.35f, 1.0f)
    val EaseInCubic = CubicBezierEasing(0.42f, 0.04f, 0.62f, 0.24f)
    val EaseOutBack = CubicBezierEasing(0.22f, 1.12f, 0.36f, 1.0f)
    val BloomCurve = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val ButterEase = EaseOut

    // Durations (ms)
    const val STATE_DURATION_MS = 180
    const val OVERLAY_FADE_MS = 280
    const val COLLAPSE_DURATION_MS = 280
    const val TAB_SLIDE_MS = 420
    const val EXPAND_DURATION_MS = 420
    const val BLOOM_CLOSE_MS = 280
    const val SEARCH_SETTLE_MS = 380
    const val OUTBOUND_MORPH_MS = 400
    const val BLOOM_SPAN_MS = 520

    // Living springs — omnibox & search (Wave Rise)
    val SearchOpenSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 280f)
    val SearchCloseSpring = spring<Float>(dampingRatio = 0.90f, stiffness = 380f)
    val SearchMorphSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 300f)
    val SearchOpenOffsetSpring = spring<IntOffset>(dampingRatio = 0.82f, stiffness = 280f)
    val SearchCloseOffsetSpring = spring<IntOffset>(dampingRatio = 0.90f, stiffness = 380f)

    // Tab stack (Deck Deal), Hero Zoom & iOS Parallax push/pop springs
    val TabStackEnterSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 300f)
    val TabStackExitSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 380f)
    val TabStackEnterOffsetSpring = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 300f)
    val TabStackExitOffsetSpring = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 380f)
    val TabSwitchSpring = spring<Float>(dampingRatio = 0.94f, stiffness = 240f, visibilityThreshold = 0.0005f)
    val HeroZoomEnterSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 280f)
    val SpaceTransitionSpring = spring<Float>(dampingRatio = 0.90f, stiffness = 250f, visibilityThreshold = 0.0005f)
    val SheetSlideSpring = spring<IntOffset>(dampingRatio = 0.90f, stiffness = 340f)
    val IosSheetEnterSpring = spring<IntOffset>(dampingRatio = 0.90f, stiffness = 340f)
    val IosSheetExitSpring = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 380f)
    val IosSheetParallaxPushSpring = spring<Float>(dampingRatio = 0.90f, stiffness = 340f)
    val IosSheetParallaxPopSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 380f)

    // Color & surface transitions
    val ColorTween = tween<Color>(durationMillis = OVERLAY_FADE_MS, easing = EaseOut)
    val AdaptiveBarColorTween = tween<Color>(durationMillis = 480, easing = EaseOut)

    // Interactive UI physics
    val SpatialFast = spring<Float>(dampingRatio = 0.78f, stiffness = 380f)
    val PanelResize = spring<Float>(dampingRatio = 0.84f, stiffness = 310f)
    val SoftResize = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 300f)
    val PressReturn = spring<Float>(dampingRatio = 0.74f, stiffness = 380f)
    val TactilePress = spring<Float>(dampingRatio = 0.78f, stiffness = 440f)
    val CardSwipeBack = spring<Float>(dampingRatio = 0.80f, stiffness = 320f)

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
