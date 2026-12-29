package dev.purpose.serenade.ui.components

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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Pure New Tab page content (`serenade://newtab`):
 * - Uses the exact same shared AdaptiveAddressBar and inset container as every webpage.
 * - Zero duplicated bar, zero full-screen swipe-to-switch-tab gesture.
 * - Strictly favorites grid only.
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
                items(favorites, key = { it.url }) { item ->
                    val glyph = remember(item.host, item.title) {
                        val source = item.host.removePrefix("www.").ifBlank { item.title }
                        source.firstOrNull()?.uppercase() ?: "•"
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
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
