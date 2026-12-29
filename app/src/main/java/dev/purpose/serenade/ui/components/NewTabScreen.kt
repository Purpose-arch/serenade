package dev.purpose.serenade.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Minimal New Tab (`serenade://newtab`):
 * - Zero text headings, hints, or captions — strictly favorites only.
 * - Clean squircle tiles matching iOS 15 Safari Start Page proportions.
 * - Honors [position] (`TOP` / `BOTTOM`) with matching free 2D `tanh` drag feel
 *   and playful omni-directional drag on the `⋯` menu button.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewTabScreen(
    isPrivate: Boolean,
    favorites: List<BookmarkEntity>,
    position: AddressBarPosition,
    onOpenFavorite: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuAnchorPositioned: (Rect) -> Unit,
    onSwipeToTabs: () -> Unit,
    onSwipeTab: (delta: Int) -> Unit,
    modifier: Modifier = Modifier,
    canvasModifier: Modifier = Modifier,
    onDragPreview: (dxFraction: Float, dyFraction: Float) -> Unit = { _, _ -> },
    onDragRelease: (committed: Boolean) -> Unit = {},
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reducedMotion = rememberPrefersReducedMotion()

    val horizThresholdPx = with(density) { 48.dp.toPx() }
    val vertThresholdPx = with(density) { 52.dp.toPx() }
    val canvasThresholdPx = with(density) { 60.dp.toPx() }
    // Anchored liquid-glass stretch: subtle shift, elastic elongation along pull vector
    val maxPullXPx = with(density) { 6.dp.toPx() }
    val maxPullYPx = with(density) { 5.dp.toPx() }
    val falloffXPx = with(density) { 68.dp.toPx() }
    val falloffYPx = with(density) { 60.dp.toPx() }

    val currentOnSwipeTab by rememberUpdatedState(onSwipeTab)
    val currentOnSwipeToTabs by rememberUpdatedState(onSwipeToTabs)
    val currentOnDragPreview by rememberUpdatedState(onDragPreview)
    val currentOnDragRelease by rememberUpdatedState(onDragRelease)

    val pillOffsetX = remember { Animatable(0f) }
    val pillOffsetY = remember { Animatable(0f) }
    val pillGlowAlpha = remember { Animatable(0f) }
    var pillGlowCenter by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    var livePullX by remember { mutableFloatStateOf(0f) }
    var livePullY by remember { mutableFloatStateOf(0f) }
    var isDraggingPill by remember { mutableStateOf(false) }

    val barAlignment = if (position == AddressBarPosition.TOP) {
        Alignment.TopCenter
    } else {
        Alignment.BottomCenter
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(position, canvasThresholdPx) {
                var canvasDx = 0f
                var canvasDy = 0f
                detectDragGestures(
                    onDragStart = {
                        canvasDx = 0f
                        canvasDy = 0f
                    },
                    onDragCancel = {
                        canvasDx = 0f
                        canvasDy = 0f
                        currentOnDragRelease(false)
                    },
                    onDrag = { change, dragAmount ->
                        canvasDx += dragAmount.x
                        canvasDy += dragAmount.y
                        val horizFrac = (canvasDx / (canvasThresholdPx * 1.1f)).coerceIn(-1.2f, 1.2f)
                        val towardCenter = if (position == AddressBarPosition.TOP) canvasDy else -canvasDy
                        val vertFrac = (towardCenter / (canvasThresholdPx * 1.1f)).coerceIn(0f, 1.2f)
                        currentOnDragPreview(horizFrac, vertFrac)
                        change.consume()
                    },
                    onDragEnd = {
                        val commitHoriz = abs(canvasDx) > abs(canvasDy) * 1.25f && abs(canvasDx) > canvasThresholdPx
                        val commitVert = !commitHoriz && abs(canvasDy) > canvasThresholdPx
                        currentOnDragRelease(commitHoriz || commitVert)
                        when {
                            commitHoriz -> {
                                view.performSereneSegmentTick()
                                currentOnSwipeTab(if (canvasDx < 0f) 1 else -1)
                            }
                            commitVert -> {
                                view.performSereneSegmentTick()
                                currentOnSwipeToTabs()
                            }
                        }
                    },
                )
            },
    ) {
        // Pure favorites grid — zero text headers or hints anywhere on home page
        if (!isPrivate && favorites.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxSize()
                    .then(canvasModifier)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (position == AddressBarPosition.TOP) 96.dp else 44.dp,
                    bottom = if (position == AddressBarPosition.BOTTOM) 96.dp else 32.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(favorites, key = { it.url }) { item ->
                    val glyph = remember(item.host, item.title) {
                        val source = item.host.removePrefix("www.").ifBlank { item.title }
                        source.firstOrNull()?.uppercase() ?: "•"
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .sereneTactileCapsule(shape = RoundedCornerShape(16.dp), pressScale = 1.08f, maxDragDp = 10f)
                            .sereneGlass(
                                shape = RoundedCornerShape(16.dp),
                                fillColor = palette.surfaceRow,
                                rimTop = palette.rimTop,
                                rimBottom = palette.rimBottom,
                                rimWidth = 0.6.dp,
                            )
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    onOpenFavorite(item.url)
                                },
                                onLongClick = {
                                    view.performSereneSegmentTick()
                                    onRemoveFavorite(item.url)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = glyph,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }

        // Address bar honoring TOP / BOTTOM position setting
        Column(
            modifier = Modifier
                .align(barAlignment)
                .fillMaxWidth()
                .background(palette.surfaceGlass)
                .then(
                    if (position == AddressBarPosition.TOP) {
                        Modifier.statusBarsPadding()
                    } else {
                        Modifier.navigationBarsPadding()
                    },
                ),
        ) {
            if (position == AddressBarPosition.BOTTOM) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.rimTop),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .graphicsLayer {
                            if (reducedMotion) return@graphicsLayer
                            val activeX = if (isDraggingPill) livePullX else pillOffsetX.value
                            val activeY = if (isDraggingPill) livePullY else pillOffsetY.value
                            translationX = activeX
                            translationY = activeY
                            val normX = (activeX / maxPullXPx).coerceIn(-1f, 1f)
                            val normY = (activeY / maxPullYPx).coerceIn(-1f, 1f)
                            val pullX = abs(normX)
                            val pullY = abs(normY)
                            // Anchor pivot slightly opposite the pull edge so the glass feels pinned and stretched
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                pivotFractionX = (0.5f - normX * 0.22f).coerceIn(0.25f, 0.75f),
                                pivotFractionY = (0.5f - normY * 0.22f).coerceIn(0.25f, 0.75f),
                            )
                            scaleX = 1f + pullX * 0.085f - pullY * 0.03f + (if (isDraggingPill) 0.015f else 0f)
                            scaleY = 1f + pullY * 0.14f - pullX * 0.05f + (if (isDraggingPill) 0.015f else 0f)
                            rotationZ = normX * 0.45f
                        }
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.surfaceSubtle,
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                            rimWidth = 0.5.dp,
                        )
                        .pointerInput(Unit) {
                            var activeGlowJob: kotlinx.coroutines.Job? = null
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                )
                                pillGlowCenter = down.position
                                activeGlowJob?.cancel()
                                activeGlowJob = scope.launch {
                                    pillGlowAlpha.animateTo(0.26f, spring(dampingRatio = 1f, stiffness = 680f))
                                }
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        pillGlowCenter = change.position
                                    }
                                } finally {
                                    activeGlowJob?.cancel()
                                    activeGlowJob = scope.launch {
                                        pillGlowAlpha.animateTo(0f, spring(dampingRatio = 1f, stiffness = 480f))
                                    }
                                }
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            val g = pillGlowAlpha.value
                            val gc = pillGlowCenter
                            if (g > 0.005f && gc != androidx.compose.ui.geometry.Offset.Unspecified) {
                                val clamped = androidx.compose.ui.geometry.Offset(
                                    x = gc.x.coerceIn(0f, size.width),
                                    y = gc.y.coerceIn(0f, size.height),
                                )
                                val glowTint = if (palette.isDark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
                                val radius = (size.maxDimension * 0.48f).coerceAtLeast(110f)
                                val corner = androidx.compose.ui.geometry.CornerRadius(size.height * 0.49f, size.height * 0.49f)
                                drawRoundRect(
                                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                        colors = listOf(glowTint.copy(alpha = g * 0.85f), androidx.compose.ui.graphics.Color.Transparent),
                                        center = clamped,
                                        radius = radius,
                                    ),
                                    cornerRadius = corner,
                                )
                            }
                        }
                        .pointerInput(position, horizThresholdPx, vertThresholdPx) {
                            var pillDx = 0f
                            var pillDy = 0f
                            var crossedHoriz = false
                            var crossedVert = false

                            fun releasePill(committed: Boolean) {
                                val rx = livePullX
                                val ry = livePullY
                                isDraggingPill = false
                                livePullX = 0f
                                livePullY = 0f
                                pillDx = 0f
                                pillDy = 0f
                                crossedHoriz = false
                                crossedVert = false
                                currentOnDragRelease(committed)
                                if (rx != 0f || pillOffsetX.value != 0f) {
                                    scope.launch {
                                        pillOffsetX.snapTo(rx)
                                        pillOffsetX.animateTo(0f, spring(dampingRatio = 0.66f, stiffness = 320f))
                                    }
                                }
                                if (ry != 0f || pillOffsetY.value != 0f) {
                                    scope.launch {
                                        pillOffsetY.snapTo(ry)
                                        pillOffsetY.animateTo(0f, spring(dampingRatio = 0.66f, stiffness = 320f))
                                    }
                                }
                            }

                            detectDragGestures(
                                onDragStart = {
                                    pillDx = 0f
                                    pillDy = 0f
                                    crossedHoriz = false
                                    crossedVert = false
                                    livePullX = 0f
                                    livePullY = 0f
                                    isDraggingPill = true
                                    scope.launch {
                                        pillOffsetX.stop()
                                        pillOffsetY.stop()
                                    }
                                },
                                onDragCancel = { releasePill(committed = false) },
                                onDrag = { change, dragAmount ->
                                    pillDx += dragAmount.x
                                    pillDy += dragAmount.y
                                    livePullX = maxPullXPx * tanh((pillDx / falloffXPx).toDouble()).toFloat()
                                    livePullY = maxPullYPx * tanh((pillDy / falloffYPx).toDouble()).toFloat()

                                    val horizFrac = (pillDx / (horizThresholdPx * 3.8f)).coerceIn(-1f, 1f)
                                    val towardCenterPx = if (position == AddressBarPosition.TOP) pillDy else -pillDy
                                    val vertFrac = (towardCenterPx / vertThresholdPx).coerceIn(0f, 1.2f)
                                    currentOnDragPreview(horizFrac, vertFrac)

                                    val isHorizDominant = abs(pillDx) >= abs(pillDy) * 0.9f
                                    val hNow = isHorizDominant && abs(pillDx) >= horizThresholdPx
                                    val vNow = !isHorizDominant && towardCenterPx >= vertThresholdPx
                                    if (hNow && !crossedHoriz) {
                                        crossedHoriz = true
                                        view.performSereneSegmentTick()
                                    } else if (crossedHoriz && abs(pillDx) < horizThresholdPx * 0.78f) {
                                        crossedHoriz = false
                                    }
                                    if (vNow && !crossedVert) {
                                        crossedVert = true
                                        view.performSereneSegmentTick()
                                    } else if (crossedVert && towardCenterPx < vertThresholdPx * 0.78f) {
                                        crossedVert = false
                                    }
                                    change.consume()
                                },
                                onDragEnd = {
                                    val fx = pillDx
                                    val fy = pillDy
                                    val towardCenterPx = if (position == AddressBarPosition.TOP) fy else -fy
                                    val commitHoriz = abs(fx) >= horizThresholdPx && abs(fx) >= abs(fy) * 0.9f
                                    val commitVert = !commitHoriz && (towardCenterPx >= vertThresholdPx || abs(fy) >= vertThresholdPx * 1.25f)
                                    releasePill(committed = commitHoriz || commitVert)
                                    when {
                                        commitHoriz -> currentOnSwipeTab(if (fx < 0f) 1 else -1)
                                        commitVert -> currentOnSwipeToTabs()
                                    }
                                },
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSearchClick,
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.search_or_url),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .onGloballyPositioned { coords ->
                            onMenuAnchorPositioned(coords.boundsInRoot())
                        }
                        .sereneTactileCapsule(
                            shape = SereneShapes.Capsule,
                            pressScale = 1.12f,
                            maxDragDp = 4.5f,
                            glowColor = if (palette.isDark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black,
                            glowAlpha = 0.24f,
                            consumeDrag = true,
                        )
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.surfaceSubtle,
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                            rimWidth = 0.5.dp,
                        )
                        .clickable(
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
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (position == AddressBarPosition.TOP) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.rimTop),
                )
            }
        }
    }
}
