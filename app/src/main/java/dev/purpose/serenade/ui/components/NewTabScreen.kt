package dev.purpose.serenade.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass
import kotlin.math.abs

/**
 * Minimal New Tab (`serenade://newtab`):
 * - Zero text headings, hints, or captions — strictly favorites only.
 * - Clean squircle tiles matching iOS 15 Safari Start Page proportions.
 * - Honors [position] (`TOP` / `BOTTOM`) and supports swipe-to-tabs gestures.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewTabScreen(
    isPrivate: Boolean,
    favorites: List<BookmarkEntity>,
    position: AddressBarPosition,
    onOpenFavorite: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuAnchorPositioned: (Rect) -> Unit,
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

    val barAlignment = if (position == AddressBarPosition.TOP) {
        Alignment.TopCenter
    } else {
        Alignment.BottomCenter
    }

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
                    onDragCancel = {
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
        // Pure favorites grid — zero text headers or hints anywhere on home page
        if (!isPrivate && favorites.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = if (position == AddressBarPosition.TOP) 96.dp else 44.dp,
                    bottom = if (position == AddressBarPosition.BOTTOM) 96.dp else 32.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(favorites, key = { it.url }) { item ->
                    val glyph = remember(item.host, item.title) {
                        val source = item.host.removePrefix("www.").ifBlank { item.title }
                        source.firstOrNull()?.uppercase() ?: "•"
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .sereneTactileCapsule(shape = RoundedCornerShape(16.dp), pressScale = 1.06f)
                            .sereneGlass(
                                shape = RoundedCornerShape(16.dp),
                                fillColor = palette.surfaceRow,
                                rimTop = palette.rimTop,
                                rimBottom = palette.rimBottom,
                                rimWidth = 0.6.dp,
                            )
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    onOpenFavorite(item.url)
                                },
                                onLongClick = {
                                    view.performSereneSegmentTick()
                                    onRemoveFavorite(item.url)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = glyph,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }

        // Address bar honoring TOP / BOTTOM position setting
        Column(
            modifier = Modifier
                .align(barAlignment)
                .fillMaxWidth()
                .background(palette.surfaceGlass)
                .then(
                    if (position == AddressBarPosition.TOP) {
                        Modifier.statusBarsPadding()
                    } else {
                        Modifier.navigationBarsPadding()
                    },
                ),
        ) {
            if (position == AddressBarPosition.BOTTOM) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.rimTop),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.02f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.surfaceSubtle,
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                            rimWidth = 0.5.dp,
                        )
                        .pointerInput(position) {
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
                                    } else {
                                        val towardCenter = if (position == AddressBarPosition.TOP) {
                                            pillDy > threshold
                                        } else {
                                            pillDy < -threshold
                                        }
                                        if (towardCenter) {
                                            view.performSereneSegmentTick()
                                            onSwipeToTabs()
                                        }
                                    }
                                },
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSearchClick,
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isPrivate) SerenadeIcons.PrivateTab else SerenadeIcons.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.search_or_url),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .onGloballyPositioned { coords ->
                            onMenuAnchorPositioned(coords.boundsInRoot())
                        }
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f)
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = palette.surfaceSubtle,
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                            rimWidth = 0.5.dp,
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
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (position == AddressBarPosition.TOP) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.rimTop),
                )
            }
        }
    }
}
