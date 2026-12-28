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

object SereneMotionState {
    var preset: AnimationPreset by mutableStateOf(AnimationPreset.FULL)
}

object SereneMotion {
    val ButterEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val ColorTween = tween<Color>(durationMillis = 220, easing = ButterEase)
    val AdaptiveBarColorTween = tween<Color>(durationMillis = 450, easing = ButterEase)
    val SpatialFast = spring<Float>(dampingRatio = 0.80f, stiffness = 480f)
    val PanelResize = spring<Float>(dampingRatio = 0.84f, stiffness = 360f)
    val SoftResize = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)
    val PressReturn = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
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
