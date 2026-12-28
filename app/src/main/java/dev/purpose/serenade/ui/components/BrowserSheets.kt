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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.db.HistoryEntryEntity
import dev.purpose.serenade.design.components.SereneInsetDivider
import dev.purpose.serenade.design.components.SereneInsetGroupCard
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette

@Composable
private fun IosSheetScaffold(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isEmpty: Boolean,
    showDivider: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        SereneIosNavBar(
            title = title,
            onBack = onClose,
            showDivider = showDivider,
            backgroundColor = groupedBg,
            trailing = if (actionLabel != null && onAction != null) {
                {
                    Text(
                        text = actionLabel.lowercase(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.danger,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onAction,
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                null
            },
        )
        if (isEmpty) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_list).lowercase(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textSecondary,
                )
            }
        } else {
            content()
        }
    }
}

/** Flat bookmarks list — strictly NO folders. */
@Composable
fun BookmarksSheet(
    items: List<BookmarkEntity>,
    onOpenUrl: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    IosSheetScaffold(
        title = stringResource(R.string.bookmarks),
        isEmpty = items.isEmpty(),
        showDivider = scrolled,
        onClose = onClose,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            item {
                SereneInsetGroupCard {
                    items.forEachIndexed { index, item ->
                        if (index > 0) SereneInsetDivider()
                        SereneInsetRow(
                            title = item.title,
                            subtitle = item.host,
                            onClick = { onOpenUrl(item.url) },
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { onDelete(item.url) },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = SerenadeIcons.Trash,
                                        contentDescription = "delete",
                                        tint = palette.danger.copy(alpha = 0.85f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun HistorySheet(
    items: List<HistoryEntryEntity>,
    onOpenUrl: (String) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    IosSheetScaffold(
        title = stringResource(R.string.history),
        actionLabel = if (items.isNotEmpty()) stringResource(R.string.clear) else null,
        onAction = if (items.isNotEmpty()) onClearAll else null,
        isEmpty = items.isEmpty(),
        showDivider = scrolled,
        onClose = onClose,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            item {
                SereneInsetGroupCard {
                    items.forEachIndexed { index, item ->
                        if (index > 0) SereneInsetDivider()
                        SereneInsetRow(
                            title = item.title,
                            subtitle = item.host,
                            onClick = { onOpenUrl(item.url) },
                            trailing = {
                                Icon(
                                    imageVector = SerenadeIcons.Forward,
                                    contentDescription = null,
                                    tint = palette.textSecondary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(15.dp),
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

@Composable
fun DownloadsSheet(
    items: List<DownloadEntity>,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    IosSheetScaffold(
        title = stringResource(R.string.downloads),
        isEmpty = items.isEmpty(),
        showDivider = scrolled,
        onClose = onClose,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            item {
                SereneInsetGroupCard {
                    items.forEachIndexed { index, item ->
                        if (index > 0) SereneInsetDivider()
                        val sizeInfo = if (item.totalBytes > 0) {
                            "${item.downloadedBytes / 1024} / ${item.totalBytes / 1024} kb · ${item.status}"
                        } else {
                            item.status
                        }
                        SereneInsetRow(
                            title = item.fileName,
                            subtitle = sizeInfo,
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { onDelete(item.id) },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = SerenadeIcons.Trash,
                                        contentDescription = "delete",
                                        tint = palette.danger.copy(alpha = 0.85f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
