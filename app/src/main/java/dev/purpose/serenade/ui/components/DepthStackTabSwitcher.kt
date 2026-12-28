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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.DockSpring
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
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
    val enterProgress = remember { Animatable(0f) }
    val dragOffsetAnim = remember { Animatable(0f) }
    var lastHapticIdx by remember { mutableIntStateOf(initialIdx) }
    var draggingCardId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        onDismiss()
    }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 300,
                easing = SereneMotion.EaseOutCubic,
            ),
        )
    }

    LaunchedEffect(tabs.size) {
        val maxIdx = (tabs.size - 1).coerceAtLeast(0).toFloat()
        if (scrollSpring.target > maxIdx || scrollSpring.value > maxIdx) {
            scrollSpring.springTo(maxIdx, SereneDockPhysics.StackSnapSpring)
        }
    }

    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            if (scrollSpring.isRunning) {
                scrollSpring.step(dt)
                val rounded = scrollSpring.value.roundToInt().coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                if (rounded != lastHapticIdx) {
                    lastHapticIdx = rounded
                    view.performSereneSegmentTick()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .pointerInput(tabs.size) {
                var lockHorizontal: Boolean? = null
                var activeDragTabId: String? = null
                var accX = 0f
                detectDragGestures(
                    onDragStart = {
                        lockHorizontal = null
                        accX = 0f
                        val idx = scrollSpring.value.roundToInt().coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                        activeDragTabId = tabs.getOrNull(idx)?.id
                    },
                    onDrag = { change, drag ->
                        if (lockHorizontal == null && (abs(drag.x) > 4f || abs(drag.y) > 4f)) {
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
                                        animationSpec = spring(
                                            dampingRatio = 0.94f,
                                            stiffness = 380f,
                                        ),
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
                                animationSpec = spring(
                                    dampingRatio = 0.94f,
                                    stiffness = 380f,
                                ),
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
            tabs.forEachIndexed { index, tab ->
                val thumb = thumbnailProvider(tab.id)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .graphicsLayer {
                            val d = scrollSpring.value - index
                            val e = enterProgress.value
                            val riseOffset = (1f - e) * 32f * density
                            // Classic Safari iOS 7-14 top-hinge vertical 3D card stack
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            cameraDistance = 14f * density
                            if (d >= 0f) {
                                translationY = -d.pow(0.88f) * 62f * density * e + riseOffset
                                val s = (1f - d * 0.055f * e).coerceAtLeast(0.76f)
                                scaleX = s
                                scaleY = s
                                rotationX = -(d * 5.5f * e).coerceAtMost(11f)
                                alpha = (1f - d * 0.18f).coerceAtLeast(0.24f) * e
                            } else {
                                val a = -d
                                translationY = a * 240f * density * e + riseOffset
                                val s = (1f + a * 0.02f * e).coerceAtMost(1.03f)
                                scaleX = s
                                scaleY = s
                                rotationX = -(a * 6.5f * e).coerceAtMost(11f)
                                alpha = (1f - a * 0.78f).coerceAtLeast(0f) * e
                            }

                            if (draggingCardId == tab.id) {
                                val ox = dragOffsetAnim.value
                                translationX = ox
                                rotationZ = (ox * 0.025f).coerceIn(-7f, 7f)
                                alpha *= (1f - abs(ox) / widthPx).coerceIn(0f, 1f)
                            }
                        }
                        .clip(SereneShapes.Outer)
                        .background(if (tab.isPrivate) Color(0xFF0A0A0D) else Color(0xFF141417))
                        .then(
                            if (tab.isPrivate) {
                                Modifier.border(1.dp, Color.White.copy(alpha = 0.28f), SereneShapes.Outer)
                            } else {
                                Modifier.border(0.75.dp, palette.rimTop, SereneShapes.Outer)
                            },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectTab(tab.id) },
                        ),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Card header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .background(Color.White.copy(alpha = 0.04f))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (tab.isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Lock,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = (tab.title.ifBlank { tab.displayDomain.ifBlank { "new tab" } }).lowercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (tab.isAudioPlaying) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onToggleMute(tab.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (tab.isAudioMuted) SerenadeIcons.VolumeOff else SerenadeIcons.VolumeOn,
                                        contentDescription = "mute",
                                        tint = palette.textPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { onCloseTab(tab.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = SerenadeIcons.Close,
                                    contentDescription = "close",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        // Preview area
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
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

        // Bottom dock: [Archive + count] · [Private toggle] · [Circular icon-only + button (NO text!)]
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
                    .clickable(onClick = onOpenArchive)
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
                    .clickable(onClick = onTogglePrivate),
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
                    .clickable(onClick = onNewTab),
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
