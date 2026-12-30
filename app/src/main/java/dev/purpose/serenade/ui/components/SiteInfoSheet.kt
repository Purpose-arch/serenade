package dev.purpose.serenade.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.purpose.serenade.adblock.BlockedEvent
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Per-site info & privacy dashboard sheet (modeled after `ClintBrowser/siteinfo/SiteInfoSheet.kt`
 * and `duckduckgo-android/privacy-dashboard/`).
 * Displays lowercase UI strings aligned with Serenade's visual system.
 */
@Composable
fun SiteInfoSheet(
    host: String,
    isHttps: Boolean,
    blockedCount: Int,
    recentBlocked: List<BlockedEvent>,
    userRuleCount: Int,
    isRelaxed: Boolean,
    onToggleRelaxation: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenZapper: () -> Unit,
    onOpenUnpicker: () -> Unit,
    onClearUserRules: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .sereneGlass(
                shape = RoundedCornerShape(24.dp),
                fillColor = palette.surfaceElevated.copy(alpha = 0.96f),
                rimTop = palette.rimTop,
                rimBottom = palette.rimBottom,
                rimWidth = 0.8.dp,
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host.ifBlank { "new tab" }.lowercase(),
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isHttps) "https connection" else "not encrypted (http)",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
            Text(
                text = "done",
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(SereneShapes.Capsule)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SiteStatPill(label = "blocked", value = blockedCount.toString(), modifier = Modifier.weight(1f))
            SiteStatPill(label = "hidden rules", value = userRuleCount.toString(), modifier = Modifier.weight(1f))
        }

        if (recentBlocked.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceRow.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                recentBlocked.take(5).forEach { ev ->
                    Text(
                        text = "${ev.host} · ${ev.requestType}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        SiteActionButton(
            text = if (isRelaxed) "restore protection for this site" else "site broken? pause protection",
            onClick = onToggleRelaxation,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SiteActionButton(text = "hide element", onClick = onOpenPicker, modifier = Modifier.weight(1f))
            SiteActionButton(text = "zap element", onClick = onOpenZapper, modifier = Modifier.weight(1f))
        }

        if (userRuleCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SiteActionButton(text = "manage rules", onClick = onOpenUnpicker, modifier = Modifier.weight(1f))
                SiteActionButton(text = "clear all", onClick = onClearUserRules, modifier = Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun SiteStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceRow.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = value, color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(text = label, color = palette.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SiteActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    Text(
        text = text.lowercase(),
        color = palette.textPrimary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceRow.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
