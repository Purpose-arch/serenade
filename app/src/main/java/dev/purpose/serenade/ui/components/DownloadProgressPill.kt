package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import kotlin.math.roundToInt

/**
 * Floating Liquid Glass download progress pill showing live circular progress ring,
 * percentage readout, formatted bytes, multi-download badge, and a sleek shimmering
 * horizontal progress track along the bottom edge.
 */
@Composable
fun DownloadProgressPillHost(
    activeDownloads: List<DownloadEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val reducedMotion = rememberPrefersReducedMotion()
    val primary = activeDownloads.firstOrNull()
    val hasTotal = primary != null && primary.totalBytes > 0L
    val rawProgress = if (hasTotal) {
        (primary!!.downloadedBytes.toFloat() / primary.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val smoothProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 240, easing = SereneMotion.EaseOutCubic),
        label = "downloadPillProgress",
    )

    val infinite = rememberInfiniteTransition(label = "downloadPillShimmer")
    val shimmerX by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "downloadShimmerX",
    )
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "downloadSpin",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = primary != null,
            enter = if (reducedMotion) {
                fadeIn(tween(100))
            } else {
                fadeIn(SereneMotion.SearchOpenSpring) +
                    scaleIn(initialScale = 0.92f, animationSpec = SereneMotion.SearchOpenSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.SearchOpenOffsetSpring,
                        initialOffsetY = { it },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(tween(80))
            } else {
                fadeOut(SereneMotion.SearchCloseSpring) +
                    scaleOut(targetScale = 0.94f, animationSpec = SereneMotion.SearchCloseSpring) +
                    slideOutVertically(
                        animationSpec = SereneMotion.SearchCloseOffsetSpring,
                        targetOffsetY = { it },
                    )
            },
        ) {
            val item = primary ?: return@AnimatedVisibility
            val extraCount = (activeDownloads.size - 1).coerceAtLeast(0)
            val percentText = if (hasTotal) "${(smoothProgress * 100f).roundToInt().coerceIn(0, 100)}%" else "..."
            val bytesText = when {
                item.totalBytes > 0L -> "${formatShortBytes(item.downloadedBytes)} / ${formatShortBytes(item.totalBytes)}"
                item.downloadedBytes > 0L -> formatShortBytes(item.downloadedBytes)
                else -> "preparing..."
            }

            Column(
                modifier = Modifier
                    .widthIn(min = 216.dp, max = 320.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = SereneShapes.Capsule,
                        ambientColor = Color.Black.copy(alpha = 0.28f),
                        spotColor = Color.Black.copy(alpha = 0.28f),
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
                        .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Glowing circular progress ring
                    Box(
                        modifier = Modifier.size(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val trackColor = palette.textSecondary.copy(alpha = 0.22f)
                        val arcColor = palette.accent
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val strokeW = 2.6.dp.toPx()
                            drawCircle(
                                color = trackColor,
                                style = Stroke(width = strokeW),
                            )
                            if (hasTotal) {
                                drawArc(
                                    color = arcColor,
                                    startAngle = -90f,
                                    sweepAngle = (smoothProgress * 360f).coerceAtLeast(10f),
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                            } else {
                                drawArc(
                                    color = arcColor,
                                    startAngle = spinAngle,
                                    sweepAngle = 92f,
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = item.fileName.lowercase(),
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
                        if (extraCount > 0) {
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
                        Text(
                            text = percentText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                    }
                }

                // Sleek bottom progress track with subtle animated shimmer
                val trackBg = palette.textSecondary.copy(alpha = 0.14f)
                val fillColor = palette.accent
                val shimmerHighlight = Color.White.copy(alpha = 0.42f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 5.dp)
                        .height(2.5.dp),
                ) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = trackBg, cornerRadius = corner)
                    if (hasTotal) {
                        val w = (size.width * smoothProgress).coerceIn(size.height, size.width)
                        drawRoundRect(
                            color = fillColor,
                            size = Size(w, size.height),
                            cornerRadius = corner,
                        )
                        if (!reducedMotion && w > 8f) {
                            val sx = w * shimmerX
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, shimmerHighlight, Color.Transparent),
                                    startX = sx - 42f,
                                    endX = sx + 42f,
                                ),
                                size = Size(w, size.height),
                                cornerRadius = corner,
                            )
                        }
                    } else {
                        val segW = size.width * 0.34f
                        val start = (size.width + segW) * ((shimmerX + 0.35f) / 1.7f) - segW
                        val left = start.coerceIn(0f, size.width)
                        val right = (start + segW).coerceIn(0f, size.width)
                        if (right > left) {
                            drawRoundRect(
                                color = fillColor,
                                topLeft = Offset(left, 0f),
                                size = Size(right - left, size.height),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatShortBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f gb", bytes / (1024f * 1024f * 1024f))
    bytes >= 1024L * 1024L -> String.format("%.1f mb", bytes / (1024f * 1024f))
    bytes >= 1024L -> "${bytes / 1024L} kb"
    else -> "$bytes b"
}
