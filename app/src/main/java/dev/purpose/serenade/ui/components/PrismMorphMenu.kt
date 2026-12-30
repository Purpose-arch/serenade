package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.launch

private val SheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val MenuItemShape = RoundedCornerShape(18.dp)
private val MenuRowHeight = 56.dp
private val MenuIconSize = 22.dp
private val MenuItemGap = 10.dp

private enum class MenuPage { ROOT, TOOLS }

/**
 * Full-width symmetric bottom menu sheet rising smoothly from the bottom.
 *
 * - Icon-only controls with zero text labels and zero nested double backgrounds.
 * - Identical row height (56.dp), corner radius (18.dp), spacing (10.dp), and icon size (22.dp).
 * - Interactive drag-to-dismiss gesture synced with scrim opacity.
 * - Zero archive entry (archive lives strictly inside DepthStackTabSwitcher).
 */
@Composable
fun PrismMorphMenu(
    visible: Boolean,
    @Suppress("UNUSED_PARAMETER") anchorRect: Rect?,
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
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion

    var isRendered by remember { mutableStateOf(visible) }
    var menuPage by remember { mutableStateOf(MenuPage.ROOT) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    BackHandler(enabled = visible) {
        if (menuPage != MenuPage.ROOT) {
            menuPage = MenuPage.ROOT
        } else {
            onDismiss()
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

    val sheetFill = if (palette.isDark) Color(0xF5141418) else Color(0xF7F2F2F6)
    val tileFill = if (palette.isDark) Color(0xFF232329) else Color(0xFFFFFFFF)
    val tileRimTop = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val tileRimBottom = if (palette.isDark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.03f)
    val hairlineColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }
    val grabberColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.Black.copy(alpha = 0.18f)
    }
    val adaptiveGlow = if (palette.isDark) Color.White else Color.Black

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim dimming synced with both open progress and interactive drag-down
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFactor = (1f - (dragOffsetY.value / sheetHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
                    alpha = (progress.value * dragFactor).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        // Full-width bottom sheet anchored to BottomCenter
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    if (size.height > 0) sheetHeightPx = size.height.toFloat()
                }
                .graphicsLayer {
                    val hiddenOffset = sheetHeightPx * (1f - progress.value)
                    translationY = hiddenOffset + dragOffsetY.value
                }
                .sereneGlass(
                    shape = SheetTopShape,
                    fillColor = sheetFill,
                    rimTop = palette.rimTop,
                    rimBottom = Color.Transparent,
                    rimWidth = 0.8.dp,
                    specularTopAlpha = 0.08f,
                )
                .pointerInput(sheetHeightPx) {
                    detectVerticalDragGestures(
                        onDragCancel = {
                            scope.launch {
                                dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                            }
                        },
                        onDragEnd = {
                            val threshold = (sheetHeightPx * 0.28f).coerceAtLeast(90f)
                            if (dragOffsetY.value > threshold) {
                                view.performSereneSegmentTick()
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val next = (dragOffsetY.value + dragAmount).coerceAtLeast(-24f)
                            val damped = if (next < 0f) next * 0.22f else next
                            change.consume()
                            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(damped) }
                        },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Centered grabber pill
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(SereneShapes.Capsule)
                    .background(grabberColor),
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = if (motionMode == SereneMotionMode.FULL) {
                            SereneMotion.MorphSizeSpring
                        } else {
                            SereneMotion.modeAwareFade(motionMode)
                        },
                    )
                    .graphicsLayer {
                        val inv = 1f - progress.value.coerceIn(0f, 1f)
                        translationY = inv * 24f
                        alpha = (0.35f + 0.65f * progress.value).coerceIn(0f, 1f)
                    },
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
                // Row 1: symmetrical icon-only library + picker buttons (bookmarks opened via long-press on bookmark tile)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MenuItemGap),
                ) {
                    SheetIconTile(
                        icon = SerenadeIcons.TextBlocks,
                        contentDescription = stringResource(if (isNewTab) R.string.tabs else R.string.text_blocks),
                        fillColor = tileFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = if (isNewTab) onOpenTabs else onOpenTextBlocks,
                        onLongClick = onOpenTabs,
                    )
                    SheetIconTile(
                        icon = SerenadeIcons.History,
                        contentDescription = stringResource(R.string.history),
                        fillColor = tileFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenHistory,
                    )
                    SheetIconTile(
                        icon = SerenadeIcons.Downloads,
                        contentDescription = stringResource(R.string.downloads),
                        fillColor = tileFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDownloads,
                    )
                    if (!isNewTab) {
                        SheetIconTile(
                            icon = SerenadeIcons.Picker,
                            contentDescription = "hide element",
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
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

                // Row 2: 4 symmetrical icon-only page action buttons (only on a webpage)
                if (!isNewTab) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MenuItemGap),
                    ) {
                        SheetIconTile(
                            icon = if (isBookmarked) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
                            contentDescription = stringResource(
                                if (isBookmarked) R.string.remove_from_bookmarks else R.string.add_to_bookmarks,
                            ),
                            active = isBookmarked,
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
                            glowColor = adaptiveGlow,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onToggleBookmark()
                                onDismiss()
                            },
                            onLongClick = onOpenBookmarks,
                        )
                        SheetIconTile(
                            icon = SerenadeIcons.Desktop,
                            contentDescription = stringResource(R.string.desktop_site),
                            active = isDesktopMode,
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
                            glowColor = adaptiveGlow,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onToggleDesktop()
                                onDismiss()
                            },
                        )
                        SheetIconTile(
                            icon = SerenadeIcons.Pip,
                            contentDescription = "picture in picture",
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
                            glowColor = adaptiveGlow,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onEnterPip()
                                onDismiss()
                            },
                        )
                        SheetIconTile(
                            icon = SerenadeIcons.Share,
                            contentDescription = stringResource(R.string.share),
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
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
                                SheetIconTile(
                                    icon = SerenadeIcons.Back,
                                    contentDescription = stringResource(R.string.back),
                                    fillColor = tileFill,
                                    rimTop = tileRimTop,
                                    rimBottom = tileRimBottom,
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = { menuPage = MenuPage.ROOT },
                                )
                                SheetIconTile(
                                    icon = SerenadeIcons.Picker,
                                    contentDescription = "hide element",
                                    fillColor = tileFill,
                                    rimTop = tileRimTop,
                                    rimBottom = tileRimBottom,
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
                                SheetIconTile(
                                    icon = SerenadeIcons.Trash,
                                    contentDescription = "clear rules",
                                    fillColor = tileFill,
                                    rimTop = tileRimTop,
                                    rimBottom = tileRimBottom,
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onClearElementRules()
                                        onDismiss()
                                    },
                                )
                                SheetIconTile(
                                    icon = SerenadeIcons.Bookmark,
                                    contentDescription = stringResource(R.string.bookmarks),
                                    fillColor = tileFill,
                                    rimTop = tileRimTop,
                                    rimBottom = tileRimBottom,
                                    glowColor = adaptiveGlow,
                                    modifier = Modifier.weight(1f),
                                    onClick = onOpenBookmarks,
                                )
                            }
                        }
                    }
                }
                // Row 3: 4 symmetrical navigation controls matching exact height & corner radius
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MenuRowHeight)
                        .sereneGlass(
                            shape = MenuItemShape,
                            fillColor = tileFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
                            rimWidth = 0.65.dp,
                            specularTopAlpha = 0.05f,
                        ),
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetIconTile(
    icon: ImageVector,
    contentDescription: String,
    fillColor: Color,
    rimTop: Color,
    rimBottom: Color,
    glowColor: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val bg = if (active) palette.accent.copy(alpha = 0.16f) else fillColor
    val effectiveRimTop = if (active) palette.accent.copy(alpha = 0.42f) else rimTop
    val tint = if (active) palette.accent else palette.textPrimary

    Box(
        modifier = modifier
            .height(MenuRowHeight)
            .sereneTactileCapsule(
                shape = MenuItemShape,
                pressScale = 1.05f,
                maxDragDp = 6f,
                glowColor = glowColor,
                glowAlpha = 0.16f,
            )
            .sereneGlass(
                shape = MenuItemShape,
                fillColor = bg,
                rimTop = effectiveRimTop,
                rimBottom = rimBottom,
                rimWidth = 0.65.dp,
                specularTopAlpha = 0.05f,
            )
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
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(MenuIconSize),
        )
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
        targetValue = if (pressed && enabled && !reducedMotion) 1.20f else 1f,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> androidx.compose.animation.core.snap()
            pressed -> SereneMotion.TouchSpring
            else -> SereneMotion.SettleSpring
        },
        label = "navIconScale",
    )
    val pressBg by animateColorAsState(
        targetValue = if (pressed && enabled) {
            if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
        } else {
            Color.Transparent
        },
        animationSpec = if (motionMode == SereneMotionMode.OFF) {
            androidx.compose.animation.core.snap()
        } else {
            SereneMotion.ColorTween
        },
        label = "navPressBg",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(pressBg)
            .graphicsLayer { alpha = if (enabled) 1f else 0.28f }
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
            .height(20.dp)
            .background(color),
    )
}
