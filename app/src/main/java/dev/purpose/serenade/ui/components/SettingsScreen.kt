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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.FilterListEntity
import dev.purpose.serenade.data.db.UserscriptEntity
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.design.components.SereneGlassPrimaryButton
import dev.purpose.serenade.design.components.SereneGlassSwitch
import dev.purpose.serenade.design.components.SereneGroupRow
import dev.purpose.serenade.design.components.SereneLiquidSegmentedControl
import dev.purpose.serenade.design.components.SereneSectionHeader
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.sereneRowSurface

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    filterLists: List<FilterListEntity>,
    userscripts: List<UserscriptEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToggleFilterList: (Long, Boolean) -> Unit,
    onAddCustomFilterList: (String) -> Unit,
    onRefreshFiltersNow: () -> Unit,
    onToggleUserscript: (Long, Boolean) -> Unit,
    onDeleteUserscript: (Long) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenFlags: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    var customFilterUrl by remember { mutableStateOf("") }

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
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap),
        ) {
            item { SereneSectionHeader("оформление") }
            item {
                SereneLiquidSegmentedControl(
                    items = listOf(
                        "PURE_MONOCHROME" to "mono",
                        "IOS_26_GLASS" to "glass",
                        "GRAPHITE" to "graphite",
                    ),
                    selected = settings.themePreset,
                    onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
                )
            }
            item {
                SereneLiquidSegmentedControl(
                    items = listOf(
                        "IOS_CLASSIC" to "classic",
                        "MATERIAL_YOU" to "you",
                        "OLED_PURE" to "oled",
                    ),
                    selected = settings.themePreset,
                    onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
                )
            }
            item { Spacer(Modifier.height(4.dp)) }
            item {
                SereneLiquidSegmentedControl(
                    items = listOf(
                        "AUTO" to "auto",
                        "DARK" to "dark",
                        "LIGHT" to "light",
                    ),
                    selected = settings.themeMode,
                    onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } },
                )
            }
            item { Spacer(Modifier.height(4.dp)) }
            item {
                SereneLiquidSegmentedControl(
                    items = listOf(
                        "FULL" to "аним. full",
                        "REDUCED" to "reduced",
                        "OFF" to "off",
                    ),
                    selected = settings.animationPreset,
                    onSelect = { anim -> onUpdateSettings { it.copy(animationPreset = anim) } },
                )
            }
            item { Spacer(Modifier.height(6.dp)) }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 3,
                    title = "liquid glass",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.liquidGlassEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(liquidGlassEnabled = v) } },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 1,
                    count = 3,
                    title = "адресная строка",
                    subtitle = if (settings.addressBarPosition == AddressBarPosition.TOP) "сверху" else "снизу",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.addressBarPosition == AddressBarPosition.BOTTOM,
                            onCheckedChange = { bottom ->
                                onUpdateSettings {
                                    it.copy(addressBarPosition = if (bottom) AddressBarPosition.BOTTOM else AddressBarPosition.TOP)
                                }
                            },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 2,
                    count = 3,
                    title = "язык wikipedia (!w)",
                    subtitle = settings.appLanguage,
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.appLanguage.startsWith("en", ignoreCase = true),
                            onCheckedChange = { en ->
                                onUpdateSettings { it.copy(appLanguage = if (en) "en" else "ru") }
                            },
                        )
                    },
                )
            }

            item { Spacer(Modifier.height(10.dp)) }
            item { SereneSectionHeader("приватность") }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 4,
                    title = "подсказки в поиске",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.suggestionsEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(suggestionsEnabled = v) } },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 1,
                    count = 4,
                    title = "только https",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.httpsOnlyEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(httpsOnlyEnabled = v) } },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 2,
                    count = 4,
                    title = "сторонние cookies",
                    trailing = {
                        SereneGlassSwitch(
                            checked = !settings.blockThirdPartyCookies,
                            onCheckedChange = { allow -> onUpdateSettings { it.copy(blockThirdPartyCookies = !allow) } },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 3,
                    count = 4,
                    title = "тёмный режим сайтов",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.algorithmicDarkeningDefault,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(algorithmicDarkeningDefault = v) } },
                        )
                    },
                )
            }

            item { Spacer(Modifier.height(10.dp)) }
            item { SereneSectionHeader("фильтры") }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 1,
                    title = "блокировка рекламы",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.adblockEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(adblockEnabled = v) } },
                        )
                    },
                )
            }
            itemsIndexed(filterLists, key = { _, f -> f.id }) { idx, list ->
                SereneGroupRow(
                    index = idx,
                    count = filterLists.size,
                    title = list.name,
                    subtitle = if (list.ruleCount > 0) "${list.ruleCount} правил" else list.url,
                    trailing = {
                        SereneGlassSwitch(
                            checked = list.enabled,
                            onCheckedChange = { v -> onToggleFilterList(list.id, v) },
                        )
                    },
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sereneRowSurface(SereneShapes.Capsule, palette.surfaceRow, palette.rimTop)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (customFilterUrl.isEmpty()) {
                            Text(
                                text = "https://.../list.txt",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary.copy(alpha = 0.65f),
                            )
                        }
                        BasicTextField(
                            value = customFilterUrl,
                            onValueChange = { customFilterUrl = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SereneGlassPrimaryButton(
                        text = "добавить",
                        onClick = {
                            if (customFilterUrl.isNotBlank()) {
                                onAddCustomFilterList(customFilterUrl.trim())
                                customFilterUrl = ""
                            }
                        },
                    )
                }
            }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 1,
                    title = "обновить фильтры",
                    onClick = onRefreshFiltersNow,
                )
            }

            if (userscripts.isNotEmpty()) {
                item { Spacer(Modifier.height(10.dp)) }
                item { SereneSectionHeader("скрипты") }
                itemsIndexed(userscripts, key = { _, s -> s.id }) { idx, script ->
                    SereneGroupRow(
                        index = idx,
                        count = userscripts.size,
                        title = script.name,
                        subtitle = script.matchPatterns,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onDeleteUserscript(script.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = SerenadeIcons.Trash,
                                        contentDescription = "delete",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                SereneGlassSwitch(
                                    checked = script.enabled,
                                    onCheckedChange = { v -> onToggleUserscript(script.id, v) },
                                )
                            }
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
            item { SereneSectionHeader("приложение") }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 2,
                    title = "проверить обновления",
                    onClick = onCheckUpdates,
                )
            }
            item {
                SereneGroupRow(
                    index = 1,
                    count = 2,
                    title = "serenade://flags",
                    onClick = onOpenFlags,
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}
