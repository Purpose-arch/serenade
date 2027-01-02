package dev.purpose.serenade.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import kotlinx.coroutines.delay

private val NewTabTileShape = RoundedCornerShape(22.dp)

/**
 * Quiet New Tab page (`serenade://newtab`):
 * - Thumb-zone anchored grid (`Arrangement.Bottom`) paired with top address bar.
 * - Borderless dense tonal tiles (`9.5%` alpha of primary ink, `22.dp` radius, `12.dp` gap).
 * - Staggered Morph spring reveal respecting `FULL` / `REDUCED` / `OFF`.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewTabScreen(
    isPrivate: Boolean,
    favorites: List<BookmarkEntity>,
    onOpenFavorite: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val density = LocalDensity.current.density
    val motionMode = rememberMotionMode()
    val tonalTileFill = remember(palette.textPrimary, palette.isDark) {
        palette.textPrimary.copy(alpha = 0.095f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = !isPrivate && favorites.isNotEmpty(),
            enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 220)) +
                androidx.compose.animation.scaleIn(
                    initialScale = 0.96f,
                    animationSpec = if (motionMode == SereneMotionMode.FULL) SereneMotion.MorphSpring else SereneMotion.modeAwareFade(motionMode),
                ),
            exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 160)),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 22.dp,
                    end = 22.dp,
                    top = 24.dp,
                    bottom = 26.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
            ) {
                itemsIndexed(favorites, key = { _, item -> item.url }) { index, item ->
                    val glyph = remember(item.host, item.title) {
                        val source = item.host.removePrefix("www.").ifBlank { item.title }
                        source.firstOrNull()?.uppercase() ?: "•"
                    }
                    val reveal = remember(item.url) {
                        Animatable(if (motionMode == SereneMotionMode.FULL) 0f else 1f)
                    }
                    LaunchedEffect(item.url, motionMode) {
                        if (motionMode != SereneMotionMode.FULL) {
                            reveal.snapTo(1f)
                        } else {
                            val stagger = SereneMotion.staggerDelayMs(index).toLong()
                            if (stagger > 0L) delay(stagger)
                            reveal.animateTo(
                                targetValue = 1f,
                                animationSpec = SereneMotion.MorphSpring,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .animateItem()
                            .graphicsLayer {
                                val r = reveal.value
                                val s = 0.90f + 0.10f * r
                                scaleX = s
                                scaleY = s
                                translationY = (1f - r) * 14f * density
                                alpha = r.coerceIn(0f, 1f)
                            }
                            .sereneTactileCapsule(
                                shape = NewTabTileShape,
                                pressScale = 1.05f,
                                maxDragDp = 8f,
                            )
                            .clip(NewTabTileShape)
                            .background(tonalTileFill)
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
    }
}
