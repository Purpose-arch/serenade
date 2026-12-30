package dev.purpose.serenade.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.MotionArchetype
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.animateRetargetable
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SereneToastData(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val durationMs: Long = 4200L,
    val onAction: (() -> Unit)? = null,
    val onTap: (() -> Unit)? = null,
)

private val StackDepthScales = floatArrayOf(1.0f, 0.95f, 0.90f)
private val StackDepthOffsetsDp = floatArrayOf(0f, -10f, -19f)
private val StackDepthAlphas = floatArrayOf(1.0f, 0.86f, 0.68f)

/**
 * Floating iOS-style toast host supporting a Sonner-inspired stack of up to 3 visible toasts
 * with depth scaling (`1.0 / 0.95 / 0.90`), tap-to-expand, velocity-handoff swipe dismiss,
 * and a subtle live timer progress bar.
 */
@Composable
fun SereneGlassToastHost(
    toast: SereneToastData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SereneGlassToastStackHost(
        toasts = remember(toast) { if (toast != null) listOf(toast) else emptyList() },
        onDismiss = { onDismiss() },
        modifier = modifier,
    )
}

@Composable
fun SereneGlassToastStackHost(
    toasts: List<SereneToastData>,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val motionMode = rememberMotionMode()
    var expanded by remember { mutableStateOf(false) }
    val visible = remember(toasts) { toasts.takeLast(3).reversed() }

    LaunchedEffect(visible.size) {
        if (visible.size <= 1) expanded = false
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        visible.forEachIndexed { index, item ->
            val targetScale = if (expanded) 1f else StackDepthScales.getOrElse(index) { 0.90f }
            val targetOffsetDp = if (expanded) {
                -(index * 58f)
            } else {
                StackDepthOffsetsDp.getOrElse(index) { -19f }
            }
            val targetAlpha = if (expanded) 1f else StackDepthAlphas.getOrElse(index) { 0.68f }
            val animScale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = if (motionMode == SereneMotionMode.FULL) {
                    SereneMotion.MorphSpring
                } else {
                    SereneMotion.modeAwareFade(motionMode)
                },
                label = "toastStackScale",
            )
            val animOffsetPx by animateFloatAsState(
                targetValue = with(density) { targetOffsetDp.dp.toPx() },
                animationSpec = if (motionMode == SereneMotionMode.FULL) {
                    SereneMotion.SpatialSpring
                } else {
                    SereneMotion.modeAwareFade(motionMode)
                },
                label = "toastStackOffset",
            )
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = SereneMotion.modeAwareFade(motionMode),
                label = "toastStackAlpha",
            )

            SereneToastPill(
                toast = item,
                isFront = index == 0,
                motionMode = motionMode,
                stackScale = animScale,
                stackOffsetY = animOffsetPx,
                stackAlpha = animAlpha,
                canExpandStack = !expanded && visible.size > 1 && index == 0,
                onExpandStack = { expanded = true },
                onDismiss = { onDismiss(item.id) },
            )
        }
    }
}

