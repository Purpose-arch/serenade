package dev.purpose.serenade.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay

/**
 * Pure New Tab page content (`serenade://newtab`):
 * - Uses the exact same shared AdaptiveAddressBar and inset container as every webpage.
 * - Strictly favorites grid only, with a calm staggered spring reveal on entry.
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
    val reducedMotion = rememberPrefersReducedMotion()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        if (!isPrivate && favorites.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = 32.dp,
                    bottom = 32.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(favorites, key = { _, item -> item.url }) { index, item ->
                    val glyph = remember(item.host, item.title) {
                        val source = item.host.removePrefix("www.").ifBlank { item.title }
                        source.firstOrNull()?.uppercase() ?: "•"
                    }
                    val reveal = remember(item.url) { Animatable(if (reducedMotion) 1f else 0f) }
                    LaunchedEffect(item.url, reducedMotion) {
                        if (reducedMotion) {
                            reveal.snapTo(1f)
                        } else {
                            val stagger = (index.coerceAtMost(11)) * 24L
                            if (stagger > 0L) delay(stagger)
                            reveal.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 340f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .graphicsLayer {
                                val r = reveal.value
                                val s = 0.84f + 0.16f * r
                                scaleX = s
                                scaleY = s
                                translationY = (1f - r) * 18f * density
                                alpha = r.coerceIn(0f, 1f)
                            }
                            .sereneTactileCapsule(
                                shape = RoundedCornerShape(16.dp),
                                pressScale = 1.08f,
                                maxDragDp = 10f,
                            )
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
    }
}
