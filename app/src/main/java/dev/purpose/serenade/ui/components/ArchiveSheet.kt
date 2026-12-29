package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.design.components.SereneInsetDivider
import dev.purpose.serenade.design.components.SereneInsetGroupCard
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick

/**
 * Closed-tabs archive sheet in iOS 15 inset-grouped style.
 * Accessible EXCLUSIVELY from inside `DepthStackTabSwitcher`.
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
    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        SereneIosNavBar(
            title = stringResource(R.string.archive),
            backLabel = "вкладки",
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
                                pressScale = 1.08f,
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
            ) {
                item {
                    SereneInsetGroupCard {
                        items.forEachIndexed { index, item ->
                            if (index > 0) SereneInsetDivider()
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
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
