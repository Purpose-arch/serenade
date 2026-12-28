package dev.purpose.serenade.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay

data class SereneToastData(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val durationMs: Long = 4200L,
    val onAction: (() -> Unit)? = null,
)

/**
 * Floating bottom CircleShape Liquid Glass pill toast (e.g. "закрыто · вернуть",
 * "открыть в youtube?"). Auto-dismisses with a subtle haptic detent.
 */
@Composable
fun SereneGlassToastHost(
    toast: SereneToastData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current

    LaunchedEffect(toast?.id) {
        if (toast != null) {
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
            enter = fadeIn(androidx.compose.animation.core.tween(180, easing = SereneMotion.ButterEase)) +
                slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut(androidx.compose.animation.core.tween(160)) +
                slideOutVertically(targetOffsetY = { it / 2 }),
        ) {
            val active = toast ?: return@AnimatedVisibility
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.94f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.75.dp,
                        specularTopAlpha = 0.10f,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = active.message,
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
                        text = active.actionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                        maxLines = 1,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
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
