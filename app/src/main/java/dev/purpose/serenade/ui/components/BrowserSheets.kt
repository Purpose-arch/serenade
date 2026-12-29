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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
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
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick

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
    val view = LocalView.current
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
                                    onAction()
                                },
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
    val view = LocalView.current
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
                                        .sereneTactileCapsule(
                                            shape = SereneShapes.Capsule,
                                            pressScale = 1.20f,
                                            maxDragDp = 8f,
                                            glowColor = palette.danger,
                                            glowAlpha = 0.22f,
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                view.performSereneSegmentTick()
                                                onDelete(item.url)
                                            },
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
    onOpen: (DownloadEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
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
                        val canOpen = item.status == "completed" && !item.localUri.isNullOrBlank()
                        val isDownloading = item.status == "downloading" || item.status == "queued"
                        val sizeInfo = formatDownloadSubtitle(item)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SereneInsetRow(
                                title = item.fileName,
                                subtitle = sizeInfo,
                                onClick = if (canOpen) {
                                    { onOpen(item) }
                                } else {
                                    null
                                },
                                trailing = {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .sereneTactileCapsule(
                                                shape = SereneShapes.Capsule,
                                                pressScale = 1.20f,
                                                maxDragDp = 8f,
                                                glowColor = palette.danger,
                                                glowAlpha = 0.22f,
                                            )
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {
                                                    view.performSereneSegmentTick()
                                                    onDelete(item.id)
                                                },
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
                            if (isDownloading && item.totalBytes > 0L) {
                                val pct by animateFloatAsState(
                                    targetValue = (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f),
                                    animationSpec = tween(220),
                                    label = "dlRowPct",
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(palette.textSecondary.copy(alpha = 0.16f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(pct.coerceAtLeast(0.03f))
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(palette.accent),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun formatDownloadSubtitle(item: DownloadEntity): String {
    val bytesPart = when {
        item.totalBytes > 0 && item.status == "downloading" ->
            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
        item.totalBytes > 0 -> formatBytes(item.totalBytes)
        item.downloadedBytes > 0 -> formatBytes(item.downloadedBytes)
        else -> null
    }
    return if (bytesPart != null) "$bytesPart · ${item.status}" else item.status
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f mb", bytes / (1024f * 1024f))
    bytes >= 1024L -> "${bytes / 1024L} kb"
    else -> "$bytes b"
}