@Composable
private fun SereneToastPill(
    toast: SereneToastData,
    isFront: Boolean,
    motionMode: SereneMotionMode,
    stackScale: Float,
    stackOffsetY: Float,
    stackAlpha: Float,
    canExpandStack: Boolean,
    onExpandStack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember(toast.id) { Animatable(0f) }
    val timerProgress = remember(toast.id) { Animatable(1f) }
    val velocityTracker = remember(toast.id) { VelocityTracker() }
    val dismissThresholdPx = with(density) { 36.dp.toPx() }
    val dismissVelocityThreshold = with(density) { 420.dp.toPx() }
    val fadeDistancePx = with(density) { 96.dp.toPx() }
    val maxUpRubberPx = with(density) { 28.dp.toPx() }

    LaunchedEffect(toast.id) {
        dragOffsetY.snapTo(0f)
        if (isFront) {
            view.performSereneSegmentTick()
        }
        timerProgress.snapTo(1f)
        if (motionMode == SereneMotionMode.OFF) {
            delay(toast.durationMs)
        } else {
            timerProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = toast.durationMs.toInt(), easing = LinearEasing),
            )
        }
        onDismiss()
    }

    AnimatedVisibility(
        visible = true,
        enter = when (motionMode) {
            SereneMotionMode.OFF -> fadeIn(tween(0))
            SereneMotionMode.REDUCED -> fadeIn(SereneMotion.modeAwareFade(motionMode))
            SereneMotionMode.FULL -> fadeIn(SereneMotion.MorphSpring) +
                scaleIn(initialScale = 0.92f, animationSpec = SereneMotion.MorphSpring) +
                slideInVertically(
                    animationSpec = SereneMotion.SearchOpenOffsetSpring,
                    initialOffsetY = { it },
                )
        },
        exit = when (motionMode) {
            SereneMotionMode.OFF -> fadeOut(tween(0))
            SereneMotionMode.REDUCED -> fadeOut(SereneMotion.modeAwareFade(motionMode))
            SereneMotionMode.FULL -> fadeOut(SereneMotion.SettleSpring) +
                scaleOut(targetScale = 0.95f, animationSpec = SereneMotion.SettleSpring) +
                slideOutVertically(
                    animationSpec = SereneMotion.SearchCloseOffsetSpring,
                    targetOffsetY = { it },
                )
        },
    ) {
        val pillTapAction = toast.onTap
        Column(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .graphicsLayer {
                    translationY = stackOffsetY + dragOffsetY.value
                    scaleX = stackScale
                    scaleY = stackScale
                    val downProgress = (dragOffsetY.value / fadeDistancePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    alpha = stackAlpha * (1f - downProgress * 0.65f)
                }
                .pointerInput(toast.id, dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetY.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                            }
                        },
                        onDragEnd = {
                            val vy = velocityTracker.calculateVelocity().y
                            val projected = dragOffsetY.value + vy * SereneDockPhysics.FlingProjectionSec
                            if (projected >= dismissThresholdPx || vy >= dismissVelocityThreshold) {
                                view.performSereneSegmentTick()
                                scope.launch {
                                    dragOffsetY.animateRetargetable(
                                        targetValue = fadeDistancePx * 1.4f,
                                        archetype = MotionArchetype.SETTLE,
                                        mode = motionMode,
                                        velocityOverride = vy,
                                    )
                                    onDismiss()
                                }
                            } else {
                                scope.launch {
                                    dragOffsetY.animateRetargetable(
                                        targetValue = 0f,
                                        archetype = MotionArchetype.SETTLE,
                                        mode = motionMode,
                                        velocityOverride = vy,
                                    )
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val next = dragOffsetY.value + dragAmount
                            val damped = if (next < 0f) {
                                SereneDockPhysics.rubberBand(next, maxUpRubberPx)
                            } else {
                                next
                            }
                            change.consume()
                            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                dragOffsetY.snapTo(damped)
                            }
                        },
                    )
                }
                .shadow(
                    elevation = 10.dp,
                    shape = SereneShapes.Capsule,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.25f),
                )
                .sereneGlass(
                    shape = SereneShapes.Capsule,
                    fillColor = palette.surfaceElevated.copy(alpha = 0.95f),
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.65.dp,
                    specularTopAlpha = 0.08f,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (canExpandStack) {
                            view.performSereneSegmentTick()
                            onExpandStack()
                        } else if (pillTapAction != null) {
                            view.performSereneSegmentTick()
                            pillTapAction.invoke()
                            onDismiss()
                        } else {
                            onDismiss()
                        }
                    },
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = toast.message.lowercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (toast.actionLabel != null && toast.onAction != null) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = toast.actionLabel.lowercase(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                        maxLines = 1,
                        modifier = Modifier
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.06f,
                                maxDragDp = 4f,
                                glowColor = palette.accent,
                                glowAlpha = 0.16f,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    toast.onAction.invoke()
                                    onDismiss()
                                },
                            ),
                    )
                }
            }
            if (isFront && motionMode != SereneMotionMode.OFF) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .graphicsLayer {
                            scaleX = timerProgress.value
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        }
                        .clip(SereneShapes.Capsule)
                        .background(palette.accent.copy(alpha = 0.55f)),
                )
            }
        }
    }
}
