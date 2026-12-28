package dev.purpose.serenade.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.AdaptiveColorUtils
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Seamless adaptive TOP (or BOTTOM) address bar:
 * - Extends background behind status bar (or nav bar in bottom mode).
 * - Smooth Glass Shimmer only while loading (zero idle frames).
 * - Clean horizontal rubber-band translation (no broken stretch) on tab-switch swipe.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdaptiveAddressBar(
    domain: String,
    isSecure: Boolean,
    isLoading: Boolean,
    sampledColorHex: String,
    darkeningActive: Boolean,
    position: AddressBarPosition,
    onBarClick: () -> Unit,
    onBarLongClick: () -> Unit,
    onSwipeTab: (delta: Int) -> Unit,
    onSwipeToTabs: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuAnchorPositioned: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val fallbackSurface = if (darkeningActive || palette.isDark) Color(0xFF14151A) else Color(0xFFF2F3F5)
    val parsedColor = remember(sampledColorHex, darkeningActive, fallbackSurface) {
        val raw = AdaptiveColorUtils.parseHexColor(sampledColorHex) ?: fallbackSurface
        AdaptiveColorUtils.applyDarkModeClamp(raw, darkeningActive)
    }
    val animatedBg by animateColorAsState(
        targetValue = parsedColor,
        animationSpec = SereneMotion.AdaptiveBarColorTween,
        label = "adaptiveBarBg",
    )
    val barColors = remember(animatedBg) { AdaptiveColorUtils.resolveBarColors(animatedBg) }

    LaunchedEffect(barColors.lightStatusBarIcons, position) {
        val activity = view.context as? android.app.Activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (position == AddressBarPosition.TOP) {
            controller.isAppearanceLightStatusBars = barColors.lightStatusBarIcons
        } else {
            controller.isAppearanceLightNavigationBars = barColors.lightStatusBarIcons
        }
    }

    val shimmerProgress = if (isLoading) {
        val shimmerTransition = rememberInfiniteTransition(label = "glassShimmer")
        shimmerTransition.animateFloat(
            initialValue = -0.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerX",
        ).value
    } else {
        -0.5f
    }

    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    var totalDy by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(animatedBg)
            .then(
                if (position == AddressBarPosition.TOP) {
                    Modifier.statusBarsPadding()
                } else {
                    Modifier.navigationBarsPadding()
                },
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(SereneTokens.AddressCapsuleHeight)
                    .graphicsLayer {
                        translationX = dragOffsetX.value
                        translationY = dragOffsetY.value
                    }
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = barColors.capsuleFill,
                        rimTop = barColors.capsuleRimTop,
                        rimBottom = barColors.capsuleRimBottom,
                        rimWidth = 0.7.dp,
                        specularTopAlpha = 0.08f,
                    )
                    .drawWithContent {
                        drawContent()
                        if (isLoading) {
                            val startX = size.width * (shimmerProgress - 0.38f)
                            val endX = size.width * (shimmerProgress + 0.38f)
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        barColors.ink.copy(alpha = 0.16f),
                                        Color.Transparent,
                                    ),
                                    start = Offset(startX, 0f),
                                    end = Offset(endX, size.height),
                                ),
                            )
                            val progressWidth = size.width * 0.42f
                            val leftX = (size.width + progressWidth) * shimmerProgress - progressWidth
                            val drawLeft = leftX.coerceIn(0f, size.width)
                            val drawRight = (leftX + progressWidth).coerceIn(0f, size.width)
                            if (drawRight > drawLeft) {
                                drawRect(
                                    color = if (barColors.lightStatusBarIcons) Color(0xFF007AFF) else Color(0xFF0A84FF),
                                    topLeft = Offset(drawLeft, size.height - 1.5.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(drawRight - drawLeft, 1.5.dp.toPx()),
                                )
                            }
                        }
                    }
                    .pointerInput(position) {
                        detectDragGestures(
                            onDragStart = {
                                totalDx = 0f
                                totalDy = 0f
                            },
                            onDragCancel = {
                                totalDx = 0f
                                totalDy = 0f
                                scope.launch {
                                    dragOffsetX.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 460f))
                                }
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 460f))
                                }
                            },
                            onDrag = { change, dragAmount ->
                                totalDx += dragAmount.x
                                totalDy += dragAmount.y
                                val isHoriz = abs(totalDx) >= abs(totalDy)
                                if (isHoriz) {
                                    val dampedX = (totalDx * 0.24f).coerceIn(-38f, 38f)
                                    scope.launch { dragOffsetX.snapTo(dampedX) }
                                    scope.launch { dragOffsetY.snapTo(0f) }
                                } else {
                                    val dampedY = (totalDy * 0.18f).coerceIn(-18f, 18f)
                                    scope.launch { dragOffsetY.snapTo(dampedY) }
                                    scope.launch { dragOffsetX.snapTo(0f) }
                                }
                                change.consume()
                            },
                            onDragEnd = {
                                val swipeThreshold = 56f
                                if (abs(totalDx) > abs(totalDy) * 1.25f && abs(totalDx) > swipeThreshold) {
                                    view.performSereneSegmentTick()
                                    onSwipeTab(if (totalDx < 0f) 1 else -1)
                                } else if (abs(totalDy) > swipeThreshold) {
                                    val towardCenter = if (position == AddressBarPosition.TOP) totalDy > 0f else totalDy < 0f
                                    if (towardCenter || abs(totalDy) > swipeThreshold * 1.15f) {
                                        view.performSereneSegmentTick()
                                        onSwipeToTabs()
                                    }
                                }
                                totalDx = 0f
                                totalDy = 0f
                                scope.launch {
                                    dragOffsetX.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 460f))
                                }
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 460f))
                                }
                            },
                        )
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onBarClick,
                        onLongClick = {
                            view.performSereneSegmentTick()
                            onBarLongClick()
                        },
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isSecure) SerenadeIcons.Lock else SerenadeIcons.LockOpen,
                        contentDescription = null,
                        tint = barColors.secondaryInk,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = domain.lowercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = barColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Separate circular `⋯` button reporting boundsInRoot for Prism Morph Menu
            Box(
                modifier = Modifier
                    .size(SereneTokens.MenuCircleSize)
                    .onGloballyPositioned { coords ->
                        onMenuAnchorPositioned(coords.boundsInRoot())
                    }
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = barColors.capsuleFill,
                        rimTop = barColors.capsuleRimTop,
                        rimBottom = barColors.capsuleRimBottom,
                        rimWidth = 0.7.dp,
                        specularTopAlpha = 0.06f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            view.performSereneSegmentTick()
                            onMenuClick()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SerenadeIcons.MoreDots,
                    contentDescription = "menu",
                    tint = barColors.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
