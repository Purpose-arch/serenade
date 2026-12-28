package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.BuildConfig
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.FilterListEntity
import dev.purpose.serenade.data.db.UserscriptEntity
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.design.components.SereneGlassPrimaryButton
import dev.purpose.serenade.design.components.SereneGlassSwitch
import dev.purpose.serenade.design.components.SereneInsetDivider
import dev.purpose.serenade.design.components.SereneInsetGroupCard
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneLiquidSegmentedControl
import dev.purpose.serenade.design.components.SereneSectionFooter
import dev.purpose.serenade.design.components.SereneSectionHeader
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion

/**
 * Full iOS 15 Inset Grouped rebuild of Settings:
 * - Calm translucent navigation bar with centered title and scroll-linked hairline divider.
 * - Rounded `10.dp` grouped cards with `0.5.dp` inset dividers aligned to text start.
 * - Classic iOS 15 capsule toggles, segmented controls, and subtle trailing chevrons.
 */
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
    val listState = rememberLazyListState()
    val showNavDivider by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }
    var customFilterUrl by remember { mutableStateOf("") }

    val groupedBg = if (palette.isDark) {
        palette.background
    } else {
        Color(0xFFF2F2F7)
    }
    val navDividerColor by animateColorAsState(
        targetValue = if (showNavDivider) {
            if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.8f)
        } else {
            Color.Transparent
        },
        animationSpec = SereneMotion.ColorTween,
        label = "navDivider",
    )

    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        // iOS 15 centered navigation bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (showNavDivider) palette.surfaceGlass else groupedBg)
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClose,
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = SerenadeIcons.Back,
                        contentDescription = "back",
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "назад",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.accent,
                    )
                }

                Text(
                    text = stringResource(R.string.settings).lowercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(navDividerColor),
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // 1. Appearance
            item {
                Column {
                    SereneSectionHeader("оформление")
                    SereneInsetGroupCard {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SereneLiquidSegmentedControl(
                                items = listOf(
                                    "PURE_MONOCHROME" to "mono",
                                    "IOS_26_GLASS" to "glass",
                                    "GRAPHITE" to "graphite",
                                ),
                                selected = settings.themePreset,
                                onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
                            )
                            SereneLiquidSegmentedControl(
                                items = listOf(
                                    "IOS_CLASSIC" to "classic",
                                    "MATERIAL_YOU" to "you",
                                    "OLED_PURE" to "oled",
                                ),
                                selected = settings.themePreset,
                                onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
                            )
                            Spacer(Modifier.height(2.dp))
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
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "liquid glass",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.liquidGlassEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(liquidGlassEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "адресная строка",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                            )
                            SereneLiquidSegmentedControl(
                                items = listOf(
                                    AddressBarPosition.TOP to "сверху",
                                    AddressBarPosition.BOTTOM to "снизу",
                                ),
                                selected = settings.addressBarPosition,
                                onSelect = { pos -> onUpdateSettings { it.copy(addressBarPosition = pos) } },
                            )
                        }
                    }
                    SereneSectionFooter("бар автоматически подстраивает цвет под ближайшие 5% страницы")
                }
            }

            // 2. Privacy & Sites
            item {
                Column {
                    SereneSectionHeader("приватность и сайты")
                    SereneInsetGroupCard {
                        SereneInsetRow(
                            title = "подсказки в поиске",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.suggestionsEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(suggestionsEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "только https",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.httpsOnlyEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(httpsOnlyEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "сторонние cookies",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = !settings.blockThirdPartyCookies,
                                    onCheckedChange = { allow ->
                                        onUpdateSettings { it.copy(blockThirdPartyCookies = !allow) }
                                    },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "тёмный режим сайтов",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.algorithmicDarkeningDefault,
                                    onCheckedChange = { v ->
                                        onUpdateSettings { it.copy(algorithmicDarkeningDefault = v) }
                                    },
                                )
                            },
                        )
                    }
                    SereneSectionFooter("тёмный режим автоматически отключается на страницах входа и капчи")
                }
            }

            // 3. Adblock & Filter Lists
            item {
                Column {
                    SereneSectionHeader("фильтры и защита")
                    SereneInsetGroupCard {
                        SereneInsetRow(
                            title = "блокировка рекламы",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.adblockEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(adblockEnabled = v) } },
                                )
                            },
                        )
                        filterLists.forEach { list ->
                            SereneInsetDivider()
                            SereneInsetRow(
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
                        SereneInsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.surfaceSubtle.copy(alpha = 0.7f))
                                    .padding(horizontal = 12.dp),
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
                                enabled = customFilterUrl.isNotBlank(),
                                onClick = {
                                    if (customFilterUrl.isNotBlank()) {
                                        onAddCustomFilterList(customFilterUrl.trim())
                                        customFilterUrl = ""
                                    }
                                },
                            )
                        }
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "обновить фильтры",
                            titleColor = palette.accent,
                            onClick = onRefreshFiltersNow,
                            trailing = {
                                Icon(
                                    imageVector = SerenadeIcons.Reload,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(17.dp),
                                )
                            },
                        )
                    }
                }
            }

            // 4. Userscripts (only if present)
            if (userscripts.isNotEmpty()) {
                item {
                    Column {
                        SereneSectionHeader("скрипты")
                        SereneInsetGroupCard {
                            userscripts.forEachIndexed { idx, script ->
                                if (idx > 0) SereneInsetDivider()
                                SereneInsetRow(
                                    title = script.name,
                                    subtitle = script.matchPatterns,
                                    trailing = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = { onDeleteUserscript(script.id) },
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = SerenadeIcons.Trash,
                                                    contentDescription = "delete",
                                                    tint = palette.danger,
                                                    modifier = Modifier.size(17.dp),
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
                    }
                }
            }

            // 5. About & Flags
            item {
                Column {
                    SereneSectionHeader("о приложении")
                    SereneInsetGroupCard {
                        SereneInsetRow(
                            title = "проверить обновления",
                            onClick = onCheckUpdates,
                            trailing = {
                                Icon(
                                    imageVector = SerenadeIcons.Forward,
                                    contentDescription = null,
                                    tint = palette.textSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "serenade://flags",
                            onClick = onOpenFlags,
                            trailing = {
                                Icon(
                                    imageVector = SerenadeIcons.Forward,
                                    contentDescription = null,
                                    tint = palette.textSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                    SereneSectionFooter("serenade ${BuildConfig.VERSION_NAME.lowercase()}")
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
