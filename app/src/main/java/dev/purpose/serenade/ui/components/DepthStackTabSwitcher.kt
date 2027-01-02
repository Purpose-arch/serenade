package dev.purpose.serenade.ui.components

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.DockSpring
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import dev.purpose.serenade.engine.BrowserTab
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.Locale

/**
 * Tab Switcher D: 3D Scrollable Depth Stack.
 * - Continuous spring-driven `scrollPos` via `DockSpring` (read inside `graphicsLayer`).
 * - Smooth spring snap-back on cancelled horizontal swipe-to-close.
 * - Auto-clamps focal index whenever tabs are closed.
 * - BackHandler & tap-outside dismiss.
 */
@Composable
fun DepthStackTabSwitcher(
    tabs: List<BrowserTab>,
    allTabs: List<BrowserTab> = tabs,
    activeTabId: String,
    closedCount: Int,
    thumbnailProvider: (String) -> Bitmap?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onOpenArchive: () -> Unit,
    isPrivateMode: Boolean = false,
    onTogglePrivate: () -> Unit,
    onCloseAllPrivate: () -> Unit = {},
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val widthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }.coerceAtLeast(1f)

    val initialIdx = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val scrollSpring = remember { DockSpring(initialIdx.toFloat()) }
    val dragOffsetAnim = remember { Animatable(0f) }
    var isDraggingCardLive by remember { mutableStateOf(false) }
    val dragLiveOffsetX = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var lastHapticIdx by remember { mutableIntStateOf(initialIdx) }
    var draggingCardId by remember { mutableStateOf<String?>(null) }
    val latestTabs by androidx.compose.runtime.rememberUpdatedState(tabs)
    var previousTabIds by remember { mutableStateOf(allTabs.map { it.id }.toSet()) }
    var closedTabIds by remember { mutableStateOf(emptySet<String>()) }
    var restoredTabId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(allTabs) {
        val currentIds = allTabs.map { it.id }.toSet()
        val removed = previousTabIds - currentIds
        val added = currentIds - previousTabIds
        if (removed.isNotEmpty()) {
            closedTabIds = closedTabIds + removed
        }
        val restored = added.firstOrNull { it in closedTabIds }
        if (restored != null) {
            restoredTabId = restored
            closedTabIds = closedTabIds - restored
            val restoredIdx = latestTabs.indexOfFirst { it.id == restored }
            if (restoredIdx >= 0) {
                scrollSpring.springTo(restoredIdx.toFloat(), SereneDockPhysics.StackSnapSpring)
            }
        }
        previousTabIds = currentIds
    }

    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val privateProgress by animateFloatAsState(
        targetValue = if (isPrivateMode) 1f else 0f,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> snap()
            motionMode == SereneMotionMode.REDUCED -> SereneMotion.modeAwareFade(motionMode, 160)
            else -> SereneMotion.SpaceTransitionSpring
        },
        label = "privateSpaceProgress",
    )
    val predictiveBackProgress = remember { Animatable(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(0) }

    PredictiveBackHandler(enabled = true) { progressFlow ->
        predictiveBackProgress.stop()
        try {
            progressFlow.collect { event: BackEventCompat ->
                predictiveBackEdge = event.swipeEdge
                val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                predictiveBackProgress.snapTo(p)
            }
            onDismiss()
        } catch (_: kotlinx.coroutines.CancellationException) {
            predictiveBackProgress.animateTo(0f, SereneMotion.SettleSpring)
        }
    }

    LaunchedEffect(isPrivateMode) {
        val nextIdx = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        scrollSpring.jumpTo(nextIdx.toFloat())
        lastHapticIdx = nextIdx
        draggingCardId = null
        dragOffsetAnim.snapTo(0f)
    }

    LaunchedEffect(tabs.size) {
        val maxIdx = (tabs.size - 1).coerceAtLeast(0).toFloat()
        if (scrollSpring.target > maxIdx || scrollSpring.value > maxIdx) {
            scrollSpring.springTo(maxIdx, SereneDockPhysics.StackSnapSpring)
        }
    }

    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { scrollSpring.isRunning }.collect { running ->
            if (!running) return@collect
            var lastNanos = withFrameNanos { it }
            while (scrollSpring.isRunning) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now
                scrollSpring.step(dt)
                val rounded = scrollSpring.value.roundToInt().coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                if (rounded != lastHapticIdx) {
                    lastHapticIdx = rounded
                    view.performSereneSegmentTick()
                }
            }
        }
    }

    val normalBackdropBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF1F1F26), Color(0xFF14141A), Color(0xFF1A1822)),
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFFE6E8EE), Color(0xFFDCDEE6), Color(0xFFE3E5EC)),
            )
        }
    }
    val privateBackdropBrush = remember {
        Brush.verticalGradient(
            listOf(Color(0xFF141322), Color(0xFF0B0B11), Color(0xFF171428)),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                if (p > 0.001f && !reducedMotion) {
                    val s = 1f - 0.06f * p
                    scaleX = s
                    scaleY = s
                    val dir = if (predictiveBackEdge == 1) -1f else 1f
                    translationX = dir * p * widthPx * 0.08f
                    alpha = (1f - p * 0.22f).coerceIn(0f, 1f)
                    shape = androidx.compose.foundation.shape.RoundedCornerShape((p * 24f).dp)
                    clip = true
                } else {
                    clip = false
                }
            }
            .background(normalBackdropBrush)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .pointerInput(Unit) {
                var lockHorizontal: Boolean? = null
                var activeDragTabId: String? = null
                var accX = 0f
                var lastMs = 0L
                var velX = 0f
                var velY = 0f
                val dragSlopPx = 4f * density
                detectDragGestures(
                    onDragStart = {
                        lockHorizontal = null
                        accX = 0f
                        lastMs = 0L
                        velX = 0f
                        velY = 0f
                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                            dragOffsetAnim.stop()
                        }
                        val currentTabs = latestTabs
                        val idx = scrollSpring.value.roundToInt().coerceIn(0, (currentTabs.size - 1).coerceAtLeast(0))
                        activeDragTabId = currentTabs.getOrNull(idx)?.id
                    },
                    onDrag = { change, drag ->
                        val nowMs = change.uptimeMillis
                        if (lastMs > 0L) {
                            val dt = ((nowMs - lastMs) / 1000f).coerceAtLeast(0.004f)
                            velX = velX * 0.45f + (drag.x / dt) * 0.55f
                            velY = velY * 0.45f + (drag.y / dt) * 0.55f
                        }
                        lastMs = nowMs
                        if (lockHorizontal == null && (abs(drag.x) > dragSlopPx || abs(drag.y) > dragSlopPx)) {
                            lockHorizontal = abs(drag.x) > abs(drag.y) * 1.15f
                        }
                        if (lockHorizontal == true && activeDragTabId != null) {
                            accX += drag.x
                            draggingCardId = activeDragTabId
                            val dampedX = if (abs(accX) > widthPx * 0.26f) {
                                val sign = if (accX >= 0f) 1f else -1f
                                val baseEdge = widthPx * 0.26f
                                sign * (baseEdge + SereneDockPhysics.rubberBand(abs(accX) - baseEdge, widthPx * 0.55f))
                            } else {
                                accX
                            }
                            dragLiveOffsetX.floatValue = dampedX
                            isDraggingCardLive = true
                            change.consume()
                        } else if (lockHorizontal == false) {
                            val maxIdx = (latestTabs.size - 1).coerceAtLeast(0).toFloat()
                            val next = (scrollSpring.value - drag.y / (220f * density))
                                .coerceIn(-0.28f, maxIdx + 0.28f)
                            // Direct 1:1 tracking while dragging eliminates spring micro-jitter
                            scrollSpring.jumpTo(next)
                            change.consume()
                        }
                    },
                    onDragEnd = {
                        val dragId = activeDragTabId
                        if (lockHorizontal == true && dragId != null) {
                            val fastDismiss = abs(velX) > 780f * density && abs(accX) > widthPx * 0.08f
                            if (abs(accX) > widthPx * 0.26f || fastDismiss) {
                                view.performSereneSegmentTick()
                                val dir = if ((if (fastDismiss) velX else accX) >= 0f) 1f else -1f
                                val targetX = dir * widthPx * 1.25f
                                val currentX = if (isDraggingCardLive) dragLiveOffsetX.floatValue else dragOffsetAnim.value
                                isDraggingCardLive = false
                                scope.launch {
                                    dragOffsetAnim.snapTo(currentX)
                                    dragOffsetAnim.animateTo(
                                        targetValue = targetX,
                                        animationSpec = SereneMotion.SettleSpring,
                                        initialVelocity = velX,
                                    )
                                    onCloseTab(dragId)
                                    withFrameNanos { }
                                    if (draggingCardId == dragId) {
                                        draggingCardId = null
                                        dragOffsetAnim.snapTo(0f)
                                    }
                                }
                            } else {
                                val currentX = if (isDraggingCardLive) dragLiveOffsetX.floatValue else dragOffsetAnim.value
                                isDraggingCardLive = false
                                scope.launch {
                                    dragOffsetAnim.snapTo(currentX)
                                    dragOffsetAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = SereneMotion.CardSwipeBack,
                                    )
                                    if (draggingCardId == dragId) draggingCardId = null
                                }
                            }
                        } else {
                            val maxIdx = (latestTabs.size - 1).coerceAtLeast(0)
                            val velTabsPerSec = -velY / (220f * density)
                            val targetIdx = when {
                                abs(velTabsPerSec) < 1.2f -> scrollSpring.value.roundToInt()
                                abs(velTabsPerSec) < 3.5f -> {
                                    val step = if (velTabsPerSec > 0f) 1 else -1
                                    scrollSpring.value.roundToInt() + step
                                }
                                else -> {
                                    val delta = (velTabsPerSec * 0.24f).roundToInt().coerceIn(-12, 12)
                                    (scrollSpring.value + delta).roundToInt()
                                }
                            }.coerceIn(0, maxIdx)
                            scrollSpring.springTo(targetIdx.toFloat(), SereneDockPhysics.StackSnapSpring)
                        }
                        lockHorizontal = null
                    },
                    onDragCancel = {
                        val currentX = if (isDraggingCardLive) dragLiveOffsetX.floatValue else dragOffsetAnim.value
                        isDraggingCardLive = false
                        scope.launch {
                            dragOffsetAnim.snapTo(currentX)
                            dragOffsetAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = SereneMotion.CardSwipeBack,
                            )
                            draggingCardId = null
                        }
                        lockHorizontal = null
                    },
                )
            },
    ) {
        // GPU-only crossfading backdrop for Private space (zero recomposition)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = privateProgress.coerceIn(0f, 1f) }
                .background(privateBackdropBrush),
        )

        // Card stack with smooth directional space transition
        AnimatedContent(
            targetState = isPrivateMode,
            transitionSpec = {
                if (motionMode == SereneMotionMode.OFF) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else if (motionMode == SereneMotionMode.REDUCED) {
                    fadeIn(SereneMotion.modeAwareFade(motionMode, 160)) togetherWith
                        fadeOut(SereneMotion.modeAwareFade(motionMode, 130))
                } else {
                    val toPrivate = targetState
                    (fadeIn(SereneMotion.modeAwareFade(motionMode, 240)) +
                        scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.SpaceTransitionSpring) +
                        slideInHorizontally(
                            animationSpec = tween(dev.purpose.serenade.design.theme.SereneMotionState.scaledDurationMs(280), easing = SereneMotion.EaseOutCubic),
                            initialOffsetX = { w -> if (toPrivate) (w * 0.14f).toInt() else -(w * 0.14f).toInt() },
                        )) togetherWith
                        (fadeOut(SereneMotion.modeAwareFade(motionMode, 180)) +
                            scaleOut(targetScale = 0.96f, animationSpec = SereneMotion.SettleSpring) +
                            slideOutHorizontally(
                                animationSpec = tween(dev.purpose.serenade.design.theme.SereneMotionState.scaledDurationMs(220), easing = SereneMotion.EaseInCubic),
                                targetOffsetX = { w -> if (toPrivate) -(w * 0.10f).toInt() else (w * 0.10f).toInt() },
                            ))
                }
            },
            label = "tabSpaceTransition",
        ) { targetPrivate ->
            val spaceList = allTabs.filter { it.isPrivate == targetPrivate }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 48.dp, bottom = 104.dp, start = 22.dp, end = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                spaceList.forEachIndexed { index, tab ->
                key(tab.id) {
                    val thumb = remember(tab.id, tab.url) { thumbnailProvider(tab.id) }
                    val cardInteraction = remember(tab.id) { MutableInteractionSource() }
                    val isRestored = restoredTabId == tab.id
                    val cardReveal = remember(tab.id) { Animatable(if (reducedMotion) 1f else 0f) }
                    val restoreSlideX = remember(tab.id) { Animatable(if (isRestored && !reducedMotion) -widthPx * 0.85f else 0f) }
                    LaunchedEffect(tab.id, reducedMotion, isRestored) {
                        if (reducedMotion) {
                            cardReveal.snapTo(1f)
                            restoreSlideX.snapTo(0f)
                            return@LaunchedEffect
                        }
                        if (isRestored) {
                            launch {
                                restoreSlideX.animateTo(0f, SereneMotion.SpatialSpring)
                            }
                        } else {
                            val reverseIdx = ((spaceList.size - 1) - index).coerceIn(0, 4)
                            if (reverseIdx > 0) {
                                kotlinx.coroutines.delay(reverseIdx * 18L)
                            }
                        }
                        cardReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = SereneMotion.SpatialSpring,
                        )
                        if (isRestored) {
                            restoredTabId = null
                        }
                    }
                    val isInteractive by remember(index, spaceList.size) {
                        derivedStateOf {
                            val d = scrollSpring.value - index
                            if (d >= 0f) d <= 4.2f else (-d) <= 3.2f
                        }
                    }
                    val cardPressed by cardInteraction.collectIsPressedAsState()
                    val cardPressScale by animateFloatAsState(
                        targetValue = if (cardPressed && isInteractive && motionMode == SereneMotionMode.FULL) 0.975f else 1f,
                        animationSpec = when {
                            motionMode == SereneMotionMode.OFF -> snap()
                            cardPressed -> SereneMotion.TouchSpring
                            else -> SereneMotion.SettleSpring
                        },
                        label = "tabCardPressScale",
                    )
                    val isDraggingThis = draggingCardId == tab.id

                    Box(
                        modifier = Modifier
                            // `-(scrollSpring.value - index) == index - scrollSpring.value` is strictly
                            // monotonic with `index`, so static `index.toFloat()` yields identical z-order
                            // without triggering per-frame layout/z-sort updates during stack scroll.
                            .zIndex(index.toFloat())
                            .fillMaxWidth()
                            .height(330.dp)
                            .graphicsLayer {
                                val d = scrollSpring.value - index
                                val rv = cardReveal.value
                                val dealOffsetY = (1f - rv) * 44f * density
                                if (!isDraggingThis && abs(restoreSlideX.value) > 0.5f) {
                                    translationX = restoreSlideX.value
                                    rotationZ = (restoreSlideX.value * 0.018f).coerceIn(-6f, 6f)
                                }
                                // Center pivot gives balanced 3D trapezoid foreshortening.
                                // Focal card (d == 0) is perfectly flat straight-on (0°).
                                // Cards behind/above (d > 0) recede up the archive rack with monotonic
                                // perspective scale and +rotationX tilt; cards ahead/below (d < 0)
                                // stay visibly fanned out peeking beneath the focal card.
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                cameraDistance = 10f * density
                                val focal = 4.5f
                                val depthStep = 0.55f
                                if (d >= 0f) {
                                    val zDepth = d * depthStep
                                    val perspScale = focal / (focal + zDepth)
                                    val s = perspScale * (0.96f + 0.04f * rv) * cardPressScale
                                    scaleX = s
                                    scaleY = s
                                    val risePx = (d * 86f * density) * (focal / (focal + d * 0.22f))
                                    translationY = -risePx + dealOffsetY
                                    rotationX = 38f * (d / (d + 0.75f))
                                    alpha = if (d > 3.5f) (1f - (d - 3.5f) * 0.55f).coerceIn(0f, 1f) else 1f
                                } else {
                                    val a = -d
                                    val s = (0.96f + 0.04f * rv) * cardPressScale
                                    scaleX = s
                                    scaleY = s
                                    val stepDp = if (a <= 1f) {
                                        a * 268f
                                    } else {
                                        268f + (a - 1f) * 64f * (4.0f / (4.0f + (a - 1f) * 0.55f))
                                    }
                                    translationY = stepDp * density + dealOffsetY
                                    rotationX = -18f * (a / (a + 0.65f))
                                    alpha = if (a > 2.6f) (1f - (a - 2.6f) * 0.85f).coerceIn(0f, 1f) else 1f
                                }

                                if (isDraggingThis) {
                                    val ox = if (isDraggingCardLive) dragLiveOffsetX.floatValue else dragOffsetAnim.value
                                    val progress = (abs(ox) / (widthPx * 1.15f)).coerceIn(0f, 1f)
                                    translationX = ox
                                    scaleX *= (1f - progress * 0.14f)
                                    scaleY *= (1f - progress * 0.14f)
                                    rotationZ = (ox * 0.028f).coerceIn(-10f, 10f)
                                    rotationY = (ox * 0.042f).coerceIn(-16f, 16f)
                                    alpha *= (1f - progress * 1.15f).coerceIn(0f, 1f)
                                }
                                compositingStrategy = CompositingStrategy.Auto
                                shape = SereneShapes.Outer
                                clip = true
                            }
                            .background(
                                when {
                                    tab.isPrivate -> Color(0xFF141416)
                                    palette.isDark -> Color(0xFF1C1C1E)
                                    else -> Color(0xFFFFFFFF)
                                },
                            )
                            .drawWithContent {
                                drawContent()
                                val d = scrollSpring.value - index
                                val maxDim = if (palette.isDark || tab.isPrivate) 0.52f else 0.18f
                                val dimScale = if (palette.isDark || tab.isPrivate) 0.14f else 0.055f
                                val dimAlpha = if (d > 0f) (d * dimScale).coerceIn(0f, maxDim) else 0f
                                if (dimAlpha > 0.005f) {
                                    drawRect(color = Color.Black.copy(alpha = dimAlpha))
                                }
                            }
                            .then(
                                if (tab.isPrivate) {
                                    Modifier.border(0.75.dp, Color.White.copy(alpha = 0.28f), SereneShapes.Outer)
                                } else {
                                    Modifier.border(
                                        0.5.dp,
                                        if (palette.isDark) Color(0xFF38383A) else Color.Black.copy(alpha = 0.08f),
                                        SereneShapes.Outer,
                                    )
                                },
                            )
                            .clickable(
                                interactionSource = cardInteraction,
                                indication = null,
                                enabled = isInteractive,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    onSelectTab(tab.id)
                                },
                            ),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Clean borderless card header without lock icon or divider line (swipe closes tabs)
                            val cardHeaderColor = when {
                                tab.isPrivate -> Color(0xFF141416)
                                palette.isDark -> Color(0xFF1C1C1E)
                                else -> Color(0xFFFFFFFF)
                            }
                            val cardHeaderInk = if (palette.isDark || tab.isPrivate) Color(0xFFEBEBF5) else Color(0xFF0F172A)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .background(cardHeaderColor)
                                    .padding(horizontal = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (tab.isPrivate) {
                                    Icon(
                                        imageVector = SerenadeIcons.PrivateTab,
                                        contentDescription = null,
                                        tint = cardHeaderInk.copy(alpha = 0.62f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                }
                                Text(
                                    text = (tab.title.ifBlank { tab.displayDomain.ifBlank { "new tab" } }).lowercase(Locale.ROOT),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cardHeaderInk.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (tab.isAudioPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.16f, maxDragDp = 4f)
                                            .clickable {
                                                view.performSereneSegmentTick()
                                                onToggleMute(tab.id)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (tab.isAudioMuted) SerenadeIcons.VolumeOff else SerenadeIcons.VolumeOn,
                                            contentDescription = "mute",
                                            tint = cardHeaderInk,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            // Preview area (clean empty surface for New Tab — no "serenade" text)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        when {
                                            tab.isNewTab -> palette.background
                                            palette.isDark || tab.isPrivate -> Color(0xFF202026)
                                            else -> Color(0xFFF2F2F7)
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (thumb != null) {
                                    val thumbBitmap = remember(thumb) { thumb.asImageBitmap() }
                                    Image(
                                        bitmap = thumbBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        // Subtle Incognito Space header badge with smooth entrance/exit
        AnimatedVisibility(
            visible = isPrivateMode,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp),
            enter = if (reducedMotion) {
                fadeIn(SereneMotion.modeAwareFade(motionMode, 160))
            } else {
                fadeIn(tween(220, easing = SereneMotion.EaseOutCubic)) +
                    scaleIn(initialScale = 0.90f, animationSpec = SereneMotion.MorphSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.SpatialOffsetSpring,
                        initialOffsetY = { -it / 2 },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(SereneMotion.modeAwareFade(motionMode, 120))
            } else {
                fadeOut(tween(150, easing = SereneMotion.EaseInCubic)) +
                    scaleOut(targetScale = 0.92f, animationSpec = SereneMotion.SettleSpring) +
                    slideOutVertically(
                        animationSpec = SereneMotion.SettleOffsetSpring,
                        targetOffsetY = { -it / 2 },
                    )
            },
        ) {
            Row(
                modifier = Modifier
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = Color(0xFF232136).copy(alpha = 0.92f),
                        rimTop = Color(0xFFB4A7FF).copy(alpha = 0.35f),
                        rimBottom = Color.White.copy(alpha = 0.08f),
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = SerenadeIcons.PrivateTab,
                    contentDescription = null,
                    tint = Color(0xFFD5CCFF),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "private · ${tabs.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
                if (tabs.isNotEmpty()) {
                    Text(
                        text = "close all",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFB4A7FF),
                        modifier = Modifier
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.06f,
                                maxDragDp = 4f,
                            )
                            .clip(SereneShapes.Capsule)
                            .clickable {
                                view.performSereneSegmentTick()
                                onCloseAllPrivate()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Bottom dock: [Archive + count] ... [Private toggle] [+ button]
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Archive button — ONLY entry point for closed tabs
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.9f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                    )
                    .clickable(onClick = {
                        view.performSereneSegmentTick()
                        onOpenArchive()
                    })
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = SerenadeIcons.Archive,
                    contentDescription = stringResource(R.string.archive),
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = closedCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Private tab toggle with smooth color & icon crossfade
                val privateBtnFill by animateColorAsState(
                    targetValue = if (isPrivateMode) Color(0xFF7B6CE8) else palette.surfaceElevated.copy(alpha = 0.9f),
                    animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                    label = "privateBtnFill",
                )
                val privateBtnRimTop by animateColorAsState(
                    targetValue = if (isPrivateMode) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.25f),
                    animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                    label = "privateBtnRimTop",
                )
                val privateBtnTint by animateColorAsState(
                    targetValue = if (isPrivateMode) Color.White else palette.textPrimary,
                    animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                    label = "privateBtnTint",
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.06f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = privateBtnFill,
                            rimTop = privateBtnRimTop,
                            rimBottom = Color.White.copy(alpha = 0.08f),
                        )
                        .clickable(onClick = {
                            view.performSereneSegmentTick()
                            onTogglePrivate()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(
                        targetState = isPrivateMode,
                        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else tween(180, easing = SereneMotion.EaseOutCubic),
                        label = "privateBtnIcon",
                    ) { privateActive ->
                        Icon(
                            imageVector = if (privateActive) SerenadeIcons.PrivateTabOff else SerenadeIcons.PrivateTab,
                            contentDescription = stringResource(R.string.private_tab),
                            tint = privateBtnTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Icon-only circular `+` button with playful spin pop on tap
                val plusSpin = remember { Animatable(0f) }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.09f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.accent,
                            rimTop = Color.White.copy(alpha = 0.45f),
                            rimBottom = Color.Black.copy(alpha = 0.1f),
                        )
                        .clickable(onClick = {
                            view.performSereneSegmentTick()
                            scope.launch {
                                plusSpin.snapTo(0f)
                                plusSpin.animateTo(90f, SereneMotion.TouchSpring)
                            }
                            onNewTab()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SerenadeIcons.Plus,
                        contentDescription = "new tab",
                        tint = if (dev.purpose.serenade.design.components.AdaptiveColorUtils.isLightSurface(palette.accent)) Color.Black else Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = plusSpin.value },
                    )
                }
            }
        }
    }
}
