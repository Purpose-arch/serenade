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
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.design.components.SereneGroupRow
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneTokens

/**
 * Closed-tabs archive sheet.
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
                text = stringResource(R.string.archive),
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            if (items.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.clear),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.danger,
                    modifier = Modifier
                        .clickable(onClick = onClearAll)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_list),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap),
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    SereneGroupRow(
                        index = index,
                        count = items.size,
                        title = item.title.lowercase(),
                        subtitle = item.host,
                        onClick = { onRestore(item) },
                        trailing = {
                            Icon(
                                imageVector = SerenadeIcons.ArrowUpRight,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
