package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Menu popover (`⋯`) with FlClash droplet/spring enter & exit transitions.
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
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(SereneMotion.OVERLAY_FADE_MS, easing = SereneMotion.EaseOut)),
            exit = fadeOut(tween(SereneMotion.STATE_DURATION_MS, easing = SereneMotion.EaseInCubic)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 56.dp, end = 12.dp),
            enter = scaleIn(
                animationSpec = SereneMotion.SearchOpenSpring,
                initialScale = 0.72f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
            ) + fadeIn(
                animationSpec = tween(SereneMotion.STATE_DURATION_MS, easing = SereneMotion.EaseOut),
            ),
            exit = scaleOut(
                animationSpec = SereneMotion.SearchCloseSpring,
                targetScale = 0.78f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
            ) + fadeOut(
                animationSpec = tween(SereneMotion.STATE_DURATION_MS, easing = SereneMotion.EaseInCubic),
            ),
        ) {
            Box(
                modifier = Modifier
                    .width(248.dp)
                    .sereneGlass(
                        shape = SereneShapes.Outer,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.94f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.8.dp,
                        specularTopAlpha = 0.12f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
