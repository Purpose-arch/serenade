package dev.purpose.serenade.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.db.HistoryEntryEntity
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import java.util.Locale

private fun insetGroupRowShape(index: Int, count: Int): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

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
                        text = actionLabel.lowercase(Locale.ROOT),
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
        val motionMode = rememberMotionMode()
        androidx.compose.animation.Crossfade(
            targetState = isEmpty,
            animationSpec = SereneMotion.modeAwareFade(motionMode, 180),
            label = "sheetEmptyTransition",
        ) { empty ->
            if (empty) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty_list).lowercase(Locale.ROOT),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                    )
                }
            } else {
                content()
            }
        }
    }
}

/** Flat bookmarks list — virtualized serene v2 (R24 / gap 3px). */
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.url },
            ) { index, item ->
                val shape = insetGroupRowShape(index, items.size)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(shape)
                        .background(palette.surfaceRow),
                ) {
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
                                    contentDescription = stringResource(R.string.delete),
                                    tint = palette.danger.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        },
                    )
                }
            }
            item(key = "bookmarks_footer") { Spacer(Modifier.height(24.dp)) }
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { index, item ->
                val shape = insetGroupRowShape(index, items.size)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(shape)
                        .background(palette.surfaceRow),
                ) {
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
            item(key = "history_footer") { Spacer(Modifier.height(24.dp)) }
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
    val motionMode = rememberMotionMode()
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { index, item ->
                val shape = insetGroupRowShape(index, items.size)
                val canOpen = item.status == "completed" && !item.localUri.isNullOrBlank()
                val isDownloading = item.status == "downloading" || item.status == "queued"
                val sizeInfo = formatDownloadSubtitle(item)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(shape)
                        .background(palette.surfaceRow),
                ) {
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
                                    contentDescription = stringResource(R.string.delete),
                                    tint = palette.danger.copy(alpha = 0.85f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        },
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isDownloading && item.totalBytes > 0L,
                        enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 140)) +
                            androidx.compose.animation.expandVertically(),
                        exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 120)) +
                            androidx.compose.animation.shrinkVertically(),
                    ) {
                        val pct by animateFloatAsState(
                            targetValue = (item.downloadedBytes.toFloat() / item.totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f),
                            animationSpec = if (motionMode == SereneMotionMode.FULL) {
                                SereneMotion.TouchSpring
                            } else {
                                SereneMotion.modeAwareFade(motionMode)
                            },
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
            item(key = "downloads_footer") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun formatDownloadSubtitle(item: DownloadEntity): String {
    val statusText = when (item.status.lowercase(Locale.ROOT)) {
        "queued" -> stringResource(R.string.download_status_queued)
        "downloading" -> stringResource(R.string.download_status_downloading)
        "completed" -> stringResource(R.string.download_status_completed)
        "failed" -> stringResource(R.string.download_status_failed)
        "canceled", "cancelled" -> stringResource(R.string.download_status_canceled)
        else -> item.status
    }
    val bytesPart = when {
        item.totalBytes > 0 && item.status == "downloading" ->
            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
        item.totalBytes > 0 -> formatBytes(item.totalBytes)
        item.downloadedBytes > 0 -> formatBytes(item.downloadedBytes)
        else -> null
    }
    return if (bytesPart != null) "$bytesPart · $statusText" else statusText
}

@Composable
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1f %s", bytes / (1024f * 1024f), stringResource(R.string.unit_mb))
    bytes >= 1024L -> "${bytes / 1024L} ${stringResource(R.string.unit_kb)}"
    else -> "$bytes ${stringResource(R.string.unit_b)}"
}
