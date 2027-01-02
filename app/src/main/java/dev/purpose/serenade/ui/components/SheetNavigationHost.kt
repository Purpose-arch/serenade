package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.MotionArchetype
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.animateRetargetable
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.ui.ActiveOverlay
import kotlinx.coroutines.launch

/**
 * Authentic iOS push/pop side-slide navigation host for full-screen sheets
 * (Settings, Flags, Bookmarks, History, Downloads, Archive).
 * Synced to `MotionArchetype.SPATIAL` / `SETTLE` with velocity-handoff edge swipe.
 */
@Composable
fun SheetNavigationHost(
    sheetOverlay: ActiveOverlay?,
    screenWidthPx: Float,
    reducedMotion: Boolean,
    sheetParallax: Animatable<Float, AnimationVector1D>,
    archiveParallax: Animatable<Float, AnimationVector1D>,
    onNavigateBack: (ActiveOverlay) -> Unit,
    content: @Composable (ActiveOverlay) -> Unit,
) {
    val density = LocalDensity.current
    val currentMotionMode = rememberMotionMode()
    val motionMode = if (reducedMotion) SereneMotionMode.REDUCED else currentMotionMode
    val swipedOutOverlay = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<ActiveOverlay?>(null) }

    AnimatedContent(
        targetState = sheetOverlay,
        transitionSpec = {
            val isPush = (initialState == null && targetState != null) ||
                (initialState == ActiveOverlay.SETTINGS && targetState == ActiveOverlay.FLAGS)
            val alreadySwipedOut = initialState != null && swipedOutOverlay.value == initialState
            val spec = if (alreadySwipedOut) {
                swipedOutOverlay.value = null
                fadeIn(SereneMotion.modeAwareFade(motionMode, 120)) togetherWith fadeOut(androidx.compose.animation.core.snap())
            } else if (motionMode != SereneMotionMode.FULL) {
                fadeIn(SereneMotion.modeAwareFade(motionMode)) togetherWith
                    fadeOut(SereneMotion.modeAwareFade(motionMode))
            } else if (isPush) {
                (slideInHorizontally(
                    animationSpec = SereneMotion.IosSheetEnterSpring,
                    initialOffsetX = { it },
                ) togetherWith (
                    slideOutHorizontally(
                        animationSpec = SereneMotion.IosSheetExitSpring,
                        targetOffsetX = { -(it * 0.28f).toInt() },
                    ) + fadeOut(animationSpec = SereneMotion.SettleSpring, targetAlpha = 0.78f)
                    )).apply {
                    targetContentZIndex = 1f
                }
            } else {
                ((slideInHorizontally(
                    animationSpec = SereneMotion.IosSheetEnterSpring,
                    initialOffsetX = { -(it * 0.28f).toInt() },
                ) + fadeIn(animationSpec = SereneMotion.SpatialSpring, initialAlpha = 0.78f)) togetherWith
                    slideOutHorizontally(
                        animationSpec = SereneMotion.IosSheetExitSpring,
                        targetOffsetX = { it },
                    )).apply {
                    targetContentZIndex = 0f
                }
            }
            spec using SizeTransform(clip = false)
        },
        label = "sheetOverlayTransition",
    ) { overlay ->
        if (overlay == null) return@AnimatedContent
        val backTarget = when (overlay) {
            ActiveOverlay.ARCHIVE -> ActiveOverlay.TABS
            ActiveOverlay.FLAGS -> ActiveOverlay.SETTINGS
            else -> ActiveOverlay.NONE
        }
        val parallaxAnim = if (overlay == ActiveOverlay.ARCHIVE) archiveParallax else sheetParallax
        val scopeSwipe = rememberCoroutineScope()
        val edgeWidthPx = with(density) { SereneMotion.EdgeSwipeZoneDp.dp.toPx() }
        val dragX = remember(overlay) { Animatable(0f) }
        val velocityTracker = remember(overlay) { VelocityTracker() }
        val useManualEdgeFallback = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        androidx.activity.compose.PredictiveBackHandler(enabled = true) { progressFlow ->
            dragX.stop()
            if (overlay != ActiveOverlay.FLAGS) {
                parallaxAnim.stop()
            }
            try {
                progressFlow.collect { event ->
                    val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                    val offset = p * screenWidthPx
                    dragX.snapTo(offset)
                    if (overlay != ActiveOverlay.FLAGS) {
                        parallaxAnim.snapTo((1f - p).coerceIn(0f, 1f))
                    }
                }
                swipedOutOverlay.value = overlay
                kotlinx.coroutines.coroutineScope {
                    launch {
                        dragX.animateRetargetable(
                            targetValue = screenWidthPx,
                            archetype = MotionArchetype.SETTLE,
                            mode = motionMode,
                        )
                    }
                    if (overlay != ActiveOverlay.FLAGS) {
                        launch {
                            parallaxAnim.animateRetargetable(
                                targetValue = 0f,
                                archetype = MotionArchetype.SETTLE,
                                mode = motionMode,
                            )
                        }
                    }
                }
                onNavigateBack(backTarget)
            } catch (_: kotlinx.coroutines.CancellationException) {
                scopeSwipe.launch {
                    dragX.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                }
                if (overlay != ActiveOverlay.FLAGS) {
                    scopeSwipe.launch {
                        parallaxAnim.animateRetargetable(1f, MotionArchetype.SPATIAL, motionMode)
                    }
                }
            }
        }

        val edgeDragModifier = if (useManualEdgeFallback) {
            Modifier.pointerInput(overlay, screenWidthPx) {
                var startedAtEdge = false
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        startedAtEdge = start.x <= edgeWidthPx
                        velocityTracker.resetTracking()
                        if (startedAtEdge) {
                            scopeSwipe.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                dragX.stop()
                                if (overlay != ActiveOverlay.FLAGS) parallaxAnim.stop()
                            }
                        }
                    },
                    onDragCancel = {
                        if (!startedAtEdge) return@detectHorizontalDragGestures
                        startedAtEdge = false
                        scopeSwipe.launch {
                            dragX.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                        }
                        if (overlay != ActiveOverlay.FLAGS) {
                            scopeSwipe.launch {
                                parallaxAnim.animateRetargetable(1f, MotionArchetype.SPATIAL, motionMode)
                            }
                        }
                    },
                    onDragEnd = {
                        if (!startedAtEdge) return@detectHorizontalDragGestures
                        startedAtEdge = false
                        val vx = velocityTracker.calculateVelocity().x
                        val projected = dragX.value + vx * SereneDockPhysics.FlingProjectionSec
                        if (projected / screenWidthPx > 0.28f) {
                            swipedOutOverlay.value = overlay
                            scopeSwipe.launch {
                                kotlinx.coroutines.coroutineScope {
                                    launch {
                                        dragX.animateRetargetable(
                                            targetValue = screenWidthPx,
                                            archetype = MotionArchetype.SETTLE,
                                            mode = motionMode,
                                            velocityOverride = vx,
                                        )
                                    }
                                    if (overlay != ActiveOverlay.FLAGS) {
                                        launch {
                                            parallaxAnim.animateRetargetable(
                                                targetValue = 0f,
                                                archetype = MotionArchetype.SETTLE,
                                                mode = motionMode,
                                            )
                                        }
                                    }
                                }
                                onNavigateBack(backTarget)
                            }
                        } else {
                            scopeSwipe.launch {
                                dragX.animateRetargetable(
                                    targetValue = 0f,
                                    archetype = MotionArchetype.SETTLE,
                                    mode = motionMode,
                                    velocityOverride = vx,
                                )
                            }
                            if (overlay != ActiveOverlay.FLAGS) {
                                scopeSwipe.launch {
                                    parallaxAnim.animateRetargetable(1f, MotionArchetype.SPATIAL, motionMode)
                                }
                            }
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (!startedAtEdge) return@detectHorizontalDragGestures
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        val next = (dragX.value + dragAmount).coerceIn(0f, screenWidthPx)
                        scopeSwipe.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            dragX.snapTo(next)
                        }
                        if (overlay != ActiveOverlay.FLAGS) {
                            scopeSwipe.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                parallaxAnim.snapTo(1f - (next / screenWidthPx))
                            }
                        }
                    },
                )
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(edgeDragModifier)
                .graphicsLayer { translationX = dragX.value },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-14).dp)
                    .width(14.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                        ),
                    ),
            )
            content(overlay)
        }
    }
}
