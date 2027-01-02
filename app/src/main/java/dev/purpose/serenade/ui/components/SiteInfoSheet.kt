package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.purpose.serenade.R
import dev.purpose.serenade.adblock.BlockedEvent
import dev.purpose.serenade.design.components.SereneDigitCounter
import dev.purpose.serenade.design.components.SereneGlassSwitch
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.performSereneToggle
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.util.Locale

private val SiteInfoSheetShape = RoundedCornerShape(26.dp)

/**
 * Ultra-quiet floating SiteInfoSheet with exact motion parity to PrismMorphMenu:
 * - Separate fading backdrop scrim (never slides vertically with the card).
 * - Concentric floating sheet (`10.dp` margins, `26.dp` radius) with swipe-down-to-dismiss.
 * - Single domain header + clickable tracker summary + blue `SereneGlassSwitch`.
 */
@Composable
fun SiteInfoSheet(
    visible: Boolean,
    host: String,
    isHttps: Boolean,
    blockedCount: Int,
    recentBlocked: List<BlockedEvent>,
    userRuleCount: Int,
    isRelaxed: Boolean,
    onToggleRelaxation: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenZapper: () -> Unit,
    onOpenUnpicker: () -> Unit,
    onClearUserRules: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val extraOffsetPx = with(density) { 24.dp.toPx() }
    val minDismissThresholdPx = with(density) { 56.dp.toPx() }
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()

    var isRendered by remember { mutableStateOf(visible) }
    var showTrackerDetails by remember { mutableStateOf(false) }
    val fallbackHeightPx = with(density) { 260.dp.toPx() }
    var sheetHeightPx by remember(fallbackHeightPx) { mutableFloatStateOf(fallbackHeightPx) }
    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    val dragLiveOffsetY = remember { mutableFloatStateOf(0f) }
    val currentDragY = { if (isDraggingSheet) dragLiveOffsetY.floatValue else dragOffsetY.value }

    androidx.activity.compose.PredictiveBackHandler(enabled = visible) { progressFlow ->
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

    LaunchedEffect(visible, motionMode) {
        if (visible) {
            isRendered = true
            showTrackerDetails = false
            dragOffsetY.snapTo(0f)
            when (motionMode) {
                SereneMotionMode.OFF -> progress.snapTo(1f)
                SereneMotionMode.REDUCED -> progress.animateTo(1f, SereneMotion.modeAwareFade(motionMode))
                SereneMotionMode.FULL -> progress.animateTo(1f, SereneMotion.MorphSpring)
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

    val statusSubtitle = when {
        isRelaxed -> stringResource(R.string.protection_paused)
        isHttps -> stringResource(R.string.https_connection)
        else -> stringResource(R.string.http_not_encrypted)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Stationary backdrop scrim fading cleanly in place
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFactor = (1f - (currentDragY() / sheetHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
                    alpha = (progress.value * dragFactor).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = if (palette.isDark) 0.36f else 0.18f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        // Floating concentric card gliding vertically with swipe-down-to-dismiss
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                .onSizeChanged { size ->
                    if (size.height > 0) sheetHeightPx = size.height.toFloat()
                }
                .graphicsLayer {
                    val p = progress.value
                    val hiddenOffset = (sheetHeightPx + extraOffsetPx) * (1f - p)
                    translationY = hiddenOffset + currentDragY()
                    if (motionMode == SereneMotionMode.FULL) {
                        val s = 0.96f + 0.04f * p.coerceIn(0f, 1.05f)
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    }
                    alpha = p.coerceIn(0f, 1f)
                }
                .sereneGlass(
                    shape = SiteInfoSheetShape,
                    fillColor = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.94f else 0.92f),
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                    rimWidth = 0.65.dp,
                    specularTopAlpha = 0.06f,
                )
                .pointerInput(sheetHeightPx, minDismissThresholdPx) {
                    val vt = VelocityTracker()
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
                        onVerticalDrag = { change, dragAmount ->
                            vt.addPosition(change.uptimeMillis, change.position)
                            val raw = dragLiveOffsetY.floatValue + dragAmount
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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .animateContentSize(
                    animationSpec = if (motionMode == SereneMotionMode.FULL) {
                        SereneMotion.SpatialSizeSpring
                    } else {
                        SereneMotion.modeAwareFade(motionMode)
                    },
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            enabled = recentBlocked.isNotEmpty(),
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                showTrackerDetails = !showTrackerDetails
                            },
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = host.ifBlank { stringResource(R.string.new_tab) }.lowercase(Locale.ROOT),
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleColor by animateColorAsState(
                        targetValue = if (!isHttps && !isRelaxed) palette.warning else palette.textSecondary,
                        animationSpec = SereneMotion.modeAwareFade(motionMode, 160),
                        label = "siteInfoSubtitleColor",
                    )
                    AnimatedContent(
                        targetState = Triple(isRelaxed, blockedCount > 0, isHttps),
                        transitionSpec = {
                            fadeIn(SereneMotion.modeAwareFade(motionMode, 160)) togetherWith
                                fadeOut(SereneMotion.modeAwareFade(motionMode, 120))
                        },
                        label = "siteInfoSubtitleTransition",
                    ) { (relaxed, hasBlocked, _) ->
                        if (!relaxed && hasBlocked) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SereneDigitCounter(
                                    count = blockedCount,
                                    color = subtitleColor,
                                    style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 11.5.sp),
                                )
                                Text(
                                    text = stringResource(R.string.trackers_hidden_suffix),
                                    color = subtitleColor,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = statusSubtitle,
                                color = subtitleColor,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                SereneGlassSwitch(
                    checked = !isRelaxed,
                    onCheckedChange = { enabled ->
                        view.performSereneToggle(enabled)
                        onToggleRelaxation()
                    },
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showTrackerDetails && recentBlocked.isNotEmpty(),
                enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 160)) +
                    androidx.compose.animation.expandVertically(
                        animationSpec = if (motionMode == SereneMotionMode.FULL) SereneMotion.SpatialSizeSpring else SereneMotion.modeAwareFade(motionMode),
                    ),
                exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 120)) +
                    androidx.compose.animation.shrinkVertically(
                        animationSpec = if (motionMode == SereneMotionMode.FULL) SereneMotion.SpatialSizeSpring else SereneMotion.modeAwareFade(motionMode),
                    ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recentBlocked.take(6).forEach { ev ->
                        Text(
                            text = "${ev.host} · ${ev.requestType}",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                QuietSiteAction(
                    icon = SerenadeIcons.Picker,
                    label = stringResource(R.string.site_action_hide),
                    onClick = {
                        view.performSereneSegmentTick()
                        onOpenPicker()
                    },
                )
                QuietSiteAction(
                    icon = SerenadeIcons.TextBlocks,
                    label = if (userRuleCount > 0) stringResource(R.string.site_action_rules_count, userRuleCount) else stringResource(R.string.site_action_zap),
                    onClick = {
                        view.performSereneSegmentTick()
                        if (userRuleCount > 0) onOpenUnpicker() else onOpenZapper()
                    },
                )
                if (userRuleCount > 0) {
                    QuietSiteAction(
                        icon = SerenadeIcons.Trash,
                        label = stringResource(R.string.clear),
                        onClick = {
                            view.performSereneSegmentTick()
                            onClearUserRules()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuietSiteAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    Row(
        modifier = Modifier
            .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f, maxDragDp = 4f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.textPrimary.copy(alpha = 0.78f),
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = palette.textPrimary.copy(alpha = 0.78f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
