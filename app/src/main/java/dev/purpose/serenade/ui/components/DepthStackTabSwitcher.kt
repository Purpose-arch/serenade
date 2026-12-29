package dev.purpose.serenade.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import dev.purpose.serenade.engine.BrowserTab
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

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
    activeTabId: String,
    closedCount: Int,
    thumbnailProvider: (String) -> Bitmap?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onToggleMute: (String) -> Unit,
    onOpenArchive: () -> Unit,
    onTogglePrivate: () -> Unit,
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
    var lastHapticIdx by remember { mutableIntStateOf(initialIdx) }
    var draggingCardId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        onDismiss()
    }

    LaunchedEffect(tabs.size) {
        val maxIdx = (tabs.size - 1).coerceAtLeast(0).toFloat()
        if (scrollSpring.target > maxIdx || scrollSpring.value > maxIdx) {
            scrollSpring.springTo(maxIdx, SereneDockPhysics.StackSnapSpring)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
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
    }

    val backdropBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF1F1F26), Color(0xFF14141A), Color(0xFF1A1822)),
            )
        } else {
            Brush.verticalGradient(
                listOf(Color(0xFF2D2D36), Color(0xFF1E1E25), Color(0xFF262430)),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .pointerInput(tabs.size) {
                var lockHorizontal: Boolean? = null
                var activeDragTabId: String? = null
                var accX = 0f
                val dragSlopPx = 4f * density
                detectDragGestures(
                    onDragStart = {
                        lockHorizontal = null
                        accX = 0f
                        val idx = scrollSpring.value.roundToInt().coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                        activeDragTabId = tabs.getOrNull(idx)?.id
                    },
                    onDrag = { change, drag ->
                        if (lockHorizontal == null && (abs(drag.x) > dragSlopPx || abs(drag.y) > dragSlopPx)) {
                            lockHorizontal = abs(drag.x) > abs(drag.y) * 1.15f
                        }
                        if (lockHorizontal == true && activeDragTabId != null) {
                            accX += drag.x
                            draggingCardId = activeDragTabId
                            scope.launch { dragOffsetAnim.snapTo(accX) }
                            change.consume()
                        } else if (lockHorizontal == false) {
                            val maxIdx = (tabs.size - 1).coerceAtLeast(0).toFloat()
                            val next = (scrollSpring.target - drag.y / (210f * density))
                                .coerceIn(-0.35f, maxIdx + 0.35f)
                            scrollSpring.springTo(next, SereneDockPhysics.StackScrollSpring)
                            change.consume()
                        }
                    },
                    onDragEnd = {
                        val dragId = activeDragTabId
                        if (lockHorizontal == true && dragId != null) {
                            if (abs(accX) > widthPx * 0.28f) {
                                view.performSereneSegmentTick()
                                val targetX = if (accX >= 0f) widthPx * 1.15f else -widthPx * 1.15f
                                scope.launch {
                                    dragOffsetAnim.animateTo(
                                        targetValue = targetX,
                                        animationSpec = tween(180, easing = SereneMotion.EaseOutCubic),
                                    )
                                    onCloseTab(dragId)
                                    draggingCardId = null
                                    dragOffsetAnim.snapTo(0f)
                                }
                            } else {
                                scope.launch {
                                    dragOffsetAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = SereneMotion.CardSwipeBack,
                                    )
                                    draggingCardId = null
                                }
                            }
                        } else {
                            val maxIdx = (tabs.size - 1).coerceAtLeast(0)
                            val snap = scrollSpring.target.roundToInt().coerceIn(0, maxIdx).toFloat()
                            scrollSpring.springTo(snap, SereneDockPhysics.StackSnapSpring)
                        }
                        lockHorizontal = null
                    },
                    onDragCancel = {
                        scope.launch {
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
        // Card stack
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 48.dp, bottom = 104.dp, start = 22.dp, end = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            val reducedMotion = rememberPrefersReducedMotion()
            tabs.forEachIndexed { index, tab ->
                key(tab.id) {
                    val thumb = remember(tab.id) { thumbnailProvider(tab.id) }
                    val cardInteraction = remember(tab.id) { MutableInteractionSource() }
                    val cardReveal = remember(tab.id) { Animatable(if (reducedMotion) 1f else 0f) }
                    LaunchedEffect(tab.id, reducedMotion) {
                        if (reducedMotion) {
                            cardReveal.snapTo(1f)
                            return@LaunchedEffect
                        }
                        val reverseIdx = ((tabs.size - 1) - index).coerceIn(0, 4)
                        if (reverseIdx > 0) {
                            kotlinx.coroutines.delay(reverseIdx * 18L)
                        }
                        cardReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
                        )
                    }
                    val isInteractive by remember(index, tabs.size) {
                        derivedStateOf {
                            val d = scrollSpring.value - index
                            if (d >= 0f) d <= 4.2f else (-d) <= 1.2f
                        }
                    }
                    val cardZ by remember(index) {
                        derivedStateOf {
                            val d = scrollSpring.value - index
                            when {
                                d > 5.0f || d < -1.5f -> -100f
                                d >= 0f -> -d
                                else -> 10f - (-d)
                            }
                        }
                    }
                    val isDraggingThis = draggingCardId == tab.id

                    Box(
                        modifier = Modifier
                            .zIndex(cardZ)
                            .fillMaxWidth()
                            .height(380.dp)
                            .graphicsLayer {
                                val d = scrollSpring.value - index
                                val rv = cardReveal.value
                                val dealOffsetY = (1f - rv) * 42f * density
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                cameraDistance = 16f * density
                                val isFrontExit = d < -0.55f
                                if (d >= 0f) {
                                    translationY = -d.pow(0.84f) * 62f * density + dealOffsetY
                                    val s = (1f - d * 0.052f).coerceAtLeast(0.76f) * (0.96f + 0.04f * rv)
                                    scaleX = s
                                    scaleY = s
                                    rotationX = (-(d * 4.5f)).coerceIn(-12f, 0f)
                                    // Keep stacked cards solid — depth uses a dim scrim overlay so headers
                                    // and previews never bleed through each other or flicker.
                                    alpha = if (d > 4.2f) (1f - (d - 4.2f) * 1.4f).coerceIn(0f, 1f) else 1f
                                } else {
                                    val a = -d
                                    translationY = a * 238f * density + dealOffsetY
                                    val s = (1f + a * 0.02f).coerceAtMost(1.03f) * (0.96f + 0.04f * rv)
                                    scaleX = s
                                    scaleY = s
                                    rotationX = (-(a * 5.2f)).coerceIn(-12f, 0f)
                                    alpha = (1f - ((a - 0.55f) * 1.4f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                                }

                                if (isDraggingThis) {
                                    val ox = dragOffsetAnim.value
                                    translationX = ox
                                    rotationZ = (ox * 0.026f).coerceIn(-7.5f, 7.5f)
                                    alpha *= (1f - (abs(ox) / (widthPx * 0.92f))).coerceIn(0f, 1f)
                                }
                                compositingStrategy = if (isDraggingThis || isFrontExit || d > 4.2f) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                                shape = SereneShapes.Outer
                                clip = true
                            }
                            .background(if (tab.isPrivate) Color(0xFF141416) else Color(0xFF1C1C1E))
                            .drawWithContent {
                                drawContent()
                                val d = scrollSpring.value - index
                                val dimAlpha = if (d > 0f) (d * 0.14f).coerceIn(0f, 0.56f) else 0f
                                if (dimAlpha > 0.005f) {
                                    drawRect(color = Color.Black.copy(alpha = dimAlpha))
                                }
                            }
                            .then(
                                if (tab.isPrivate) {
                                    Modifier.border(0.75.dp, Color.White.copy(alpha = 0.28f), SereneShapes.Outer)
                                } else {
                                    Modifier.border(0.5.dp, Color(0xFF38383A), SereneShapes.Outer)
                                },
                            )
                            .clickable(
                                interactionSource = cardInteraction,
                                indication = null,
                                enabled = isInteractive,
                                onClick = { onSelectTab(tab.id) },
                            ),
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Frosted card header bar with crisp hairline divider
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .background(if (tab.isPrivate) Color(0xFF262629) else Color(0xFF2C2C2E))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (tab.isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFFEBEBF5).copy(alpha = 0.62f),
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = (tab.title.ifBlank { tab.displayDomain.ifBlank { "new tab" } }).lowercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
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
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.20f, maxDragDp = 4f)
                                        .background(Color.White.copy(alpha = 0.14f), SereneShapes.Capsule)
                                        .clickable {
                                            view.performSereneSegmentTick()
                                            onCloseTab(tab.id)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = SerenadeIcons.Close,
                                        contentDescription = "close",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(0.5.dp)
                                    .background(Color(0xFF38383A)),
                            )

                            // Preview area
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF202026)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = tab.displayDomain.ifBlank { "serenade" }.lowercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textSecondary.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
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
                // Private tab toggle
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.06f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.surfaceElevated.copy(alpha = 0.9f),
                            rimTop = Color.White.copy(alpha = 0.25f),
                            rimBottom = Color.White.copy(alpha = 0.08f),
                        )
                        .clickable(onClick = {
                            view.performSereneSegmentTick()
                            onTogglePrivate()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SerenadeIcons.PrivateTab,
                        contentDescription = stringResource(R.string.private_tab),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                // Icon-only circular `+` button
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.07f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.accent,
                            rimTop = Color.White.copy(alpha = 0.45f),
                            rimBottom = Color.Black.copy(alpha = 0.1f),
                        )
                        .clickable(onClick = {
                            view.performSereneSegmentTick()
                            onNewTab()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = SerenadeIcons.Plus,
                        contentDescription = "new tab",
                        tint = if (dev.purpose.serenade.design.components.AdaptiveColorUtils.isLightSurface(palette.accent)) Color.Black else Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
