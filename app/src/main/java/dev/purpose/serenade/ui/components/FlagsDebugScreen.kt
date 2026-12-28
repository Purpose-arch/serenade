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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.adblock.AdblockManager
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.design.components.SereneGlassSwitch
import dev.purpose.serenade.design.components.SereneGroupRow
import dev.purpose.serenade.design.components.SereneSectionHeader
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.engine.EngineBootstrap

@Composable
fun FlagsDebugScreen(
    settings: BrowserSettings,
    liveWebViews: Int,
    adblockManager: AdblockManager,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val context = LocalContext.current
    val caps = remember(context) { EngineBootstrap.inspectCapabilities(context) }
    val statsJson = remember(adblockManager, liveWebViews) { adblockManager.getEngineStatsJson() }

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
                text = "serenade://flags",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SereneTokens.GroupGap)) {
            item { SereneSectionHeader("engine") }
            item { SereneGroupRow(0, 4, "webview", subtitle = caps.webViewVersion) }
            item { SereneGroupRow(1, 4, "android api", subtitle = caps.sdkInt.toString()) }
            item { SereneGroupRow(2, 4, "активных webview", subtitle = "$liveWebViews / 4") }
            item { SereneGroupRow(3, 4, "фильтры", subtitle = statsJson) }

            item { Spacer(Modifier.height(10.dp)) }
            item { SereneSectionHeader("capabilities") }
            item { SereneGroupRow(0, 6, "multi_profile", subtitle = caps.multiProfile.toString()) }
            item { SereneGroupRow(1, 6, "algorithmic_darkening", subtitle = caps.algorithmicDarkening.toString()) }
            item { SereneGroupRow(2, 6, "document_start_script", subtitle = caps.documentStartScript.toString()) }
            item { SereneGroupRow(3, 6, "service_worker_compat", subtitle = caps.serviceWorkerCompat.toString()) }
            item { SereneGroupRow(4, 6, "mute_audio", subtitle = caps.audioMute.toString()) }
            item { SereneGroupRow(5, 6, "back_forward_cache", subtitle = caps.bfCache.toString()) }

            item { Spacer(Modifier.height(10.dp)) }
            item { SereneSectionHeader("эксперименты") }
            item {
                SereneGroupRow(
                    index = 0,
                    count = 2,
                    title = "back_forward_cache",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.bfCacheEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(bfCacheEnabled = v) } },
                        )
                    },
                )
            }
            item {
                SereneGroupRow(
                    index = 1,
                    count = 2,
                    title = "предзагрузка",
                    trailing = {
                        SereneGlassSwitch(
                            checked = settings.prefetchEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(prefetchEnabled = v) } },
                        )
                    },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
