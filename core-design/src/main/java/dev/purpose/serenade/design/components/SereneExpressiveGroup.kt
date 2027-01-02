package dev.purpose.serenade.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneRowSurface
import java.util.Locale

private val IosGroupShape = RoundedCornerShape(24.dp)

@Composable
fun SereneIosNavBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String = "back",
    showDivider: Boolean = false,
    backgroundColor: Color = LocalSerenePalette.current.background,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val navDividerColor by animateColorAsState(
        targetValue = if (showDivider) {
            if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.8f)
        } else {
            Color.Transparent
        },
        animationSpec = SereneMotion.ColorTween,
        label = "iosNavDivider",
    )
    val navBgColor by animateColorAsState(
        targetValue = if (showDivider) palette.surfaceGlass else backgroundColor,
        animationSpec = SereneMotion.ColorTween,
        label = "iosNavBg",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(navBgColor)
            .statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .sereneTactileCapsule(shape = RoundedCornerShape(8.dp), pressScale = 1.08f, maxDragDp = 4f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            view.performSereneSegmentTick()
                            onBack()
                        },
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = SerenadeIcons.Back,
                    contentDescription = backLabel.lowercase(Locale.getDefault()),
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = backLabel.lowercase(Locale.getDefault()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.accent,
                )
            }

            Text(
                text = title.lowercase(Locale.getDefault()),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 88.dp),
            )

            if (trailing != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailing()
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(navDividerColor),
        )
    }
}

@Composable
fun SereneSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    Text(
        text = title.lowercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
        color = palette.textSecondary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp, top = 6.dp),
    )
}

@Composable
fun SereneSectionFooter(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    Text(
        text = text.lowercase(Locale.getDefault()),
        style = MaterialTheme.typography.bodySmall,
        color = palette.textSecondary.copy(alpha = 0.85f),
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
    )
}

/**
 * Inset-grouped card container (`24.dp` corner radius).
 */
@Composable
fun SereneInsetGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalSerenePalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(IosGroupShape)
            .background(palette.surfaceRow, IosGroupShape),
        content = content,
    )
}

@Composable
fun SereneInsetDivider(
    startIndent: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val dividerColor = if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.72f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(dividerColor),
    )
}

@Composable
fun SereneInsetRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlightColor by animateColorAsState(
        targetValue = if (pressed && onClick != null) {
            if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
        } else {
            Color.Transparent
        },
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
        label = "rowHighlight",
    )
    val rowScale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && motionMode == SereneMotionMode.FULL) 0.988f else 1f,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> snap()
            pressed -> SereneMotion.TouchSpring
            else -> SereneMotion.SettleSpring
        },
        label = "insetRowScale",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
            }
            .background(highlightColor)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics { role = Role.Button }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onClick()
                            },
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.lowercase(Locale.getDefault()),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor ?: palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle.lowercase(Locale.getDefault()),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SereneGroupRow(
    index: Int,
    count: Int,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = SereneShapes.expressiveGroupShape(index = index, count = count)
    val rowFill by animateColorAsState(
        targetValue = if (pressed && onClick != null) {
            if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
        } else {
            palette.surfaceRow
        },
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
        label = "groupRowFill",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SereneTokens.RowMinHeight)
            .then(
                if (onClick != null) {
                    Modifier.sereneTactileCapsule(
                        shape = shape,
                        pressScale = 1.015f,
                        maxDragDp = 3f,
                    )
                } else {
                    Modifier
                },
            )
            .sereneRowSurface(
                shape = shape,
                fillColor = rowFill,
                borderColor = palette.rimTop.copy(alpha = 0.25f),
                borderWidth = 0.5.dp,
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics { role = Role.Button }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onClick()
                            },
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SereneTokens.RowPaddingH, vertical = SereneTokens.RowPaddingV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
