package dev.purpose.serenade.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SereneToastData(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val durationMs: Long = 4200L,
    val onAction: (() -> Unit)? = null,
    val onTap: (() -> Unit)? = null,
)

/**
 * Floating iOS-style toast pill with symmetric spring enter/exit animations,
 * optional full-pill tap handler, and interactive swipe-down dismissal.
 */
@Composable
fun SereneGlassToastHost(
    toast: SereneToastData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberPrefersReducedMotion()
    var retainedToast by remember { mutableStateOf(toast) }
    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 36.dp.toPx() }
    val fadeDistancePx = with(density) { 96.dp.toPx() }

    LaunchedEffect(toast?.id) {
        if (toast != null) {
            retainedToast = toast
            dragOffsetY.snapTo(0f)
            view.performSereneSegmentTick()
            delay(toast.durationMs)
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = toast != null,
            enter = if (reducedMotion) {
                fadeIn(tween(100))
            } else {
                fadeIn(SereneMotion.SearchOpenSpring) +
                    scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.SearchOpenSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.SearchOpenOffsetSpring,
                        initialOffsetY = { it },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(tween(80))
            } else {
                fadeOut(SereneMotion.SearchCloseSpring) +
                    scaleOut(targetScale = 0.96f, animationSpec = SereneMotion.SearchCloseSpring) +
                    slideOutVertically(
                        animationSpec = SereneMotion.SearchCloseOffsetSpring,
                        targetOffsetY = { it },
                    )
            },
        ) {
            val active = retainedToast ?: return@AnimatedVisibility
            val pillTapAction = active.onTap
            Row(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .graphicsLayer {
                        translationY = dragOffsetY.value
                        val downProgress = (dragOffsetY.value / fadeDistancePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        alpha = 1f - downProgress * 0.65f
                    }
                    .pointerInput(active.id, dismissThresholdPx) {
                        detectVerticalDragGestures(
                            onDragCancel = {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 460f))
                                }
                            },
                            onDragEnd = {
                                if (dragOffsetY.value >= dismissThresholdPx) {
                                    view.performSereneSegmentTick()
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 460f))
                                    }
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                val next = dragOffsetY.value + dragAmount
                                val damped = if (next < 0f) next * 0.18f else next
                                change.consume()
                                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(damped) }
                            },
                        )
                    }
                    .shadow(
                        elevation = 10.dp,
                        shape = SereneShapes.Capsule,
                        ambientColor = Color.Black.copy(alpha = 0.25f),
                        spotColor = Color.Black.copy(alpha = 0.25f),
                    )
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.95f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.6.dp,
                        specularTopAlpha = 0.08f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (pillTapAction != null) {
                                view.performSereneSegmentTick()
                                pillTapAction.invoke()
                            }
                            onDismiss()
                        },
                    )
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = active.message.lowercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (active.actionLabel != null && active.onAction != null) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = active.actionLabel.lowercase(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                        maxLines = 1,
                        modifier = Modifier
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.08f,
                                maxDragDp = 4f,
                                glowColor = palette.accent,
                                glowAlpha = 0.16f,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    active.onAction.invoke()
                                    onDismiss()
                                },
                            ),
                    )
                }
            }
        }
    }
}
