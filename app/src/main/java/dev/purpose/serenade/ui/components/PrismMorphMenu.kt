package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.PrismPopupPhysics
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Clean context menu popover (`⋯`) morphing out of the menu button:
 * - Light hairline dividers only (zero heavy dark section breaks).
 * - Localized bookmark labels (`add_to_bookmarks` / `remove_from_bookmarks`).
 * - Share sits as a dedicated row above the bottom action bar.
 * - Bottom 4-action horizontal bar: Back, Forward, Reload, Settings.
 */
@Composable
fun PrismMorphMenu(
    visible: Boolean,
    anchorRect: Rect?,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    isDarkModeOn: Boolean,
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
    val density = LocalDensity.current.density
    val view = LocalView.current
    var isRendered by remember { mutableStateOf(visible) }
    var isClosing by remember { mutableStateOf(false) }
    var animTimeS by remember { mutableDoubleStateOf(0.0) }
    var hasMeasuredCard by remember { mutableStateOf(false) }
    var cardRect by remember { mutableStateOf(Rect(0f, 0f, 256f * density, 380f * density)) }
    var lastOpenFrame by remember { mutableStateOf<PrismPopupPhysics.MorphFrameState?>(null) }

    BackHandler(enabled = visible) { onDismiss() }

    LaunchedEffect(visible) {
        if (visible) {
            isRendered = true
            isClosing = false
            hasMeasuredCard = false
            animTimeS = 0.0
            withFrameNanos { }
            val startNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val elapsed = (now - startNanos) / 1_000_000_000.0
                animTimeS = elapsed
                if (elapsed >= PrismPopupPhysics.OPEN_DURATION_S + 0.14) break
            }
        } else if (isRendered) {
            isClosing = true
            animTimeS = 0.0
            val startNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val elapsed = (now - startNanos) / 1_000_000_000.0
                animTimeS = elapsed
                if (elapsed >= PrismPopupPhysics.DISMISS_DURATION_S + 0.06) break
            }
            isRendered = false
            isClosing = false
            hasMeasuredCard = false
            lastOpenFrame = null
        }
    }

    if (!isRendered) return

    val palette = LocalSerenePalette.current
    val cardRadiusPx = 16f * density
    val frame = if (!isClosing) {
        PrismPopupPhysics.computeOpenFrame(
            timeS = animTimeS,
            card = cardRect,
            anchor = anchorRect,
            cardRadiusPx = cardRadiusPx,
            density = density,
        ).also { lastOpenFrame = it }
    } else {
        PrismPopupPhysics.computeReturnFrame(
            timeS = animTimeS,
            card = cardRect,
            anchor = anchorRect,
            cardRadiusPx = cardRadiusPx,
            density = density,
            startOpening = lastOpenFrame,
        )
    }

    val safeCardW = cardRect.width.coerceAtLeast(1f)
    val safeCardH = cardRect.height.coerceAtLeast(1f)
    val morphShape = RoundedCornerShape((frame.radiusPx / density).coerceIn(14f, 24f).dp)
    val screenHeightPx = LocalConfiguration.current.screenHeightDp * density
    val anchorAtBottom = anchorRect != null && anchorRect.center.y > screenHeightPx * 0.5f

    val hairlineColor = if (palette.isDark) {
        Color.White.copy(alpha = 0.075f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }
    val menuFill = if (palette.isDark) {
        Color(0xF2252529)
    } else {
        Color(0xF5F7F7FA)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (hasMeasuredCard) frame.scrimAlpha.coerceIn(0f, 1f) else 0f }
            .background(Color.Black.copy(alpha = 0.24f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Box(
            modifier = Modifier
                .align(if (anchorAtBottom) Alignment.BottomEnd else Alignment.TopEnd)
                .then(
                    if (anchorAtBottom) {
                        Modifier.padding(bottom = 78.dp, end = 12.dp)
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .padding(top = 56.dp, end = 12.dp)
                    },
                )
                .width(252.dp)
                .onGloballyPositioned { coords ->
                    val b = coords.localToRoot(Offset.Zero)
                    cardRect = Rect(
                        left = b.x,
                        top = b.y,
                        right = b.x + coords.size.width,
                        bottom = b.y + coords.size.height,
                    )
                    hasMeasuredCard = true
                }
                .graphicsLayer {
                    if (!hasMeasuredCard) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    translationX = frame.platter.center.x - cardRect.center.x
                    translationY = frame.platter.center.y - cardRect.center.y
                    scaleX = (frame.platter.width / safeCardW).coerceIn(0.18f, 1.05f)
                    scaleY = (frame.platter.height / safeCardH).coerceIn(0.18f, 1.05f)
                    alpha = frame.fillAlpha.coerceIn(0f, 1f)
                    shadowElevation = 28f * density
                    shape = morphShape
                    clip = true
                }
                .sereneGlass(
                    shape = morphShape,
                    fillColor = menuFill,
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.6.dp,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val settled = frame.progress.coerceIn(0.0, 1.0).toFloat()
                        alpha = if (hasMeasuredCard) frame.contentAlpha.coerceIn(0f, 1f) else 0f
                        val innerScale = frame.contentScale.coerceIn(0.95f, 1.02f)
                        scaleX = innerScale
                        scaleY = innerScale
                        translationY = (1f - settled) * 8f * density * (if (anchorAtBottom) 1f else -1f)
                    },
            ) {
                // Page actions
                if (!isNewTab) {
                    IosMenuRow(
                        label = stringResource(
                            if (isBookmarked) R.string.remove_from_bookmarks else R.string.add_to_bookmarks,
                        ),
                        icon = if (isBookmarked) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
                        tint = if (isBookmarked) palette.accent else palette.textPrimary,
                        onClick = {
                            onToggleBookmark()
                            onDismiss()
                        },
                    )
                    MenuHairline(hairlineColor)
                    IosMenuRow(
                        label = stringResource(R.string.desktop_site),
                        icon = SerenadeIcons.Desktop,
                        checked = isDesktopMode,
                        onClick = {
                            onToggleDesktop()
                            onDismiss()
                        },
                    )
                    MenuHairline(hairlineColor)
                }

                // Library
                IosMenuRow(
                    label = stringResource(R.string.tabs),
                    icon = SerenadeIcons.Copy,
                    onClick = onOpenTabs,
                )
                MenuHairline(hairlineColor)
                IosMenuRow(
                    label = stringResource(R.string.bookmarks),
                    icon = SerenadeIcons.Bookmark,
                    onClick = onOpenBookmarks,
                )
                MenuHairline(hairlineColor)
                IosMenuRow(
                    label = stringResource(R.string.history),
                    icon = SerenadeIcons.History,
                    onClick = onOpenHistory,
                )
                MenuHairline(hairlineColor)
                IosMenuRow(
                    label = stringResource(R.string.downloads),
                    icon = SerenadeIcons.Downloads,
                    onClick = onOpenDownloads,
                )

                // Dedicated Share row above the bottom action bar
                if (!isNewTab) {
                    MenuHairline(hairlineColor)
                    IosMenuRow(
                        label = stringResource(R.string.share),
                        icon = SerenadeIcons.Share,
                        onClick = {
                            onShare()
                            onDismiss()
                        },
                    )
                }

                MenuHairline(hairlineColor)

                // Bottom 4-action horizontal bar: Back, Forward, Reload, Settings
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MenuBarAction(
                        icon = SerenadeIcons.Back,
                        enabled = canGoBack,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performSereneSegmentTick()
                            onBack()
                            onDismiss()
                        },
                    )
                    MenuVerticalDivider(hairlineColor)
                    MenuBarAction(
                        icon = SerenadeIcons.Forward,
                        enabled = canGoForward,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performSereneSegmentTick()
                            onForward()
                            onDismiss()
                        },
                    )
                    MenuVerticalDivider(hairlineColor)
                    MenuBarAction(
                        icon = SerenadeIcons.Reload,
                        enabled = !isNewTab,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            view.performSereneSegmentTick()
                            onReload()
                            onDismiss()
                        },
                    )
                    MenuVerticalDivider(hairlineColor)
                    MenuBarAction(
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
private fun MenuBarAction(
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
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
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun IosMenuRow(
    label: String,
    icon: ImageVector,
    tint: Color = LocalSerenePalette.current.textPrimary,
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlight = if (pressed) {
        if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(highlight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.lowercase(),
            style = MaterialTheme.typography.bodyMedium,
            color = if (checked == true) palette.accent else palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (checked == true) {
            Icon(
                imageVector = SerenadeIcons.Check,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked == true) palette.accent else tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun MenuHairline(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(0.5.dp)
            .background(color),
    )
}

@Composable
private fun MenuVerticalDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(22.dp)
            .background(color),
    )
}
