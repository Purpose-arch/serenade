package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.PrismPopupPhysics
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Analytic liquid-droplet menu popover (`⋯`):
 * - Opens by morphing smoothly out of the `⋯` circle's `boundsInRoot()`.
 * - Waits for layout measurement so there is zero frame-1 jump from `(0, 0)`.
 * - Closes by retracting smoothly back into the `⋯` circle before unmounting.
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
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShare: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val density = LocalDensity.current.density
    var isRendered by remember { mutableStateOf(visible) }
    var isClosing by remember { mutableStateOf(false) }
    var animTimeS by remember { mutableDoubleStateOf(0.0) }
    var hasMeasuredCard by remember { mutableStateOf(false) }
    var cardRect by remember { mutableStateOf(Rect(0f, 0f, 248f * density, 420f * density)) }
    var lastOpenFrame by remember { mutableStateOf<PrismPopupPhysics.MorphFrameState?>(null) }

    BackHandler(enabled = visible) {
        onDismiss()
    }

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
    val cardRadiusPx = 22f * density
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
    val morphShape = RoundedCornerShape(
        (frame.radiusPx / density).coerceIn(14f, 28f).dp,
    )

    val screenHeightPx = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * density
    val anchorAtBottom = anchorRect != null && anchorRect.center.y > screenHeightPx * 0.5f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = if (hasMeasuredCard) frame.scrimAlpha.coerceIn(0f, 1f) else 0f }
            .background(Color.Black.copy(alpha = 0.34f))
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
                        Modifier
                            .padding(bottom = 80.dp, end = 12.dp)
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .padding(top = 56.dp, end = 12.dp)
                    },
                )
                .width(248.dp)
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
                    scaleX = (frame.platter.width / safeCardW).coerceIn(0.16f, 1.06f)
                    scaleY = (frame.platter.height / safeCardH).coerceIn(0.16f, 1.06f)
                    alpha = frame.fillAlpha.coerceIn(0f, 1f)
                    shadowElevation = 24f * density
                    shape = morphShape
                    clip = true
                }
                .sereneGlass(
                    shape = morphShape,
                    fillColor = palette.surfaceElevated.copy(alpha = 0.96f),
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.75.dp,
                    specularTopAlpha = 0.08f,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 10.dp, horizontal = 10.dp),
        ) {
            val staggerDir = if (anchorAtBottom) 1f else -1f
            Column(
                modifier = Modifier.graphicsLayer {
                    val settled = frame.progress.coerceIn(0.0, 1.0).toFloat()
                    alpha = if (hasMeasuredCard) frame.contentAlpha.coerceIn(0f, 1f) else 0f
                    translationY = (1f - settled) * 10f * density * staggerDir
                    val innerScale = frame.contentScale.coerceIn(0.88f, 1.03f)
                    scaleX = innerScale
                    scaleY = innerScale
                },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PrismIconAction(SerenadeIcons.Back, canGoBack, Modifier.weight(1f)) {
                        onBack()
                        onDismiss()
                    }
                    PrismIconAction(SerenadeIcons.Forward, canGoForward, Modifier.weight(1f)) {
                        onForward()
                        onDismiss()
                    }
                    PrismIconAction(SerenadeIcons.Reload, true, Modifier.weight(1f)) {
                        onReload()
                        onDismiss()
                    }
                    PrismIconAction(
                        icon = if (isBookmarked) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        active = isBookmarked,
                    ) {
                        onToggleBookmark()
                        onDismiss()
                    }
                }

                Spacer(Modifier.height(6.dp))

                PrismMenuRow(SerenadeIcons.Copy, stringResource(R.string.tabs)) {
                    onOpenTabs()
                }
                PrismMenuRow(SerenadeIcons.Share, stringResource(R.string.share)) {
                    onShare()
                    onDismiss()
                }
                PrismMenuRow(
                    SerenadeIcons.Desktop,
                    stringResource(R.string.desktop_site),
                    checked = isDesktopMode,
                ) {
                    onToggleDesktop()
                    onDismiss()
                }
                PrismMenuRow(
                    SerenadeIcons.DarkMode,
                    stringResource(R.string.dark_mode),
                    checked = isDarkModeOn,
                ) {
                    onToggleDarkMode()
                    onDismiss()
                }

                Spacer(Modifier.height(2.dp))

                PrismMenuRow(SerenadeIcons.Bookmark, stringResource(R.string.bookmarks)) {
                    onOpenBookmarks()
                }
                PrismMenuRow(SerenadeIcons.History, stringResource(R.string.history)) {
                    onOpenHistory()
                }
                PrismMenuRow(SerenadeIcons.Downloads, stringResource(R.string.downloads)) {
                    onOpenDownloads()
                }
                PrismMenuRow(SerenadeIcons.Settings, stringResource(R.string.settings)) {
                    onOpenSettings()
                }
            }
        }
    }
}

@Composable
private fun PrismIconAction(
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    Box(
        modifier = modifier
            .height(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .sereneTactileCapsule(enabled = enabled, shape = SereneShapes.Inner, pressScale = 1.05f)
            .background(
                color = if (active) palette.accentSoft else palette.surfaceSubtle.copy(alpha = 0.72f),
                shape = SereneShapes.Inner,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) palette.accent else palette.textPrimary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun PrismMenuRow(
    icon: ImageVector,
    label: String,
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .sereneTactileCapsule(shape = SereneShapes.Inner, pressScale = 1.02f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked == true) palette.accent else palette.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label.lowercase(),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (checked != null) {
            Icon(
                imageVector = SerenadeIcons.Check,
                contentDescription = null,
                tint = if (checked) palette.accent else Color.Transparent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
