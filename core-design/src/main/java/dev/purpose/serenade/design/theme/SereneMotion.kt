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
 * Motion tokens ported directly from FlClash:
 * - Search springs: `ui/scaffold/scaffold_search_motion.dart`
 * - Curves & durations: `current_outbound_toggle.dart`, `proxies/common.dart`, `home.dart`
 */
object SereneMotion {
    // Flutter Curves equivalents used in FlClash
    val EaseOut = CubicBezierEasing(0.0f, 0.0f, 0.58f, 1.0f)
    val EaseInOut = CubicBezierEasing(0.42f, 0.0f, 0.58f, 1.0f)
    val EaseOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1.0f)
    val EaseInCubic = CubicBezierEasing(0.55f, 0.055f, 0.675f, 0.19f)
    val EaseOutBack = CubicBezierEasing(0.175f, 0.885f, 0.32f, 1.275f)
    val BloomCurve = CubicBezierEasing(0.3f, 1.25f, 0.5f, 1.0f)
    val ButterEase = EaseOutCubic

    // FlClash durations (ms)
    const val STATE_DURATION_MS = 150
    const val OVERLAY_FADE_MS = 200
    const val COLLAPSE_DURATION_MS = 250
    const val TAB_SLIDE_MS = 300
    const val EXPAND_DURATION_MS = 320
    const val BLOOM_CLOSE_MS = 420
    const val SEARCH_SETTLE_MS = 450
    const val OUTBOUND_MORPH_MS = 450
    const val BLOOM_SPAN_MS = 500

    // FlClash exact springs from scaffold_search_motion.dart
    val SearchOpenSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 390f)
    val SearchCloseSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 600f)
    val SearchMorphSpring = spring<Float>(dampingRatio = 0.77f, stiffness = 241f)
    val SearchOpenOffsetSpring = spring<IntOffset>(dampingRatio = 0.75f, stiffness = 390f)
    val SearchCloseOffsetSpring = spring<IntOffset>(dampingRatio = 0.75f, stiffness = 600f)

    // Color & surface specs
    val ColorTween = tween<Color>(durationMillis = OVERLAY_FADE_MS, easing = EaseOutCubic)
    val AdaptiveBarColorTween = tween<Color>(durationMillis = OUTBOUND_MORPH_MS, easing = EaseOutCubic)

    // UI physics specs
    val SpatialFast = spring<Float>(dampingRatio = 0.75f, stiffness = 480f)
    val PanelResize = spring<Float>(dampingRatio = 0.80f, stiffness = 390f)
    val SoftResize = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)
    val PressReturn = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)

    // Reusable overlay / sheet transitions aligned to FlClash timings
    fun <T> enterSpec(durationMillis: Int = TAB_SLIDE_MS) =
        tween<T>(durationMillis = durationMillis, easing = EaseOutCubic)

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
