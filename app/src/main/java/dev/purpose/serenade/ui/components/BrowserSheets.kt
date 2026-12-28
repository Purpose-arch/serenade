package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.db.HistoryEntryEntity
import dev.purpose.serenade.design.components.SereneGroupRow
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneTokens

@Composable
private fun SheetScaffold(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isEmpty: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalSerenePalette.current
    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = SereneTokens.ScreenPaddingH),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SerenadeIcons.Back,
                    contentDescription = "back",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            if (actionLabel != null && onAction != null) {
                Text(
                    text = actionLabel.lowercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.danger,
                    modifier = Modifier
                        .clickable(onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
        if (isEmpty) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_list),
                    style = MaterialTheme.typography.bodyMedium,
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
    SheetScaffold(
        title = stringResource(R.string.bookmarks),
        isEmpty = items.isEmpty(),
        onClose = onClose,
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap)) {
            itemsIndexed(items, key = { _, b -> b.id }) { index, item ->
                SereneGroupRow(
                    index = index,
                    count = items.size,
                    title = item.title.lowercase(),
                    subtitle = item.host,
                    onClick = { onOpenUrl(item.url) },
                    trailing = {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { onDelete(item.url) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SerenadeIcons.Trash,
                                contentDescription = "delete",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                )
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
    SheetScaffold(
        title = stringResource(R.string.history),
        actionLabel = if (items.isNotEmpty()) stringResource(R.string.clear) else null,
        onAction = if (items.isNotEmpty()) onClearAll else null,
        isEmpty = items.isEmpty(),
        onClose = onClose,
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap)) {
            itemsIndexed(items, key = { _, h -> h.id }) { index, item ->
                SereneGroupRow(
                    index = index,
                    count = items.size,
                    title = item.title.lowercase(),
                    subtitle = item.host,
                    onClick = { onOpenUrl(item.url) },
                )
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
    SheetScaffold(
        title = stringResource(R.string.downloads),
        isEmpty = items.isEmpty(),
        onClose = onClose,
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap)) {
            itemsIndexed(items, key = { _, d -> d.id }) { index, item ->
                val sizeInfo = if (item.totalBytes > 0) {
                    "${item.downloadedBytes / 1024} / ${item.totalBytes / 1024} kb · ${item.status}"
                } else {
                    item.status
                }
                SereneGroupRow(
                    index = index,
                    count = items.size,
                    title = item.fileName.lowercase(),
                    subtitle = sizeInfo,
                    trailing = {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { onDelete(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SerenadeIcons.Trash,
                                contentDescription = "delete",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
