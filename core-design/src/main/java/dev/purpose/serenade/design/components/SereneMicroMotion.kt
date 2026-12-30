package dev.purpose.serenade.design.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.performSereneErrorShake
import dev.purpose.serenade.design.theme.rememberMotionMode

/**
 * Damped sinusoidal error shake (±6dp over 320ms) paired with `REJECT` haptic
 * synchronized to the first peak (TODO.md §6).
 */
@Composable
fun rememberErrorShakeOffsetPx(triggerKey: Int): Float {
    val density = LocalDensity.current
    val view = LocalView.current
    val mode = rememberMotionMode()
    val offset = remember { Animatable(0f) }
    val ampPx = with(density) { 6.dp.toPx() }

    LaunchedEffect(triggerKey) {
        if (triggerKey == 0) return@LaunchedEffect
        view.performSereneErrorShake()
        if (mode != SereneMotionMode.FULL) {
            offset.snapTo(0f)
            return@LaunchedEffect
        }
        offset.snapTo(0f)
        offset.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = 320
                -ampPx at 48
                ampPx * 0.85f at 112
                -ampPx * 0.55f at 176
                ampPx * 0.30f at 240
                0f at 320
            },
        )
    }
    return offset.value
}

fun Modifier.sereneErrorShake(offsetPx: Float): Modifier = this.graphicsLayer {
    translationX = offsetPx
}

/**
 * Vertical digit-slide counter (`Touch` archetype) for numeric badges:
 * tabs, blocked trackers, find matches, and download percentages (TODO.md §6 & §10).
 */
@Composable
fun SereneDigitCounter(
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    formatter: (Int) -> String = { it.toString() },
) {
    val mode = rememberMotionMode()
    AnimatedContent(
        targetState = count,
        modifier = modifier,
        transitionSpec = {
            if (mode == SereneMotionMode.OFF) {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            } else if (mode == SereneMotionMode.REDUCED) {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            } else {
                val upward = targetState >= initialState
                (slideInVertically(animationSpec = SereneMotion.archetypeSpring(dev.purpose.serenade.design.theme.MotionArchetype.TOUCH)) {
                    if (upward) it else -it
                } + fadeIn(SereneMotion.TouchSpring)) togetherWith
                    (slideOutVertically(animationSpec = SereneMotion.archetypeSpring(dev.purpose.serenade.design.theme.MotionArchetype.SETTLE)) {
                        if (upward) -it else it
                    } + fadeOut(SereneMotion.SettleSpring))
            }
        },
        label = "sereneDigitCounter",
    ) { value ->
        Text(
            text = formatter(value),
            color = color,
            style = style,
            maxLines = 1,
        )
    }
}
