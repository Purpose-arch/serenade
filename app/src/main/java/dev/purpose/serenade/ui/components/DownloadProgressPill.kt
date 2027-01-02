package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.design.components.SereneDigitCounter
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneDownloadDone
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.Locale

/**
 * Floating Liquid Glass download progress pill with smooth morph enter,
 * interpolated circular progress ring, `loading → done / error` checkmark transition
 * (`performSereneDownloadDone()`), and swipe-down hide gesture.
 */
@Composable
fun DownloadProgressPillHost(
    activeDownloads: List<DownloadEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()
    val primary = activeDownloads.firstOrNull()
    var dismissedId by remember { mutableStateOf<Long?>(null) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDraggingPill by remember { mutableStateOf(false) }
    val dragLiveOffsetY = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val currentDragY = { if (isDraggingPill) dragLiveOffsetY.floatValue else dragOffsetY.value }
    val dismissThresholdPx = with(density) { 36.dp.toPx() }

    LaunchedEffect(primary?.id) {
        if (primary?.id != dismissedId) {
            dismissedId = null
            dragOffsetY.snapTo(0f)
        }
    }

    val isDone = primary?.status?.equals("COMPLETED", ignoreCase = true) == true ||
        primary?.status?.equals("DONE", ignoreCase = true) == true
    val isFailed = primary?.status?.equals("FAILED", ignoreCase = true) == true ||
        primary?.status?.equals("ERROR", ignoreCase = true) == true

    LaunchedEffect(primary?.id, isDone) {
        if (primary != null && isDone) {
            view.performSereneDownloadDone()
        }
    }

    val hasTotal = primary != null && primary.totalBytes > 0L
    val rawProgress = when {
        isDone -> 1f
        primary != null && primary.totalBytes > 0L -> (primary.downloadedBytes.toFloat() / primary.totalBytes.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val smoothProgressState = animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (motionMode == SereneMotionMode.FULL) {
            SereneMotion.TouchSpring
        } else {
            SereneMotion.modeAwareFade(motionMode)
        },
        label = "downloadPillProgress",
    )

    val visible = primary != null && primary.id != dismissedId

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = when (motionMode) {
                SereneMotionMode.OFF -> fadeIn(tween(0))
                SereneMotionMode.REDUCED -> fadeIn(SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> fadeIn(SereneMotion.MorphSpring) +
                    scaleIn(initialScale = 0.35f, animationSpec = SereneMotion.MorphSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.SearchOpenOffsetSpring,
                        initialOffsetY = { it },
                    )
            },
            exit = when (motionMode) {
                SereneMotionMode.OFF -> fadeOut(tween(0))
                SereneMotionMode.REDUCED -> fadeOut(SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> fadeOut(SereneMotion.SettleSpring) +
                    scaleOut(targetScale = 0.90f, animationSpec = SereneMotion.SettleSpring) +
                    slideOutVertically(
                        animationSpec = SereneMotion.SearchCloseOffsetSpring,
                        targetOffsetY = { it },
                    )
            },
        ) {
            val item = primary ?: return@AnimatedVisibility
            val extraCount = (activeDownloads.size - 1).coerceAtLeast(0)
            val percentText = when {
                isDone -> "done"
                isFailed -> "error"
                hasTotal -> "${(rawProgress * 100f).roundToInt().coerceIn(0, 100)}%"
                else -> "..."
            }
            val bytesText = when {
                isDone -> formatShortBytes(item.totalBytes.coerceAtLeast(item.downloadedBytes))
                isFailed -> "tap to retry"
                item.totalBytes > 0L -> "${formatShortBytes(item.downloadedBytes)} / ${formatShortBytes(item.totalBytes)}"
                item.downloadedBytes > 0L -> formatShortBytes(item.downloadedBytes)
                else -> "preparing..."
            }
            val ringColor = when {
                isFailed -> palette.danger
                isDone -> palette.success
                else -> palette.accent
            }

            Column(
                modifier = Modifier
                    .widthIn(min = 216.dp, max = 320.dp)
                    .graphicsLayer {
                        val oy = currentDragY()
                        translationY = oy
                        val fade = (oy / (dismissThresholdPx * 2.5f)).coerceIn(0f, 1f)
                        alpha = 1f - fade * 0.65f
                    }
                    .pointerInput(item.id, dismissThresholdPx) {
                        val vt = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                vt.resetTracking()
                                dragLiveOffsetY.floatValue = currentDragY()
                                isDraggingPill = true
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.stop() }
                            },
                            onDragCancel = {
                                val current = dragLiveOffsetY.floatValue
                                isDraggingPill = false
                                scope.launch {
                                    dragOffsetY.snapTo(current)
                                    dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                                }
                            },
                            onDragEnd = {
                                val vy = vt.calculateVelocity().y
                                val current = dragLiveOffsetY.floatValue
                                isDraggingPill = false
                                val projected = current + vy * 0.12f
                                if (projected >= dismissThresholdPx) {
                                    view.performSereneSegmentTick()
                                    dismissedId = item.id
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
                                    -SereneDockPhysics.rubberBand(-raw, 18f * density.density)
                                } else {
                                    raw
                                }
                                change.consume()
                                dragLiveOffsetY.floatValue = damped
                            },
                        )
                    }
                    .shadow(
                        elevation = 12.dp,
                        shape = SereneShapes.Capsule,
                        ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.28f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.28f else 0.14f),
                    )
                    .sereneTactileCapsule(
                        shape = SereneShapes.Capsule,
                        pressScale = 1.03f,
                        maxDragDp = 4f,
                    )
                    .clip(SereneShapes.Capsule)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.96f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.7.dp,
                        specularTopAlpha = 0.10f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            view.performSereneSegmentTick()
                            onClick()
                        },
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val trackColor = palette.textSecondary.copy(alpha = 0.22f)
                        AnimatedContent(
                            targetState = when {
                                isDone -> "done"
                                isFailed -> "failed"
                                hasTotal -> "progress"
                                else -> "indeterminate"
                            },
                            transitionSpec = {
                                (fadeIn(SereneMotion.modeAwareFade(motionMode)) +
                                    scaleIn(initialScale = 0.72f, animationSpec = SereneMotion.TouchSpring))
                                    .togetherWith(
                                        fadeOut(SereneMotion.modeAwareFade(motionMode)) +
                                            scaleOut(targetScale = 0.72f, animationSpec = SereneMotion.SettleSpring),
                                    )
                            },
                            label = "downloadStatusIcon",
                        ) { state ->
                            when (state) {
                                "done" -> {
                                    val checkDraw = remember { Animatable(if (motionMode == SereneMotionMode.FULL) 0f else 1f) }
                                    LaunchedEffect(Unit) {
                                        if (motionMode == SereneMotionMode.FULL) {
                                            checkDraw.animateTo(1f, SereneMotion.MorphSpring)
                                        }
                                    }
                                    val fullPath = remember { Path() }
                                    val segPath = remember { Path() }
                                    val measure = remember { androidx.compose.ui.graphics.PathMeasure() }
                                    Canvas(modifier = Modifier.size(24.dp)) {
                                        val strokeW = 2.4.dp.toPx()
                                        fullPath.reset()
                                        fullPath.moveTo(size.width * 0.22f, size.height * 0.52f)
                                        fullPath.lineTo(size.width * 0.42f, size.height * 0.72f)
                                        fullPath.lineTo(size.width * 0.78f, size.height * 0.30f)
                                        measure.setPath(fullPath, false)
                                        segPath.reset()
                                        measure.getSegment(0f, measure.length * checkDraw.value.coerceIn(0f, 1f), segPath, true)
                                        drawPath(
                                            path = segPath,
                                            color = ringColor,
                                            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                    }
                                }
                                "failed" -> {
                                    val crossDraw = remember { Animatable(if (motionMode == SereneMotionMode.FULL) 0f else 1f) }
                                    LaunchedEffect(Unit) {
                                        if (motionMode == SereneMotionMode.FULL) {
                                            crossDraw.animateTo(1f, SereneMotion.MorphSpring)
                                        }
                                    }
                                    val stroke1 = remember { Path() }
                                    val stroke2 = remember { Path() }
                                    val seg = remember { Path() }
                                    val measure = remember { androidx.compose.ui.graphics.PathMeasure() }
                                    Canvas(modifier = Modifier.size(22.dp)) {
                                        val strokeW = 2.4.dp.toPx()
                                        val t = crossDraw.value.coerceIn(0f, 1f)
                                        val t1 = (t * 2f).coerceIn(0f, 1f)
                                        val t2 = ((t - 0.5f) * 2f).coerceIn(0f, 1f)
                                        if (t1 > 0f) {
                                            stroke1.reset()
                                            stroke1.moveTo(size.width * 0.28f, size.height * 0.28f)
                                            stroke1.lineTo(size.width * 0.72f, size.height * 0.72f)
                                            measure.setPath(stroke1, false)
                                            seg.reset()
                                            measure.getSegment(0f, measure.length * t1, seg, true)
                                            drawPath(
                                                path = seg,
                                                color = ringColor,
                                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                            )
                                        }
                                        if (t2 > 0f) {
                                            stroke2.reset()
                                            stroke2.moveTo(size.width * 0.72f, size.height * 0.28f)
                                            stroke2.lineTo(size.width * 0.28f, size.height * 0.72f)
                                            measure.setPath(stroke2, false)
                                            seg.reset()
                                            measure.getSegment(0f, measure.length * t2, seg, true)
                                            drawPath(
                                                path = seg,
                                                color = ringColor,
                                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                            )
                                        }
                                    }
                                }
                                "progress" -> Canvas(modifier = Modifier.size(26.dp)) {
                                    val strokeW = 2.6.dp.toPx()
                                    drawCircle(
                                        color = trackColor,
                                        style = Stroke(width = strokeW),
                                    )
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = (smoothProgressState.value * 360f).coerceIn(0f, 360f),
                                        useCenter = false,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                    )
                                }
                                else -> IndeterminateDownloadRing(
                                    trackColor = trackColor,
                                    arcColor = ringColor,
                                    animate = motionMode == SereneMotionMode.FULL,
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = item.fileName.lowercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = bytesText,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = extraCount > 0,
                            enter = fadeIn(SereneMotion.modeAwareFade(motionMode, 140)) +
                                scaleIn(initialScale = 0.72f, animationSpec = SereneMotion.TouchSpring),
                            exit = fadeOut(SereneMotion.modeAwareFade(motionMode, 100)) +
                                scaleOut(targetScale = 0.72f, animationSpec = SereneMotion.SettleSpring),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(SereneShapes.Capsule)
                                    .background(palette.accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "+$extraCount",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.accent,
                                )
                            }
                        }
                        if (!isDone && !isFailed && hasTotal) {
                            SereneDigitCounter(
                                count = (rawProgress * 100f).roundToInt().coerceIn(0, 100),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ringColor,
                                formatter = { "$it%" },
                            )
                        } else {
                            Text(
                                text = percentText,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ringColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IndeterminateDownloadRing(
    trackColor: Color,
    arcColor: Color,
    animate: Boolean,
) {
    val spinAngleState = if (animate) {
        val infinite = rememberInfiniteTransition(label = "downloadPillSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "downloadSpin",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(-45f) }
    }
    Canvas(modifier = Modifier.size(26.dp)) {
        val strokeW = 2.6.dp.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = strokeW),
        )
        drawArc(
            color = arcColor,
            startAngle = spinAngleState.value,
            sweepAngle = 92f,
            useCenter = false,
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )
    }
}

internal fun formatShortBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.2f gb", bytes / (1024f * 1024f * 1024f))
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1f mb", bytes / (1024f * 1024f))
    bytes >= 1024L -> "${bytes / 1024L} kb"
    else -> "$bytes b"
}
