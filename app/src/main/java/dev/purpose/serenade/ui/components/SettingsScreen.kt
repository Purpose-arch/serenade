package dev.purpose.serenade.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalView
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
import dev.purpose.serenade.design.components.rememberErrorShakeOffsetPx
import dev.purpose.serenade.design.components.sereneErrorShake
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.performSereneSegmentTick

/**
 * Minimal iOS 15 Inset Grouped Settings:
 * - Single clean scrollable list (no category tabs/splitting).
 * - Only 2 themes: graphite (dark) & glass (light).
 * - Site dark mode follows the app theme automatically (no separate toggle).
 * - No unused liquid glass toggle.
 * - Clean, low-noise sections focused on essential actions.
 */
@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    filterLists: List<FilterListEntity>,
    userscripts: List<UserscriptEntity>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToggleFilterList: (Long, Boolean) -> Unit,
    onAddCustomFilterList: (String) -> Unit,
    onDeleteCustomFilterList: (Long) -> Unit = {},
    onRefreshFiltersNow: () -> Unit,
    isRefreshingFilters: Boolean = false,
    onToggleUserscript: (Long, Boolean) -> Unit,
    onDeleteUserscript: (Long) -> Unit,
    onCheckUpdates: () -> Unit,
    isCheckingUpdates: Boolean = false,
    onOpenFlags: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    val showNavDivider by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }
    var customFilterUrl by remember { mutableStateOf("") }
    var filterErrorShakeKey by remember { mutableStateOf(0) }
    val filterErrorShakePx = rememberErrorShakeOffsetPx(filterErrorShakeKey)

    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    val navDividerColor by animateColorAsState(
        targetValue = if (showNavDivider) {
            if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.8f)
        } else {
            Color.Transparent
        },
        animationSpec = SereneMotion.ColorTween,
        label = "navDivider",
    )
    val navBgColor by animateColorAsState(
        targetValue = if (showNavDivider) palette.surfaceGlass else groupedBg,
        animationSpec = SereneMotion.ColorTween,
        label = "settingsNavBg",
    )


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
                .background(navBgColor)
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
                        .sereneTactileCapsule(shape = RoundedCornerShape(8.dp), pressScale = 1.08f, maxDragDp = 4f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onClose()
                            },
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
                        text = "back",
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
            // 1. Appearance (strictly 2 themes + address bar position)
            item(key = "appearance") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader("appearance")
                    SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "theme",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                            )
                            SereneLiquidSegmentedControl(
                                items = listOf(
                                    "GRAPHITE" to "dark",
                                    "GLASS" to "light",
                                ),
                                selected = when (settings.themePreset) {
                                    "GLASS" -> "GLASS"
                                    "GRAPHITE" -> "GRAPHITE"
                                    else -> if (palette.isDark) "GRAPHITE" else "GLASS"
                                },
                                onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
                            )
                        }
                        SereneInsetDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "address bar",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                            )
                            SereneLiquidSegmentedControl(
                                items = listOf(
                                    AddressBarPosition.TOP to "top",
                                    AddressBarPosition.BOTTOM to "bottom",
                                ),
                                selected = settings.addressBarPosition,
                                onSelect = { pos -> onUpdateSettings { it.copy(addressBarPosition = pos) } },
                            )
                        }
                    }
                }
            }

            // 2. Privacy (minimal, essential only)
            item(key = "privacy") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader("privacy")
                    SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
                        SereneInsetRow(
                            title = "search suggestions",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.suggestionsEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(suggestionsEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "https only",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.httpsOnlyEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(httpsOnlyEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "third-party cookies",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = !settings.blockThirdPartyCookies,
                                    onCheckedChange = { allow ->
                                        onUpdateSettings { it.copy(blockThirdPartyCookies = !allow) }
                                    },
                                )
                            },
                        )
                    }
                }
            }

            // 3. Adblock & Filter Lists
            item(key = "filters") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader("filters")
                    SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
                        SereneInsetRow(
                            title = "ad blocking",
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
                                subtitle = if (list.ruleCount > 0) "${list.ruleCount} rules" else list.url,
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (list.isCustom) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .sereneTactileCapsule(shape = RoundedCornerShape(10.dp), pressScale = 1.18f, maxDragDp = 4f)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = {
                                                            view.performSereneSegmentTick()
                                                            onDeleteCustomFilterList(list.id)
                                                        },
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
                                        }
                                        SereneGlassSwitch(
                                            checked = list.enabled,
                                            onCheckedChange = { v -> onToggleFilterList(list.id, v) },
                                        )
                                    }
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
                                    .sereneErrorShake(filterErrorShakePx)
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
                                text = "add",
                                enabled = customFilterUrl.isNotBlank(),
                                onClick = {
                                    val normalized = customFilterUrl.trim()
                                    if (normalized.startsWith("https://") || normalized.startsWith("http://")) {
                                        onAddCustomFilterList(normalized)
                                        customFilterUrl = ""
                                    } else {
                                        filterErrorShakeKey++
                                    }
                                },
                            )
                        }
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = if (isRefreshingFilters) "refreshing filters..." else "refresh filters",
                            titleColor = palette.accent,
                            onClick = if (isRefreshingFilters) null else onRefreshFiltersNow,
                            trailing = {
                                androidx.compose.animation.Crossfade(
                                    targetState = isRefreshingFilters,
                                    animationSpec = SereneMotion.modeAwareFade(
                                        dev.purpose.serenade.design.theme.rememberMotionMode(),
                                        150,
                                    ),
                                    label = "refreshFiltersTrailing",
                                ) { refreshing ->
                                    if (refreshing) {
                                        CircularProgressIndicator(
                                            color = palette.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = SerenadeIcons.Reload,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }

            // 4. Userscripts (only if present)
            if (userscripts.isNotEmpty()) {
                item(key = "userscripts") {
                    Column(modifier = Modifier.animateItem()) {
                        SereneSectionHeader("userscripts")
                        SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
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
                                                    .sereneTactileCapsule(shape = RoundedCornerShape(10.dp), pressScale = 1.18f, maxDragDp = 4f)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = {
                                                            view.performSereneSegmentTick()
                                                            onDeleteUserscript(script.id)
                                                        },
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

            // 5. About
            item(key = "about") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader("about")
                    SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
                        SereneInsetRow(
                            title = stringResource(R.string.beta_updates),
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.includeBetaUpdates,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(includeBetaUpdates = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = if (isCheckingUpdates) "checking updates..." else "check for updates",
                            titleColor = if (isCheckingUpdates) palette.textSecondary else palette.textPrimary,
                            onClick = if (isCheckingUpdates) null else onCheckUpdates,
                            trailing = {
                                androidx.compose.animation.Crossfade(
                                    targetState = isCheckingUpdates,
                                    animationSpec = SereneMotion.modeAwareFade(
                                        dev.purpose.serenade.design.theme.rememberMotionMode(),
                                        150,
                                    ),
                                    label = "checkUpdatesTrailing",
                                ) { checking ->
                                    if (checking) {
                                        CircularProgressIndicator(
                                            color = palette.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = SerenadeIcons.Forward,
                                            contentDescription = null,
                                            tint = palette.textSecondary.copy(alpha = 0.5f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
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
