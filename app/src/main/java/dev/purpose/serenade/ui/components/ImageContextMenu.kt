package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import java.util.Locale

private val ImageSheetShape = RoundedCornerShape(26.dp)
private val ActionTileShape = RoundedCornerShape(16.dp)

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
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    var retainedUrl by remember { mutableStateOf(imageUrl) }
    var isRendered by remember { mutableStateOf(imageUrl != null) }
    val view = LocalView.current
    val density = LocalDensity.current
    val extraOffsetPx = with(density) { 24.dp.toPx() }
    val minDismissThresholdPx = with(density) { 56.dp.toPx() }
    val staggerOffsetPx = with(density) { 14.dp.toPx() }
    val scope = rememberCoroutineScope()
    val fallbackHeightPx = with(density) { 200.dp.toPx() }
    var sheetHeightPx by remember(fallbackHeightPx) { mutableFloatStateOf(fallbackHeightPx) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDraggingSheet by remember { androidx.compose.runtime.mutableStateOf(false) }
    val dragLiveOffsetY = remember { mutableFloatStateOf(0f) }
    val currentDragY = { if (isDraggingSheet) dragLiveOffsetY.floatValue else dragOffsetY.value }

    androidx.activity.compose.PredictiveBackHandler(enabled = imageUrl != null) { progressFlow ->
        dragOffsetY.stop()
        try {
            progressFlow.collect { event ->
                val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                dragOffsetY.snapTo(p * (sheetHeightPx * 0.35f).coerceAtLeast(48f))
            }
            onDismiss()
        } catch (_: kotlinx.coroutines.CancellationException) {
            scope.launch { dragOffsetY.animateTo(0f, SereneMotion.SettleSpring) }
        }
    }

    LaunchedEffect(imageUrl, motionMode) {
        if (imageUrl != null) {
            retainedUrl = imageUrl
            isRendered = true
            dragOffsetY.snapTo(0f)
            when (motionMode) {
                SereneMotionMode.OFF -> progress.snapTo(1f)
                SereneMotionMode.REDUCED -> progress.animateTo(1f, SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> progress.animateTo(1f, SereneMotion.SpatialSpring)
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
    val activeUrl = retainedUrl ?: return

    val sheetFill = if (palette.isDark) Color(0xF5141418) else Color(0xF7F2F2F6)
    val tileFill = if (palette.isDark) Color(0xFF232329) else Color(0xFFFFFFFF)
    val tileRimTop = if (palette.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val tileRimBottom = if (palette.isDark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.03f)
    val grabberColor = if (palette.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.18f)
    val imageLabel = stringResource(R.string.image_label)
    val displayLabel = remember(activeUrl, imageLabel) {
        if (activeUrl.startsWith("data:", ignoreCase = true)) {
            imageLabel
        } else {
            activeUrl.substringBefore('?').substringAfterLast('/').ifBlank { activeUrl.substringAfter("://") }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFactor = (1f - (currentDragY() / sheetHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
                    alpha = (progress.value * dragFactor).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = if (palette.isDark) 0.38f else 0.18f))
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
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    if (reducedMotion) {
                        alpha = progress.value.coerceIn(0f, 1f)
                        translationY = currentDragY()
                    } else {
                        val pv = progress.value.coerceIn(0f, 1f)
                        val s = 0.94f + 0.06f * pv
                        scaleX = s
                        scaleY = s
                        translationY = (sheetHeightPx + extraOffsetPx) * (1f - pv) + currentDragY()
                    }
                }
                .pointerInput(sheetHeightPx, minDismissThresholdPx) {
                    val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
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
                        onVerticalDrag = { change, amount ->
                            vt.addPosition(change.uptimeMillis, change.position)
                            val raw = dragLiveOffsetY.floatValue + amount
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
                .sereneGlass(
                    shape = ImageSheetShape,
                    fillColor = sheetFill,
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.65.dp,
                    specularTopAlpha = 0.08f,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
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
                text = displayLabel.lowercase(Locale.ROOT),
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
                val shareReveal = remember(activeUrl) { Animatable(if (motionMode != SereneMotionMode.FULL) 1f else 0f) }
                val copyReveal = remember(activeUrl) { Animatable(if (motionMode != SereneMotionMode.FULL) 1f else 0f) }
                val dlReveal = remember(activeUrl) { Animatable(if (motionMode != SereneMotionMode.FULL) 1f else 0f) }
                LaunchedEffect(activeUrl, motionMode) {
                    if (motionMode != SereneMotionMode.FULL) {
                        shareReveal.snapTo(1f); copyReveal.snapTo(1f); dlReveal.snapTo(1f)
                    } else {
                        launch { shareReveal.animateTo(1f, SereneMotion.MorphSpring) }
                        launch { delay(SereneMotion.staggerDelayMs(1).toLong()); copyReveal.animateTo(1f, SereneMotion.MorphSpring) }
                        launch { delay(SereneMotion.staggerDelayMs(2).toLong()); dlReveal.animateTo(1f, SereneMotion.MorphSpring) }
                    }
                }
                ImageActionTile(
                    icon = SerenadeIcons.Share,
                    label = stringResource(R.string.share),
                    fillColor = tileFill,
                    rimTop = tileRimTop,
                    rimBottom = tileRimBottom,
                    modifier = Modifier.weight(1f).graphicsLayer {
                        val r = shareReveal.value
                        alpha = r.coerceIn(0f, 1f)
                        if (!reducedMotion) { translationY = (1f - r) * staggerOffsetPx; val s = 0.92f + 0.08f * r; scaleX = s; scaleY = s }
                    },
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
                    modifier = Modifier.weight(1f).graphicsLayer {
                        val r = copyReveal.value
                        alpha = r.coerceIn(0f, 1f)
                        if (!reducedMotion) { translationY = (1f - r) * staggerOffsetPx; val s = 0.92f + 0.08f * r; scaleX = s; scaleY = s }
                    },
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
                    modifier = Modifier.weight(1f).graphicsLayer {
                        val r = dlReveal.value
                        alpha = r.coerceIn(0f, 1f)
                        if (!reducedMotion) { translationY = (1f - r) * staggerOffsetPx; val s = 0.92f + 0.08f * r; scaleX = s; scaleY = s }
                    },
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
            text = label.lowercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
        )
    }
}
