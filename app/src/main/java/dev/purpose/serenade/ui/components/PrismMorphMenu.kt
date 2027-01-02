package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private val FloatingSheetShape = RoundedCornerShape(26.dp)
private val NavCapsuleShape = RoundedCornerShape(16.dp)
private val MenuItemShape = RoundedCornerShape(16.dp)
private val MenuRowHeight = 48.dp
private val MenuNavHeight = 44.dp
private val MenuIconSize = 21.dp
private val MenuItemGap = 6.dp

private enum class MenuPage { ROOT, TOOLS }

/**
 * Floating concentric glass menu sheet (`PrismMorphMenu`):
 * - Detached `10.dp` from screen edges with concentric radii (`26.dp` outer / `16.dp` inner).
 * - Borderless icon-only controls sitting directly on the single unified glass surface.
 * - Bottom navigation row merged into a tonal capsule with crisp `0.5.dp` hairline dividers.
 */
@Composable
fun PrismMorphMenu(
    visible: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isNewTab: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onToggleDesktop: () -> Unit,
    onEnterPip: () -> Unit,
    onStartElementPicker: () -> Unit,
    onClearElementRules: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenTextBlocks: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSiteInfo: () -> Unit = {},
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val extraOffsetPx = with(density) { 24.dp.toPx() }
    val minDismissThresholdPx = with(density) { 56.dp.toPx() }
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()

    var isRendered by remember { mutableStateOf(visible) }
    var menuPage by remember { mutableStateOf(MenuPage.ROOT) }
    val fallbackHeightPx = with(density) { 260.dp.toPx() }
    var sheetHeightPx by remember(fallbackHeightPx) { mutableFloatStateOf(fallbackHeightPx) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDraggingSheet by remember { androidx.compose.runtime.mutableStateOf(false) }
    val dragLiveOffsetY = remember { mutableFloatStateOf(0f) }
    val currentDragY = { if (isDraggingSheet) dragLiveOffsetY.floatValue else dragOffsetY.value }

    androidx.activity.compose.PredictiveBackHandler(enabled = visible) { progressFlow ->
        dragOffsetY.stop()
        try {
            progressFlow.collect { event ->
                val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                dragOffsetY.snapTo(p * (sheetHeightPx * 0.35f).coerceAtLeast(48f))
            }
            if (menuPage != MenuPage.ROOT) {
                dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                menuPage = MenuPage.ROOT
            } else {
                onDismiss()
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            scope.launch { dragOffsetY.animateTo(0f, SereneMotion.SettleSpring) }
        }
    }

    LaunchedEffect(visible, motionMode) {
        if (visible) {
            isRendered = true
            menuPage = MenuPage.ROOT
            dragOffsetY.snapTo(0f)
            when (motionMode) {
                SereneMotionMode.OFF -> progress.snapTo(1f)
                SereneMotionMode.REDUCED -> progress.animateTo(1f, SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> progress.animateTo(1f, SereneMotion.MorphSpring)
            }
        } else if (isRendered) {
            when (motionMode) {
                SereneMotionMode.OFF -> progress.snapTo(0f)
                SereneMotionMode.REDUCED -> progress.animateTo(0f, SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> progress.animateTo(0f, SereneMotion.SettleSpring)
            }
            dragOffsetY.snapTo(0f)
            isRendered = false
        }
    }

    if (!isRendered) return

    val sheetFill = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.94f else 0.92f)
    val navFill = palette.textPrimary.copy(alpha = 0.065f)
    val hairlineColor = palette.textPrimary.copy(alpha = if (palette.isDark) 0.11f else 0.09f)
    val adaptiveGlow = if (palette.isDark) Color.White else Color.Black

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFactor = (1f - (currentDragY() / sheetHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
                    alpha = (progress.value * dragFactor).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = if (palette.isDark) 0.36f else 0.18f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                .onSizeChanged { size ->
                    if (size.height > 0) sheetHeightPx = size.height.toFloat()
                }
                .graphicsLayer {
                    val p = progress.value
                    val hiddenOffset = (sheetHeightPx + extraOffsetPx) * (1f - p)
                    translationY = hiddenOffset + currentDragY()
                    if (motionMode == SereneMotionMode.FULL) {
                        val s = 0.96f + 0.04f * p.coerceIn(0f, 1.05f)
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                    alpha = p.coerceIn(0f, 1f)
                }
                .sereneGlass(
                    shape = FloatingSheetShape,
                    fillColor = sheetFill,
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.65.dp,
                    specularTopAlpha = 0.07f,
                )
                .pointerInput(sheetHeightPx, minDismissThresholdPx) {
                    val vt = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            vt.resetTracking()
                            dragLiveOffsetY.floatValue = currentDragY()
                            isDraggingSheet = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.stop() }
                        },
                        onDragCancel = {
                            val current = dragLiveOffsetY.floatValue
                            isDraggingSheet = false
                            scope.launch {
                                dragOffsetY.snapTo(current)
                                dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                            }
                        },
                        onDragEnd = {
                            val vy = vt.calculateVelocity().y
                            val current = dragLiveOffsetY.floatValue
                            isDraggingSheet = false
                            val threshold = (sheetHeightPx * 0.28f).coerceAtLeast(minDismissThresholdPx)
                            val projected = current + vy * 0.12f
                            if (projected > threshold) {
                                view.performSereneSegmentTick()
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.snapTo(current)
                                    dragOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = SereneMotion.SettleSpring,
                                        initialVelocity = vy,
                                    )
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            vt.addPosition(change.uptimeMillis, change.position)
                            val raw = dragLiveOffsetY.floatValue + dragAmount
                            val damped = if (raw < 0f) {
                                -dev.purpose.serenade.design.theme.SereneDockPhysics.rubberBand(-raw, 28f * density.density)
                            } else {
                                raw
                            }
                            change.consume()
                            dragLiveOffsetY.floatValue = damped
                        },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MenuItemGap),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = if (motionMode == SereneMotionMode.FULL) {
                            SereneMotion.MorphSizeSpring
                        } else {
                            SereneMotion.modeAwareFade(motionMode)
                        },
                    ),
                verticalArrangement = Arrangement.spacedBy(MenuItemGap),
            ) {
                AnimatedContent(
                    targetState = menuPage,
                    transitionSpec = {
                        if (motionMode != SereneMotionMode.FULL) {
                            fadeIn(SereneMotion.modeAwareFade(motionMode)) togetherWith
                                fadeOut(SereneMotion.modeAwareFade(motionMode))
                        } else {
                            val forward = targetState == MenuPage.TOOLS
                            val enterX = if (forward) { { w: Int -> (w * 0.35f).toInt() } } else { { w: Int -> -(w * 0.35f).toInt() } }
                            val exitX = if (forward) { { w: Int -> -(w * 0.35f).toInt() } } else { { w: Int -> (w * 0.35f).toInt() } }
                            (slideInHorizontally(SereneMotion.MorphOffsetSpring, enterX) +
                                fadeIn(SereneMotion.MorphSpring)) togetherWith
                                (slideOutHorizontally(SereneMotion.SettleOffsetSpring, exitX) +
                                    fadeOut(SereneMotion.SettleSpring))
                        }
                    },
                    label = "prismMenuPage",
                ) { page ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MenuItemGap),
                    ) {
                        if (page == MenuPage.ROOT) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MenuItemGap),
                            ) {
                                SheetIconAction(
                                    icon = SerenadeIcons.TextBlocks,
                                    contentDescription = stringResource(if (isNewTab) R.string.tabs else R.string.text_blocks),
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = if (isNewTab) onOpenTabs else onOpenTextBlocks,
                                    onLongClick = onOpenTabs,
                                )
                                SheetIconAction(
                                    icon = SerenadeIcons.History,
                                    contentDescription = stringResource(R.string.history),
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenHistory,
                                )
                                SheetIconAction(
                                    icon = SerenadeIcons.Downloads,
                                    contentDescription = stringResource(R.string.downloads),
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenDownloads,
                                )
                                if (!isNewTab) {
                                    SheetIconAction(
                                        icon = SerenadeIcons.Picker,
                                        contentDescription = "hide element",
                                        glowColor = adaptiveGlow,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onStartElementPicker()
                                            onDismiss()
                                        },
                                        onLongClick = {
                                            onClearElementRules()
                                            onDismiss()
                                        },
                                    )
                                }
                            }

                            if (!isNewTab) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(MenuItemGap),
                                ) {
                                    SheetIconAction(
                                        icon = if (isBookmarked) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
                                        contentDescription = stringResource(
                                            if (isBookmarked) R.string.remove_from_bookmarks else R.string.add_to_bookmarks,
                                        ),
                                        active = isBookmarked,
                                        glowColor = adaptiveGlow,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onToggleBookmark()
                                            onDismiss()
                                        },
                                        onLongClick = onOpenBookmarks,
                                    )
                                    SheetIconAction(
                                        icon = SerenadeIcons.Desktop,
                                        contentDescription = stringResource(R.string.desktop_site),
                                        active = isDesktopMode,
                                        glowColor = adaptiveGlow,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onToggleDesktop()
                                            onDismiss()
                                        },
                                    )
                                    SheetIconAction(
                                        icon = SerenadeIcons.Pip,
                                        contentDescription = "picture in picture",
                                        glowColor = adaptiveGlow,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onEnterPip()
                                            onDismiss()
                                        },
                                    )
                                    SheetIconAction(
                                        icon = SerenadeIcons.Share,
                                        contentDescription = stringResource(R.string.share),
                                        glowColor = adaptiveGlow,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onShare()
                                            onDismiss()
                                        },
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(MenuItemGap),
                            ) {
                                SheetIconAction(
                                    icon = SerenadeIcons.Back,
                                    contentDescription = stringResource(R.string.back),
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = { menuPage = MenuPage.ROOT },
                                )
                                SheetIconAction(
                                    icon = SerenadeIcons.Picker,
                                    contentDescription = "hide element",
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onStartElementPicker()
                                        onDismiss()
                                    },
                                    onLongClick = {
                                        onClearElementRules()
                                        onDismiss()
                                    },
                                )
                                SheetIconAction(
                                    icon = SerenadeIcons.Trash,
                                    contentDescription = "clear rules",
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onClearElementRules()
                                        onDismiss()
                                    },
                                )
                                SheetIconAction(
                                    icon = SerenadeIcons.Bookmark,
                                    contentDescription = stringResource(R.string.bookmarks),
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenBookmarks,
                                )
                            }
                        }
                    }
                }
            }

            // Merged tonal navigation capsule with crisp 0.5.dp hairline dividers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MenuNavHeight)
                    .clip(NavCapsuleShape)
                    .background(navFill),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetNavButton(
                    icon = SerenadeIcons.Back,
                    contentDescription = stringResource(R.string.back),
                    enabled = canGoBack,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performSereneSegmentTick()
                        onBack()
                        onDismiss()
                    },
                )
                SheetHairlineDivider(hairlineColor)
                SheetNavButton(
                    icon = SerenadeIcons.Forward,
                    contentDescription = "forward",
                    enabled = canGoForward,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performSereneSegmentTick()
                        onForward()
                        onDismiss()
                    },
                )
                SheetHairlineDivider(hairlineColor)
                SheetNavButton(
                    icon = SerenadeIcons.Reload,
                    contentDescription = stringResource(R.string.reload),
                    enabled = !isNewTab,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performSereneSegmentTick()
                        onReload()
                        onDismiss()
                    },
                    onLongClick = {
                        view.performSereneSegmentTick()
                        onOpenSiteInfo()
                    },
                )
                SheetHairlineDivider(hairlineColor)
                SheetNavButton(
                    icon = SerenadeIcons.Settings,
                    contentDescription = stringResource(R.string.settings),
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        view.performSereneSegmentTick()
                        onOpenSettings()
                    },
                    onLongClick = {
                        view.performSereneSegmentTick()
                        menuPage = if (menuPage == MenuPage.ROOT) MenuPage.TOOLS else MenuPage.ROOT
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetIconAction(
    icon: ImageVector,
    contentDescription: String,
    glowColor: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val interactionSource = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (active) palette.accent else palette.textPrimary,
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
        label = "sheetActionTint",
    )

    Box(
        modifier = modifier
            .height(MenuRowHeight)
            .sereneTactileCapsule(
                shape = MenuItemShape,
                pressScale = 1.06f,
                maxDragDp = 5f,
                glowColor = glowColor,
                glowAlpha = 0.14f,
            )
            .clip(MenuItemShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
                onLongClick = if (onLongClick != null) {
                    {
                        view.performSereneSegmentTick()
                        onLongClick()
                    }
                } else {
                    null
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.Crossfade(
            targetState = icon,
            animationSpec = SereneMotion.modeAwareFade(motionMode, 140),
            label = "sheetActionIcon",
        ) { targetIcon ->
            Icon(
                imageVector = targetIcon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(MenuIconSize),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetNavButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val iconScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 1.18f else 1f,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> snap()
            pressed -> SereneMotion.TouchSpring
            else -> SereneMotion.SettleSpring
        },
        label = "navIconScale",
    )
    val pressBg by animateColorAsState(
        targetValue = if (pressed && enabled) {
            palette.textPrimary.copy(alpha = 0.08f)
        } else {
            Color.Transparent
        },
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
        label = "navPressBg",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(pressBg)
            .graphicsLayer { alpha = if (enabled) 1f else 0.25f }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.textPrimary,
            modifier = Modifier
                .size(MenuIconSize)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
    }
}

@Composable
private fun SheetHairlineDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(18.dp)
            .background(color),
    )
}
