package dev.purpose.serenade.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.MotionArchetype
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.animateRetargetable
import dev.purpose.serenade.design.theme.performSereneRefreshThreshold
import dev.purpose.serenade.design.theme.rememberMotionMode
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Edge-swipe back/forward gesture overlay (`0..24dp` zones, axis lock-on `1.25x`,
 * rubber-band resistance, single-shot haptic threshold with ±12% hysteresis, and
 * glass chevron arc).
 */
@Composable
fun EdgeSwipeNavigator(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (pageTranslationX: () -> Float) -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()

    val edgeZonePx = with(density) { SereneMotion.EdgeSwipeZoneDp.dp.toPx() }
    val lockSlopPx = with(density) { SereneMotion.GestureLockThresholdDp.dp.toPx() }
    val triggerPx = with(density) { 78.dp.toPx() }
    val maxDragPx = with(density) { 120.dp.toPx() }
    val chevronStartOffsetPx = with(density) { 22.dp.toPx() }
    val chevronTravelPx = with(density) { 30.dp.toPx() }

    val dragX = remember { Animatable(0f) }
    val chevronPath = remember { Path() }
    var activeEdge by remember { mutableIntStateOf(0) } // -1 back (left), +1 forward (right)
    var gestureId by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(canGoBack, canGoForward) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat()
                    val edge = when {
                        canGoBack && down.position.x <= edgeZonePx -> -1
                        canGoForward && down.position.x >= w - edgeZonePx -> 1
                        else -> 0
                    }
                    if (edge == 0) return@awaitEachGesture
                    val currentGestureId = ++gestureId
                    activeEdge = edge
                    scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        dragX.stop()
                    }

                    var locked = false
                    var crossed = false
                    var releasedNormally = false
                    var dx = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                releasedNormally = true
                                break
                            }
                            dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!locked) {
                                if (abs(dy) > lockSlopPx && abs(dy) > abs(dx)) break
                                if (abs(dx) > lockSlopPx && abs(dx) > abs(dy) * SereneMotion.GestureLockRatio) {
                                    locked = true
                                }
                            }
                            if (locked) {
                                val directed = if (edge == -1) dx.coerceAtLeast(0f) else (-dx).coerceAtLeast(0f)
                                val banded = SereneDockPhysics.rubberBand(directed, maxDragPx)
                                val signed = if (edge == -1) banded else -banded
                                if (directed >= triggerPx && !crossed) {
                                    crossed = true
                                    view.performSereneRefreshThreshold()
                                } else if (directed < triggerPx * 0.88f && crossed) {
                                    crossed = false
                                }
                                change.consume()
                                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                    dragX.snapTo(signed)
                                }
                            }
                        }
                    } finally {
                        if (releasedNormally && crossed) {
                            if (edge == -1) onGoBack() else onGoForward()
                        }
                        scope.launch {
                            dragX.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                            if (gestureId == currentGestureId) {
                                activeEdge = 0
                            }
                        }
                    }
                }
            },
    ) {
        content { if (motionMode == SereneMotionMode.FULL) dragX.value * 0.18f else 0f }

        if (activeEdge != 0 && motionMode != SereneMotionMode.OFF) {
            val isBack = activeEdge == -1
            Box(
                modifier = Modifier
                    .align(if (isBack) Alignment.CenterStart else Alignment.CenterEnd)
                    .size(44.dp)
                    .graphicsLayer {
                        val progress = (abs(dragX.value) / triggerPx).coerceIn(0f, 1f)
                        translationX = if (isBack) {
                            -chevronStartOffsetPx + progress * chevronTravelPx
                        } else {
                            chevronStartOffsetPx - progress * chevronTravelPx
                        }
                        alpha = if (progress > 0.04f) progress else 0f
                        val s = 0.72f + 0.28f * progress
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                val accent = palette.accent
                val bg = palette.surfaceElevated.copy(alpha = 0.90f)
                Canvas(modifier = Modifier.size(38.dp)) {
                    val progress = (abs(dragX.value) / triggerPx).coerceIn(0f, 1f)
                    if (progress <= 0.04f) return@Canvas
                    drawCircle(color = bg)
                    drawCircle(
                        color = Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.70f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val off = 4.5.dp.toPx()
                    chevronPath.reset()
                    if (isBack) {
                        chevronPath.moveTo(cx + off * 0.5f, cy - off)
                        chevronPath.lineTo(cx - off * 0.5f, cy)
                        chevronPath.lineTo(cx + off * 0.5f, cy + off)
                    } else {
                        chevronPath.moveTo(cx - off * 0.5f, cy - off)
                        chevronPath.lineTo(cx + off * 0.5f, cy)
                        chevronPath.lineTo(cx - off * 0.5f, cy + off)
                    }
                    drawPath(
                        path = chevronPath,
                        color = if (progress >= 0.99f) accent else palette.textPrimary,
                        style = Stroke(
                            width = 2.1.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
