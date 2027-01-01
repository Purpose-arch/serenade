package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.purpose.serenade.R
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.AdaptiveColorUtils
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.icons.AnimatedSecurityLockIcon
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneMotionState
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Seamless adaptive TOP (or BOTTOM) address bar:
 * - Extends background behind status bar (or nav bar in bottom mode).
 * - Smooth Glass Shimmer only while loading (zero idle frames).
 * - Free omni-directional `tanh` liquid-glass drag with live page peek callbacks
 *   and playful omni-directional drag on the `⋯` menu button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdaptiveAddressBar(
    domain: String,
    isSecure: Boolean,
    isLoading: Boolean,
    sampledColorHex: String,
    darkeningActive: Boolean,
    position: AddressBarPosition,
    onBarClick: () -> Unit,
    onBarLongClick: () -> Unit,
    onSwipeTab: (delta: Int, fast: Boolean) -> Unit,
    onSwipeToTabs: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuAnchorPositioned: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    onDragPreview: (dxFraction: Float, dyFraction: Float) -> Unit = { _, _ -> },
    onDragRelease: (committed: Boolean) -> Unit = {},
    onLockClick: () -> Unit = {},
    isNewTab: Boolean = false,
    isPrivate: Boolean = false,
    isDissolved: Boolean = false,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val fallbackSurface = palette.background
    var debouncedColorHex by remember { mutableStateOf(sampledColorHex) }
    LaunchedEffect(sampledColorHex) {
        if (sampledColorHex != debouncedColorHex) {
            delay(SereneMotion.AdaptiveColorDebounceMs)
            debouncedColorHex = sampledColorHex
        }
    }
    val parsedColor = remember(debouncedColorHex, darkeningActive, fallbackSurface) {
        val raw = AdaptiveColorUtils.parseHexColor(debouncedColorHex) ?: fallbackSurface
        if (debouncedColorHex.isBlank()) raw else AdaptiveColorUtils.applyDarkModeClamp(raw, darkeningActive)
    }
    val animatedBg by animateColorAsState(
        targetValue = parsedColor,
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.AdaptiveBarColorTween,
        label = "adaptiveBarBg",
    )
    val barColors = remember(animatedBg) { AdaptiveColorUtils.resolveBarColors(animatedBg) }

    LaunchedEffect(barColors.lightStatusBarIcons, position) {
        val activity = view.context as? android.app.Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (position == AddressBarPosition.TOP) {
            controller.isAppearanceLightStatusBars = barColors.lightStatusBarIcons
        } else {
            controller.isAppearanceLightNavigationBars = barColors.lightStatusBarIcons
        }
    }

    val shimmerProgress = if (isLoading && motionMode == SereneMotionMode.FULL) {
        val shimmerTransition = rememberInfiniteTransition(label = "glassShimmer")
        shimmerTransition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerX",
        ).value
    } else {
        -0.5f
    }

    val density = LocalDensity.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenWidthPx = with(density) {
        configuration.screenWidthDp.dp.toPx().coerceAtLeast(1f)
    }
    val horizThresholdPx = with(density) { 48.dp.toPx() }
    val vertThresholdPx = with(density) { 52.dp.toPx() }
    // Anchored liquid-glass stretch: tiny shift, pronounced elastic elongation along pull vector
    val maxPullXPx = with(density) { 6.dp.toPx() }
    val maxPullYPx = with(density) { 5.dp.toPx() }
    val falloffXPx = with(density) { 68.dp.toPx() }
    val falloffYPx = with(density) { 60.dp.toPx() }
    val currentOnSwipeTab by rememberUpdatedState(onSwipeTab)
    val currentOnSwipeToTabs by rememberUpdatedState(onSwipeToTabs)
    val currentOnDragPreview by rememberUpdatedState(onDragPreview)
    val currentOnDragRelease by rememberUpdatedState(onDragRelease)

    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val glowAlpha = remember { Animatable(0f) }
    var glowCenter by remember { mutableStateOf(Offset.Unspecified) }
    var livePullX by remember { mutableFloatStateOf(0f) }
    var livePullY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val dissolveProgress by animateFloatAsState(
        targetValue = if (isDissolved && position == AddressBarPosition.TOP && !isNewTab && !isLoading && !isDragging) 1f else 0f,
        animationSpec = if (motionMode == SereneMotionMode.FULL) {
            androidx.compose.animation.core.spring(
                dampingRatio = 0.94f,
                stiffness = SereneMotionState.scaledStiffness(220f),
                visibilityThreshold = 0.001f,
            )
        } else {
            SereneMotion.modeAwareFade(motionMode)
        },
        label = "barDissolve",
    )
    val chromeAlpha = (1f - dissolveProgress).coerceIn(0f, 1f)
    val lockWidthProgress = (1f - dissolveProgress * 2.0f).coerceIn(0f, 1f)
    // Fade lock icon out before width collapses so it never squishes into a gray dot.
    val lockAlpha = (1f - dissolveProgress * 3.4f).coerceIn(0f, 1f)
    // Fixed outer vertical padding prevents per-frame layout-height/padding rounding jumps;
    // the pill glides upward purely via subpixel graphicsLayer translationY.
    val capsuleHeight = androidx.compose.ui.unit.lerp(SereneTokens.AddressCapsuleHeight, 28.dp, dissolveProgress)
    val capsulePadH = androidx.compose.ui.unit.lerp(16.dp, 14.dp, dissolveProgress)
    // Pre-composite the expanded translucent tint over animatedBg so lerping to islandFill
    // never mixes straight white@0.09 with dark@0.82 into a bright milky-gray flash mid-morph.
    val expandedCapsuleBase = androidx.compose.ui.graphics.lerp(
        animatedBg,
        if (barColors.lightStatusBarIcons) Color.Black else Color.White,
        if (barColors.lightStatusBarIcons) 0.065f else 0.09f,
    )
    val islandFill = if (barColors.lightStatusBarIcons) {
        Color.White.copy(alpha = 0.88f)
    } else {
        Color(0xFF14161A).copy(alpha = 0.86f)
    }
    val islandRimTop = if (barColors.lightStatusBarIcons) {
        Color.Black.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.22f)
    }
    val islandRimBottom = if (barColors.lightStatusBarIcons) {
        Color.Black.copy(alpha = 0.06f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val effectiveCapsuleFill = androidx.compose.ui.graphics.lerp(expandedCapsuleBase, islandFill, dissolveProgress)
    val effectiveRimTop = androidx.compose.ui.graphics.lerp(barColors.capsuleRimTop, islandRimTop, dissolveProgress)
    val effectiveRimBottom = androidx.compose.ui.graphics.lerp(barColors.capsuleRimBottom, islandRimBottom, dissolveProgress)
    var islandContentWidthPx by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (position == AddressBarPosition.TOP) {
            // Solid dominant color behind the system status bar so scrolled page content
            // never bleeds behind system icons (clock, signal, battery).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(animatedBg)
                    .statusBarsPadding(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.00f to animatedBg,
                        0.32f to animatedBg.copy(alpha = (1f - 0.38f * dissolveProgress).coerceIn(0f, 1f)),
                        0.68f to animatedBg.copy(alpha = (1f - 0.78f * dissolveProgress).coerceIn(0f, 1f)),
                        1.00f to animatedBg.copy(alpha = chromeAlpha),
                    ),
                )
                .then(
                    if (position == AddressBarPosition.BOTTOM) {
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val maxW = constraints.maxWidth
                        val menuSlotPx = (SereneTokens.MenuCircleSize + 8.dp).roundToPx()
                        val expandedW = (maxW - menuSlotPx).coerceAtLeast(0)
                        val minIslandW = 88.dp.roundToPx().coerceAtMost(expandedW)
                        val finalPadHPx = 14.dp.roundToPx()
                        val islandBufferPx = 8.dp.roundToPx()
                        val targetIslandW = if (islandContentWidthPx > 0) {
                            (islandContentWidthPx + finalPadHPx * 2 + islandBufferPx).coerceIn(minIslandW, expandedW)
                        } else {
                            expandedW
                        }
                        val currentW = (expandedW + (targetIslandW - expandedW) * dissolveProgress)
                            .roundToInt()
                            .coerceIn(0, maxW)
                        val currentH = capsuleHeight.roundToPx().coerceAtLeast(0)
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = currentW,
                                maxWidth = currentW,
                                minHeight = currentH,
                                maxHeight = currentH,
                            ),
                        )
                        // Interpolate X against the final island target so the pill center glides
                        // strictly linearly from expandedCenter to screenCenter (no p^2 dip/snap).
                        val targetCenteredX = (maxW - targetIslandW) * 0.5f
                        val currentX = (targetCenteredX * dissolveProgress).roundToInt()
                        val fixedSlotH = SereneTokens.AddressCapsuleHeight.roundToPx()
                        layout(maxW, fixedSlotH) {
                            placeable.placeRelative(currentX, 0)
                        }
                    }
                    .graphicsLayer {
                        val collapseShiftY = -4.dp.toPx() * dissolveProgress
                        if (reducedMotion) {
                            translationY = collapseShiftY
                            return@graphicsLayer
                        }
                        val activeX = if (isDragging) livePullX else dragOffsetX.value
                        val activeY = if (isDragging) livePullY else dragOffsetY.value
                        translationX = activeX
                        translationY = activeY + collapseShiftY
                        val normX = (activeX / maxPullXPx).coerceIn(-1f, 1f)
                        val normY = (activeY / maxPullYPx).coerceIn(-1f, 1f)
                        val pullX = abs(normX)
                        val pullY = abs(normY)
                        // Anchor pivot slightly opposite the pull edge so the glass feels pinned and stretched
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                            pivotFractionX = (0.5f - normX * 0.22f).coerceIn(0.25f, 0.75f),
                            pivotFractionY = (0.5f - normY * 0.22f).coerceIn(0.25f, 0.75f),
                        )
                        scaleX = 1f + pullX * 0.085f - pullY * 0.03f + (if (isDragging) 0.015f else 0f)
                        scaleY = 1f + pullY * 0.14f - pullX * 0.05f + (if (isDragging) 0.015f else 0f)
                        rotationZ = normX * 0.45f
                    }
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = effectiveCapsuleFill,
                        rimTop = effectiveRimTop,
                        rimBottom = effectiveRimBottom,
                        rimWidth = 0.7.dp,
                        specularTopAlpha = 0.08f + 0.015f * dissolveProgress,
                    )
                    .pointerInput(Unit) {
                        var activeGlowJob: kotlinx.coroutines.Job? = null
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                            )
                            glowCenter = down.position
                            activeGlowJob?.cancel()
                            activeGlowJob = scope.launch {
                                if (motionMode == SereneMotionMode.OFF) glowAlpha.snapTo(0.28f) else glowAlpha.animateTo(0.28f, SereneMotion.TouchSpring)
                            }
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    glowCenter = change.position
                                }
                            } finally {
                                activeGlowJob?.cancel()
                                activeGlowJob = scope.launch {
                                    if (motionMode == SereneMotionMode.OFF) glowAlpha.snapTo(0f) else glowAlpha.animateTo(0f, SereneMotion.SettleSpring)
                                }
                            }
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        val g = glowAlpha.value
                        val gc = glowCenter
                        if (g > 0.005f && gc != Offset.Unspecified) {
                            val clamped = Offset(
                                x = gc.x.coerceIn(0f, size.width),
                                y = gc.y.coerceIn(0f, size.height),
                            )
                            val glowTint = if (barColors.lightStatusBarIcons) Color.Black else Color.White
                            val radius = (size.maxDimension * 0.48f).coerceAtLeast(110f)
                            val corner = androidx.compose.ui.geometry.CornerRadius(size.height * 0.49f, size.height * 0.49f)
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(glowTint.copy(alpha = g * 0.85f), Color.Transparent),
                                    center = clamped,
                                    radius = radius,
                                ),
                                cornerRadius = corner,
                            )
                        }
                        if (isLoading) {
                            val startX = size.width * (shimmerProgress - 0.38f)
                            val endX = size.width * (shimmerProgress + 0.38f)
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        barColors.ink.copy(alpha = 0.16f),
                                        Color.Transparent,
                                    ),
                                    start = Offset(startX, 0f),
                                    end = Offset(endX, size.height),
                                ),
                            )
                            val progressWidth = size.width * 0.42f
                            val leftX = (size.width + progressWidth) * shimmerProgress - progressWidth
                            val drawLeft = leftX.coerceIn(0f, size.width)
                            val drawRight = (leftX + progressWidth).coerceIn(0f, size.width)
                            if (drawRight > drawLeft) {
                                drawRect(
                                    color = if (barColors.lightStatusBarIcons) Color(0xFF007AFF) else Color(0xFF0A84FF),
                                    topLeft = Offset(drawLeft, size.height - 1.5.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(drawRight - drawLeft, 1.5.dp.toPx()),
                                )
                            }
                        }
                    }
                    .pointerInput(position, horizThresholdPx, vertThresholdPx, maxPullXPx, maxPullYPx) {
                        val axisLockSlopPx = with(density) { 8.dp.toPx() }
                        var totalDx = 0f
                        var totalDy = 0f
                        // 0 = unlocked, 1 = horizontal tab swipe, 2 = vertical tabs pull
                        var lockedAxis = 0
                        var crossedHoriz = false
                        var crossedVert = false
                        var lastEventMs = 0L
                        var smoothedVelX = 0f

                        fun releaseSpring(committed: Boolean, fast: Boolean = false) {
                            val releaseX = livePullX
                            val releaseY = livePullY
                            isDragging = false
                            livePullX = 0f
                            livePullY = 0f
                            totalDx = 0f
                            totalDy = 0f
                            lockedAxis = 0
                            crossedHoriz = false
                            crossedVert = false
                            smoothedVelX = 0f
                            lastEventMs = 0L
                            currentOnDragRelease(committed)
                            if (releaseX != 0f || dragOffsetX.value != 0f) {
                                scope.launch {
                                    dragOffsetX.snapTo(releaseX)
                                    if (motionMode == SereneMotionMode.OFF) {
                                        dragOffsetX.snapTo(0f)
                                    } else if (fast && committed) {
                                        dragOffsetX.animateTo(0f, SereneMotion.exitSpec(95))
                                    } else {
                                        dragOffsetX.animateTo(0f, SereneMotion.SettleSpring)
                                    }
                                }
                            }
                            if (releaseY != 0f || dragOffsetY.value != 0f) {
                                scope.launch {
                                    dragOffsetY.snapTo(releaseY)
                                    if (motionMode == SereneMotionMode.OFF) dragOffsetY.snapTo(0f) else dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                                }
                            }
                        }

                        detectDragGestures(
                            onDragStart = {
                                totalDx = 0f
                                totalDy = 0f
                                lockedAxis = 0
                                crossedHoriz = false
                                crossedVert = false
                                livePullX = 0f
                                livePullY = 0f
                                isDragging = true
                                scope.launch {
                                    dragOffsetX.stop()
                                    dragOffsetY.stop()
                                }
                            },
                            onDragCancel = {
                                releaseSpring(committed = false)
                            },
                            onDrag = { change, dragAmount ->
                                val nowMs = change.uptimeMillis
                                if (lastEventMs > 0L) {
                                    val dt = ((nowMs - lastEventMs) / 1000f).coerceAtLeast(0.004f)
                                    val instVx = dragAmount.x / dt
                                    smoothedVelX = smoothedVelX * 0.45f + instVx * 0.55f
                                }
                                lastEventMs = nowMs
                                totalDx += dragAmount.x
                                totalDy += dragAmount.y

                                // Lock dominant gesture axis once past slop so vertical pulls never move the page horizontally.
                                if (lockedAxis == 0 && hypot(totalDx, totalDy) >= axisLockSlopPx) {
                                    lockedAxis = if (abs(totalDx) >= abs(totalDy) * 1.15f) 1 else 2
                                }

                                // Elastic tanh rubber-band for the bar capsule itself
                                livePullX = if (lockedAxis == 2) {
                                    0f
                                } else {
                                    maxPullXPx * tanh((totalDx / falloffXPx).toDouble()).toFloat()
                                }
                                livePullY = if (lockedAxis == 1) {
                                    0f
                                } else {
                                    maxPullYPx * tanh((totalDy / falloffYPx).toDouble()).toFloat()
                                }

                                // Continuous 1:1 preview proportional to screen width (eliminates release jump)
                                val dragSpanPx = screenWidthPx.coerceAtLeast(horizThresholdPx * 2f)
                                val horizFrac = if (lockedAxis == 1) {
                                    (totalDx / dragSpanPx).coerceIn(-1f, 1f)
                                } else {
                                    0f
                                }
                                val towardCenterPx = if (position == AddressBarPosition.TOP) totalDy else -totalDy
                                val vertFrac = if (lockedAxis == 2) {
                                    (towardCenterPx / vertThresholdPx).coerceIn(0f, 1.2f)
                                } else {
                                    0f
                                }
                                currentOnDragPreview(horizFrac, vertFrac)

                                // Crisp single haptic tick when crossing either threshold (with hysteresis)
                                val horizCrossedNow = lockedAxis == 1 && abs(totalDx) >= horizThresholdPx
                                val vertCrossedNow = lockedAxis == 2 && towardCenterPx >= vertThresholdPx

                                if (horizCrossedNow && !crossedHoriz) {
                                    crossedHoriz = true
                                    view.performSereneSegmentTick()
                                } else if (crossedHoriz && abs(totalDx) < horizThresholdPx * 0.78f) {
                                    crossedHoriz = false
                                }

                                if (vertCrossedNow && !crossedVert) {
                                    crossedVert = true
                                    view.performSereneSegmentTick()
                                } else if (crossedVert && towardCenterPx < vertThresholdPx * 0.78f) {
                                    crossedVert = false
                                }

                                change.consume()
                            },
                            onDragEnd = {
                                val finalDx = totalDx
                                val finalDy = totalDy
                                val finalAxis = lockedAxis
                                val vx = smoothedVelX
                                val towardCenterPx = if (position == AddressBarPosition.TOP) finalDy else -finalDy
                                val isFastFlick = finalAxis == 1 && abs(vx) >= 720f * density.density
                                val commitHoriz = finalAxis == 1 && (abs(finalDx) >= horizThresholdPx || (isFastFlick && abs(finalDx) >= 18f * density.density))
                                val commitVert = finalAxis == 2 && (towardCenterPx >= vertThresholdPx || abs(finalDy) >= vertThresholdPx * 1.25f)
                                releaseSpring(committed = commitHoriz || commitVert, fast = isFastFlick)
                                when {
                                    commitHoriz -> currentOnSwipeTab(if ((if (isFastFlick) vx else finalDx) < 0f) 1 else -1, isFastFlick)
                                    commitVert -> currentOnSwipeToTabs()
                                }
                            },
                        )
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBarClick,
                        onLongClick = {
                            view.performSereneSegmentTick()
                            onBarLongClick()
                        },
                    )
                    .padding(horizontal = capsulePadH),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (isNewTab) {
                        Icon(
                            imageVector = if (isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Search,
                            contentDescription = null,
                            tint = barColors.secondaryInk,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .width(23.dp * lockWidthProgress)
                                .height(25.dp)
                                .clipToBounds()
                                .graphicsLayer {
                                    alpha = lockAlpha
                                    val s = 0.86f + 0.14f * lockAlpha
                                    scaleX = s
                                    scaleY = s
                                }
                                .clickable(
                                    enabled = lockAlpha > 0.15f,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        view.performSereneSegmentTick()
                                        onLockClick()
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedSecurityLockIcon(
                                isSecure = isSecure,
                                tint = barColors.secondaryInk,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(if (isNewTab) 8.dp else (6.dp * lockWidthProgress)))
                    val displayText = if (isNewTab) stringResource(R.string.search_or_url) else domain.lowercase()
                    AnimatedContent(
                        targetState = displayText,
                        modifier = Modifier.onSizeChanged { size ->
                            if (size.width > 0) islandContentWidthPx = size.width
                        },
                        transitionSpec = {
                            when (motionMode) {
                                SereneMotionMode.OFF -> fadeIn(snap()) togetherWith fadeOut(snap())
                                SereneMotionMode.REDUCED -> fadeIn(SereneMotion.modeAwareFade(motionMode)) togetherWith
                                    fadeOut(SereneMotion.modeAwareFade(motionMode))
                                SereneMotionMode.FULL -> {
                                    val slidePx = with(density) { 4.dp.roundToPx() }
                                    (fadeIn(SereneMotion.modeAwareFade(motionMode, 190)) +
                                        slideInVertically(SereneMotion.SearchOpenOffsetSpring) { slidePx })
                                        .togetherWith(
                                            fadeOut(SereneMotion.modeAwareFade(motionMode, 130)) +
                                                slideOutVertically(SereneMotion.SearchCloseOffsetSpring) { -slidePx },
                                        )
                                }
                            }
                        },
                        label = "addressDomainTransition",
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isNewTab) {
                                barColors.secondaryInk
                            } else {
                                barColors.ink.copy(alpha = 0.86f + 0.14f * chromeAlpha)
                            },
                            modifier = Modifier.graphicsLayer {
                                if (!isNewTab) {
                                    val s = 1f - 0.12f * dissolveProgress
                                    scaleX = s
                                    scaleY = s
                                }
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // `⋯` button: dissolve and scale down gently in place so it never clips off the right edge
            val menuFade = (1f - dissolveProgress * 2.4f).coerceIn(0f, 1f)
            val menuEase = menuFade * menuFade * (3f - 2f * menuFade)
            val menuIconAlpha = (1f - dissolveProgress * 2.8f).coerceIn(0f, 1f)
            if (menuFade > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(SereneTokens.MenuCircleSize)
                        .graphicsLayer {
                            alpha = menuFade
                            val s = 0.78f + 0.22f * menuEase
                            scaleX = s
                            scaleY = s
                        }
                        .onGloballyPositioned { coords ->
                            onMenuAnchorPositioned(coords.boundsInRoot())
                        }
                        .sereneTactileCapsule(
                            shape = SereneShapes.Capsule,
                            pressScale = 1.12f,
                            maxDragDp = 4.5f,
                            glowColor = if (barColors.lightStatusBarIcons) Color.Black else Color.White,
                            glowAlpha = 0.24f,
                            consumeDrag = true,
                        )
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = barColors.capsuleFill,
                            rimTop = barColors.capsuleRimTop,
                            rimBottom = barColors.capsuleRimBottom,
                            rimWidth = 0.7.dp,
                            specularTopAlpha = 0.06f,
                        )
                        .clickable(
                            enabled = menuFade > 0.15f,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onMenuClick()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SerenadeIcons.MoreDots,
                        contentDescription = "menu",
                        tint = barColors.ink.copy(alpha = menuIconAlpha),
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                val s = 0.7f + 0.3f * menuIconAlpha
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }
        }
    }
    }
}
