package dev.purpose.serenade.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass
import kotlin.math.abs

/**
 * New Tab B (`serenade://newtab`):
 * Pure `#000000` OLED canvas with bottom-anchored thumb-reachable search pill.
 * Supports swipe-up (or swipe down on canvas) to open Tab Switcher and horizontal swipe to cycle tabs.
 */
@Composable
fun NewTabScreen(
    isPrivate: Boolean,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit,
    onSwipeToTabs: () -> Unit,
    onSwipeTab: (delta: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    var canvasDx by remember { mutableFloatStateOf(0f) }
    var canvasDy by remember { mutableFloatStateOf(0f) }
    var pillDx by remember { mutableFloatStateOf(0f) }
    var pillDy by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        canvasDx = 0f
                        canvasDy = 0f
                    },
                    onDrag = { change, dragAmount ->
                        canvasDx += dragAmount.x
                        canvasDy += dragAmount.y
                        change.consume()
                    },
                    onDragEnd = {
                        val threshold = 72f
                        if (abs(canvasDx) > abs(canvasDy) * 1.4f && abs(canvasDx) > threshold) {
                            view.performSereneSegmentTick()
                            onSwipeTab(if (canvasDx < 0f) 1 else -1)
                        } else if (abs(canvasDy) > threshold) {
                            view.performSereneSegmentTick()
                            onSwipeToTabs()
                        }
                    },
                )
            },
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.03f)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.88f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.75.dp,
                    )
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                pillDx = 0f
                                pillDy = 0f
                            },
                            onDrag = { change, dragAmount ->
                                pillDx += dragAmount.x
                                pillDy += dragAmount.y
                                change.consume()
                            },
                            onDragEnd = {
                                val threshold = 58f
                                if (abs(pillDx) > abs(pillDy) * 1.4f && abs(pillDx) > threshold) {
                                    view.performSereneSegmentTick()
                                    onSwipeTab(if (pillDx < 0f) 1 else -1)
                                } else if (pillDy < -threshold) {
                                    view.performSereneSegmentTick()
                                    onSwipeToTabs()
                                }
                            },
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSearchClick,
                    )
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Search,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.search_or_url),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }

            Box(
                modifier = Modifier
                    .size(50.dp)
                    .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.06f)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.88f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.75.dp,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onMenuClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SerenadeIcons.MoreDots,
                    contentDescription = "menu",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
