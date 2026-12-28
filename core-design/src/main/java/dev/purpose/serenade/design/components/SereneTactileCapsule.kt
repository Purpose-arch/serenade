package dev.purpose.serenade.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Tactile Liquid Glass capsule modifier:
 * - soft grow-on-press (`1.03–1.07f`)
 * - silky radial touch-following glow with animated fade
 * - volume-preserving `tanh` rubber stretch along drag axis
 * - organic spring return (`SereneMotion.PressReturn`)
 * Uses [PointerEventPass.Initial] so `clickable`, haptics, and accessibility continue working.
 */
fun Modifier.sereneTactileCapsule(
    enabled: Boolean = true,
    shape: Shape,
    pressScale: Float = 1.055f,
    maxDragDp: Float = 7f,
    glowColor: Color = Color.White,
    glowAlpha: Float = 0.22f,
): Modifier = composed {
    if (!enabled) return@composed this
    val reducedMotion = rememberPrefersReducedMotion()
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val glow = remember { Animatable(0f) }
    val stretchOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var touchPoint by remember { mutableStateOf(Offset.Unspecified) }

    this
        .graphicsLayer {
            val s = scale.value
            val d = stretchOffset.value
            val maxPx = maxDragDp * density
            val mag = hypot(d.x, d.y)
            if (reducedMotion || mag < 0.5f) {
                scaleX = s
                scaleY = s
                translationX = 0f
                translationY = 0f
            } else {
                val stretch = 1f + 0.068f * tanh((mag / (maxPx.coerceAtLeast(1f) * 2.2f)).toDouble()).toFloat()
                val horizontalBias = abs(d.x) >= abs(d.y)
                scaleX = s * if (horizontalBias) stretch else (1f / stretch)
                scaleY = s * if (horizontalBias) (1f / stretch) else stretch
                translationX = (maxPx * tanh((d.x / (maxPx * 2.6f)).toDouble())).toFloat()
                translationY = (maxPx * tanh((d.y / (maxPx * 2.6f)).toDouble())).toFloat()
            }
        }
        .drawWithContent {
            drawContent()
            val g = glow.value
            if (!reducedMotion && g > 0.01f && touchPoint != Offset.Unspecified) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val radius = size.maxDimension * 0.78f
                val brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = glowAlpha * g),
                        Color.Transparent,
                    ),
                    center = touchPoint,
                    radius = radius.coerceAtLeast(1f),
                )
                drawOutline(outline = outline, brush = brush)
            }
        }
        .pointerInput(pressScale, reducedMotion) {
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial,
                )
                val startPos = down.position
                touchPoint = startPos
                if (!reducedMotion) {
                    scope.launch { glow.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 620f)) }
                    scope.launch { scale.animateTo(pressScale, SereneMotion.TactilePress) }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        touchPoint = change.position
                        if (!reducedMotion) {
                            scope.launch {
                                stretchOffset.snapTo(change.position - startPos)
                            }
                        }
                    }
                } finally {
                    if (!reducedMotion) {
                        scope.launch { glow.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 340f)) }
                        scope.launch { scale.animateTo(1f, SereneMotion.PressReturn) }
                        scope.launch {
                            stretchOffset.animateTo(
                                Offset.Zero,
                                spring(dampingRatio = 0.66f, stiffness = 390f),
                            )
                        }
                    }
                }
            }
        }
}
