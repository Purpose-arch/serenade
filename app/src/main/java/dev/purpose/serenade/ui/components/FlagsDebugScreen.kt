package dev.purpose.serenade.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.adblock.AdblockManager
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.design.components.SereneLiquidSegmentedControl
import dev.purpose.serenade.design.components.SereneGlassSwitch
import dev.purpose.serenade.design.components.SereneInsetDivider
import dev.purpose.serenade.design.components.SereneInsetGroupCard
import dev.purpose.serenade.design.components.SereneInsetRow
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.components.SereneSectionHeader
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionState
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.engine.EngineBootstrap
import java.util.Locale

@Composable
fun FlagsDebugScreen(
    settings: BrowserSettings,
    liveWebViews: Int,
    adblockManager: AdblockManager,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    val context = LocalContext.current
    val caps = remember(context) { EngineBootstrap.inspectCapabilities(context) }
    val statsJson = remember(adblockManager, liveWebViews) { adblockManager.getEngineStatsJson() }
    val view = LocalView.current
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    val speedScales = remember { listOf(1f, 0.5f, 0.25f) }
    val speedLabels = remember { listOf("1x", "0.5x", "0.25x") }
    val currentSpeedIndex = speedScales.indexOfFirst {
        kotlin.math.abs(it - SereneMotionState.debugSpeedScale) < 0.01f
    }.coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        SereneIosNavBar(
            title = "serenade://flags",
            backLabel = stringResource(R.string.settings),
            onBack = onClose,
            showDivider = scrolled,
            backgroundColor = groupedBg,
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "engine") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader(stringResource(R.string.flags_engine))
                    SereneInsetGroupCard {
                        FlagValueRow(stringResource(R.string.flags_webview), caps.webViewVersion)
                        SereneInsetDivider()
                        FlagValueRow(stringResource(R.string.flags_android_api), caps.sdkInt.toString())
                        SereneInsetDivider()
                        FlagValueRow(stringResource(R.string.flags_active_webviews), "$liveWebViews / 4")
                        SereneInsetDivider()
                        SereneInsetRow(title = stringResource(R.string.filters), subtitle = statsJson)
                    }
                }
            }

            item(key = "motion") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader(stringResource(R.string.flags_motion_inspector))
                    SereneInsetGroupCard(modifier = Modifier.animateContentSize(SereneMotion.SpatialSizeSpring)) {
                        SereneInsetRow(
                            title = stringResource(R.string.flags_animation_speed),
                            subtitle = stringResource(R.string.flags_animation_speed_desc),
                            trailing = {
                                SereneLiquidSegmentedControl(
                                    items = speedScales.mapIndexed { i, v -> v to speedLabels[i] },
                                    selected = speedScales[currentSpeedIndex],
                                    onSelect = { chosen ->
                                        view.performSereneSegmentTick()
                                        SereneMotionState.debugSpeedScale = chosen
                                    },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = stringResource(R.string.flags_reset_motion_speed),
                            titleColor = palette.accent,
                            onClick = {
                                view.performSereneSegmentTick()
                                SereneMotionState.debugSpeedScale = 1f
                            },
                        )
                    }
                }
            }

            item(key = "capabilities") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader(stringResource(R.string.flags_capabilities))
                    SereneInsetGroupCard {
                        FlagValueRow("multi_profile", caps.multiProfile.toString())
                        SereneInsetDivider()
                        FlagValueRow("algorithmic_darkening", caps.algorithmicDarkening.toString())
                        SereneInsetDivider()
                        FlagValueRow("document_start_script", caps.documentStartScript.toString())
                        SereneInsetDivider()
                        FlagValueRow("service_worker_compat", caps.serviceWorkerCompat.toString())
                        SereneInsetDivider()
                        FlagValueRow("mute_audio", caps.audioMute.toString())
                        SereneInsetDivider()
                        FlagValueRow("back_forward_cache", caps.bfCache.toString())
                    }
                }
            }

            item(key = "experiments") {
                Column(modifier = Modifier.animateItem()) {
                    SereneSectionHeader(stringResource(R.string.flags_experiments))
                    SereneInsetGroupCard {
                        SereneInsetRow(
                            title = "back_forward_cache",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.bfCacheEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(bfCacheEnabled = v) } },
                                )
                            },
                        )
                        SereneInsetDivider()
                        SereneInsetRow(
                            title = "prefetching",
                            trailing = {
                                SereneGlassSwitch(
                                    checked = settings.prefetchEnabled,
                                    onCheckedChange = { v -> onUpdateSettings { it.copy(prefetchEnabled = v) } },
                                )
                            },
                        )
                    }
                }
            }

            item(key = "footer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FlagValueRow(label: String, value: String) {
    val palette = LocalSerenePalette.current
    SereneInsetRow(
        title = label,
        trailing = {
            Text(
                text = value.lowercase(Locale.ROOT),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
