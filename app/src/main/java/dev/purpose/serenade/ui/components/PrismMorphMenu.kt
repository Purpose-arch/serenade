package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.launch

private val SheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val TileShape = RoundedCornerShape(16.dp)
private val PillActionShape = RoundedCornerShape(14.dp)

/**
 * Full-width symmetric bottom menu sheet rising smoothly from the bottom (~25–30% of screen height).
 *
 * - Smooth living spring enter/exit from the bottom edge (zero corner morphing).
 * - Interactive drag-to-dismiss gesture synced with scrim opacity.
 * - Balanced symmetric rows: 4 library tiles, 3 page action pills (when on a page), 4 nav controls.
 * - All labels lowercase, zero archive entry (archive lives strictly inside DepthStackTabSwitcher).
 */
@Composable
fun PrismMorphMenu(
    visible: Boolean,
    @Suppress("UNUSED_PARAMETER") anchorRect: Rect?,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    @Suppress("UNUSED_PARAMETER") isDarkModeOn: Boolean,
    isNewTab: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onToggleDesktop: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberPrefersReducedMotion()

    var isRendered by remember { mutableStateOf(visible) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    BackHandler(enabled = visible) { onDismiss() }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            isRendered = true
            dragOffsetY.snapTo(0f)
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 310f),
                )
            }
        } else if (isRendered) {
            if (reducedMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                )
            }
            dragOffsetY.snapTo(0f)
            isRendered = false
        }
    }

    if (!isRendered) return

    val sheetFill = if (palette.isDark) Color(0xF519191E) else Color(0xF7F5F5F8)
    val tileFill = if (palette.isDark) Color(0xFF25252B) else Color(0xFFFFFFFF)
    val tileBadgeFill = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val tileRimTop = if (palette.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)
    val tileRimBottom = if (palette.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
    val navBarFill = if (palette.isDark) Color(0xFF232329) else Color(0xFFFFFFFF)
    val hairlineColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }
    val grabberColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.26f)
    } else {
        Color.Black.copy(alpha = 0.20f)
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
                    specularTopAlpha = 0.10f,
                )
                .pointerInput(sheetHeightPx) {
                    detectVerticalDragGestures(
                        onDragCancel = {
                            scope.launch {
                                dragOffsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 420f))
                            }
                        },
                        onDragEnd = {
                            val threshold = (sheetHeightPx * 0.28f).coerceAtLeast(90f)
                            if (dragOffsetY.value > threshold) {
                                view.performSereneSegmentTick()
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 420f))
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val next = (dragOffsetY.value + dragAmount).coerceAtLeast(-24f)
                            val damped = if (next < 0f) next * 0.22f else next
                            change.consume()
                            scope.launch { dragOffsetY.snapTo(damped) }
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
                    .width(38.dp)
                    .height(4.dp)
                    .clip(SereneShapes.Capsule)
                    .background(grabberColor),
            )
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val inv = 1f - progress.value.coerceIn(0f, 1f)
                        translationY = inv * 24f
                        alpha = (0.35f + 0.65f * progress.value).coerceIn(0f, 1f)
                    },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Row 1: 4 symmetrical frosted glass library tiles with circular icon badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SheetGridTile(
                        label = stringResource(R.string.tabs),
                        icon = SerenadeIcons.Copy,
                        fillColor = tileFill,
                        badgeFill = tileBadgeFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenTabs,
                    )
                    SheetGridTile(
                        label = stringResource(R.string.bookmarks),
                        icon = SerenadeIcons.Bookmark,
                        fillColor = tileFill,
                        badgeFill = tileBadgeFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenBookmarks,
                    )
                    SheetGridTile(
                        label = stringResource(R.string.history),
                        icon = SerenadeIcons.History,
                        fillColor = tileFill,
                        badgeFill = tileBadgeFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenHistory,
                    )
                    SheetGridTile(
                        label = stringResource(R.string.downloads),
                        icon = SerenadeIcons.Downloads,
                        fillColor = tileFill,
                        badgeFill = tileBadgeFill,
                        rimTop = tileRimTop,
                        rimBottom = tileRimBottom,
                        glowColor = adaptiveGlow,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDownloads,
                    )
                }

                // Row 2: 3 symmetrical page action pills (only on a webpage)
                if (!isNewTab) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SheetActionPill(
                            label = stringResource(
                                if (isBookmarked) R.string.remove_from_bookmarks else R.string.add_to_bookmarks,
                            ),
                            icon = if (isBookmarked) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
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
                        )
                        SheetActionPill(
                            label = stringResource(R.string.desktop_site),
                            icon = SerenadeIcons.Desktop,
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
                        SheetActionPill(
                            label = stringResource(R.string.share),
                            icon = SerenadeIcons.Share,
                            active = false,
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

                // Row 3: 4 symmetrical navigation controls inside a floating glass capsule
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = navBarFill,
                            rimTop = tileRimTop,
                            rimBottom = tileRimBottom,
                            rimWidth = 0.65.dp,
                            specularTopAlpha = 0.06f,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SheetNavButton(
                        icon = SerenadeIcons.Back,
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
                        enabled = !isNewTab,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performSereneSegmentTick()
                            onReload()
                            onDismiss()
                        },
                    )
                    SheetHairlineDivider(hairlineColor)
                    SheetNavButton(
                        icon = SerenadeIcons.Settings,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performSereneSegmentTick()
                            onOpenSettings()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetGridTile(
    label: String,
    icon: ImageVector,
    fillColor: Color,
    badgeFill: Color,
    rimTop: Color,
    rimBottom: Color,
    glowColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .height(82.dp)
            .sereneTactileCapsule(shape = shape, pressScale = 1.05f, maxDragDp = 6f, glowColor = glowColor, glowAlpha = 0.18f)
            .sereneGlass(
                shape = shape,
                fillColor = fillColor,
                rimTop = rimTop,
                rimBottom = rimBottom,
                rimWidth = 0.65.dp,
                specularTopAlpha = 0.06f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
            )
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(SereneShapes.Capsule)
                .background(badgeFill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label.lowercase(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetActionPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    fillColor: Color,
    rimTop: Color,
    rimBottom: Color,
    glowColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val bg = if (active) palette.accent.copy(alpha = 0.18f) else fillColor
    val effectiveRimTop = if (active) palette.accent.copy(alpha = 0.42f) else rimTop
    val tint = if (active) palette.accent else palette.textPrimary
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .height(64.dp)
            .sereneTactileCapsule(shape = shape, pressScale = 1.04f, maxDragDp = 6f, glowColor = glowColor, glowAlpha = 0.18f)
            .sereneGlass(
                shape = shape,
                fillColor = bg,
                rimTop = effectiveRimTop,
                rimBottom = rimBottom,
                rimWidth = 0.65.dp,
                specularTopAlpha = 0.05f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label.lowercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (active) tint else palette.textPrimary.copy(alpha = 0.80f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SheetNavButton(
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val reducedMotion = rememberPrefersReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 1.22f else 1f,
        animationSpec = if (pressed) {
            spring(dampingRatio = 0.72f, stiffness = 560f)
        } else {
            spring(dampingRatio = 0.62f, stiffness = 320f)
        },
        label = "navIconScale",
    )
    val highlight = if (pressed && enabled) {
        if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    } else {
        Color.Transparent
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(highlight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.30f }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier
                .size(20.dp)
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
            .height(22.dp)
            .background(color),
    )
}
