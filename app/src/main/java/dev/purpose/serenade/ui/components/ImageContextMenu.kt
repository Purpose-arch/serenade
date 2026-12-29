package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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

private val ImageSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val ActionTileShape = RoundedCornerShape(18.dp)

/**
 * Minimal Liquid Glass bottom sheet triggered on image long-press:
 * Share, Copy, Download.
 */
@Composable
fun ImageContextMenu(
    imageUrl: String?,
    onDismiss: () -> Unit,
    onShare: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDownload: (String) -> Unit,
) {
    val palette = LocalSerenePalette.current
    val reducedMotion = rememberPrefersReducedMotion()
    var retainedUrl by remember { mutableStateOf(imageUrl) }
    var isRendered by remember { mutableStateOf(imageUrl != null) }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }

    BackHandler(enabled = imageUrl != null) { onDismiss() }

    LaunchedEffect(imageUrl, reducedMotion) {
        if (imageUrl != null) {
            retainedUrl = imageUrl
            isRendered = true
            dragOffsetY.snapTo(0f)
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 330f))
            }
        } else if (isRendered) {
            if (reducedMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 420f))
            }
            dragOffsetY.snapTo(0f)
            isRendered = false
        }
    }

    if (!isRendered) return
    val activeUrl = retainedUrl ?: return

    val sheetFill = if (palette.isDark) Color(0xF5141418) else Color(0xF7F2F2F6)
    val tileFill = if (palette.isDark) Color(0xFF232329) else Color(0xFFFFFFFF)
    val tileRimTop = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val tileRimBottom = if (palette.isDark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.03f)
    val grabberColor = if (palette.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.18f)
    val displayLabel = remember(activeUrl) {
        if (activeUrl.startsWith("data:", ignoreCase = true)) {
            "image"
        } else {
            activeUrl.substringBefore('?').substringAfterLast('/').ifBlank { activeUrl.substringAfter("://") }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer { translationY = sheetHeightPx * (1f - progress.value) + dragOffsetY.value }
                .pointerInput(sheetHeightPx) {
                    detectVerticalDragGestures(
                        onDragCancel = {
                            scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                        },
                        onDragEnd = {
                            val threshold = (sheetHeightPx * 0.28f).coerceAtLeast(72f)
                            if (dragOffsetY.value > threshold) {
                                view.performSereneSegmentTick()
                                onDismiss()
                            } else {
                                scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                            }
                        },
                        onVerticalDrag = { change, amount ->
                            val next = (dragOffsetY.value + amount).coerceAtLeast(-20f)
                            val damped = if (next < 0f) next * 0.2f else next
                            change.consume()
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(damped) }
                        },
                    )
                }
                .sereneGlass(
                    shape = ImageSheetShape,
                    fillColor = sheetFill,
                    rimTop = palette.rimTop,
                    rimBottom = Color.Transparent,
                    rimWidth = 0.8.dp,
                    specularTopAlpha = 0.08f,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(SereneShapes.Capsule)
                    .background(grabberColor),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = displayLabel.lowercase(),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageActionTile(
                    icon = SerenadeIcons.Share,
                    label = stringResource(R.string.share),
                    fillColor = tileFill,
                    rimTop = tileRimTop,
                    rimBottom = tileRimBottom,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onShare(activeUrl)
                        onDismiss()
                    },
                )
                ImageActionTile(
                    icon = SerenadeIcons.Copy,
                    label = stringResource(R.string.copy),
                    fillColor = tileFill,
                    rimTop = tileRimTop,
                    rimBottom = tileRimBottom,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCopy(activeUrl)
                        onDismiss()
                    },
                )
                ImageActionTile(
                    icon = SerenadeIcons.Downloads,
                    label = stringResource(R.string.download),
                    fillColor = tileFill,
                    rimTop = tileRimTop,
                    rimBottom = tileRimBottom,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDownload(activeUrl)
                        onDismiss()
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ImageActionTile(
    icon: ImageVector,
    label: String,
    fillColor: Color,
    rimTop: Color,
    rimBottom: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    Column(
        modifier = modifier
            .height(74.dp)
            .sereneTactileCapsule(
                shape = ActionTileShape,
                pressScale = 1.05f,
                maxDragDp = 6f,
                glowColor = if (palette.isDark) Color.White else Color.Black,
                glowAlpha = 0.14f,
            )
            .sereneGlass(
                shape = ActionTileShape,
                fillColor = fillColor,
                rimTop = rimTop,
                rimBottom = rimBottom,
                rimWidth = 0.65.dp,
                specularTopAlpha = 0.05f,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.textPrimary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label.lowercase(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
        )
    }
}
