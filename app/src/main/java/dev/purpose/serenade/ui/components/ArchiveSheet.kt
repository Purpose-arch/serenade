package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.MotionArchetype
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.animateRetargetable
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.performSereneTabClose
import dev.purpose.serenade.design.theme.rememberMotionMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Closed-tabs archive sheet in iOS 15 inset-grouped style.
 * Supports staggered reveal (24ms step, max 6), swipe-to-restore with rubber-band
 * resistance, and `animateItem()` list transitions on clear/restore.
 */
@Composable
fun ArchiveSheet(
    items: List<ClosedTabEntity>,
    onRestore: (ClosedTabEntity) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val motionMode = rememberMotionMode()
    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    val restoreThresholdPx = with(density) { 84.dp.toPx() }
    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        SereneIosNavBar(
            title = stringResource(R.string.archive),
            backLabel = "tabs",
            onBack = onClose,
            showDivider = scrolled,
            backgroundColor = groupedBg,
            trailing = if (items.isNotEmpty()) {
                {
                    Text(
                        text = stringResource(R.string.clear).lowercase(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.danger,
                        modifier = Modifier
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.06f,
                                maxDragDp = 6f,
                                glowColor = palette.danger,
                                glowAlpha = 0.16f,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    onClearAll()
                                },
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                null
            },
        )

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_list).lowercase(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textSecondary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val reveal = remember(item.id) {
                        Animatable(if (motionMode == SereneMotionMode.FULL) 0f else 1f)
                    }
                    val swipeX = remember(item.id) { Animatable(0f) }

                    LaunchedEffect(item.id, motionMode) {
                        if (motionMode != SereneMotionMode.FULL) {
                            reveal.snapTo(1f)
                        } else {
                            val d = SereneMotion.staggerDelayMs(index).toLong()
                            if (d > 0L) delay(d)
                            reveal.animateTo(1f, SereneMotion.SpatialSpring)
                        }
                    }

                    val shape = when {
                        items.size == 1 -> RoundedCornerShape(24.dp)
                        index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                        index == items.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                        else -> RoundedCornerShape(6.dp)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .graphicsLayer {
                                val r = reveal.value
                                translationX = swipeX.value
                                translationY = (1f - r) * 14f * density.density
                                alpha = r.coerceIn(0f, 1f)
                                val s = 0.96f + 0.04f * r
                                scaleX = s
                                scaleY = s
                            }
                            .pointerInput(item.id, restoreThresholdPx) {
                                detectHorizontalDragGestures(
                                    onDragCancel = {
                                        scope.launch {
                                            swipeX.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                                        }
                                    },
                                    onDragEnd = {
                                        if (swipeX.value >= restoreThresholdPx) {
                                            view.performSereneTabClose()
                                            onRestore(item)
                                        } else {
                                            scope.launch {
                                                swipeX.animateRetargetable(0f, MotionArchetype.SETTLE, motionMode)
                                            }
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        val raw = (swipeX.value + dragAmount).coerceAtLeast(0f)
                                        val banded = if (raw > restoreThresholdPx) {
                                            restoreThresholdPx + SereneDockPhysics.rubberBand(
                                                raw - restoreThresholdPx,
                                                restoreThresholdPx * 0.5f,
                                            )
                                        } else {
                                            raw
                                        }
                                        change.consume()
                                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                            swipeX.snapTo(banded)
                                        }
                                    },
                                )
                            }
                            .clip(shape)
                            .background(palette.surfaceRow),
                    ) {
                        SereneInsetRow(
                            title = item.title,
                            subtitle = item.host,
                            onClick = { onRestore(item) },
                            trailing = {
                                Icon(
                                    imageVector = SerenadeIcons.ArrowUpRight,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
                item(key = "archive_footer") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
