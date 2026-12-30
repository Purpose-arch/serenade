package dev.purpose.serenade.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.purpose.serenade.adblock.BlockedEvent
import dev.purpose.serenade.design.components.SereneDigitCounter
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.AnimatedDisclosureChevron
import dev.purpose.serenade.design.icons.AnimatedSecurityLockIcon
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.performSereneToggle
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Per-site info & privacy dashboard sheet with smooth `Spatial` height expansion
 * for tracker details, `Touch` feedback on controls, and animated lock/counter glyphs.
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
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    var showTrackerDetails by remember { mutableStateOf(false) }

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
            .animateContentSize(
                animationSpec = if (motionMode == SereneMotionMode.FULL) {
                    SereneMotion.SpatialSizeSpring
                } else {
                    SereneMotion.modeAwareFade(motionMode)
                },
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedSecurityLockIcon(
                isSecure = isHttps,
                tint = if (isHttps) palette.success else palette.warning,
                size = 18.dp,
            )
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
                    .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f, maxDragDp = 4f)
                    .clip(SereneShapes.Capsule)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SiteStatPill(label = "blocked", count = blockedCount, modifier = Modifier.weight(1f))
            SiteStatPill(label = "hidden rules", count = userRuleCount, modifier = Modifier.weight(1f))
        }

        if (recentBlocked.isNotEmpty()) {
            val detailsInteraction = remember { MutableInteractionSource() }
            val detailsPressed by detailsInteraction.collectIsPressedAsState()
            val detailsBg by animateColorAsState(
                targetValue = if (detailsPressed) {
                    palette.surfaceRow.copy(alpha = 0.88f)
                } else {
                    palette.surfaceRow.copy(alpha = 0.55f)
                },
                animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                label = "trackerDetailsBg",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .sereneTactileCapsule(shape = RoundedCornerShape(14.dp), pressScale = 1.02f, maxDragDp = 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(detailsBg)
                    .clickable(
                        interactionSource = detailsInteraction,
                        indication = null,
                        onClick = {
                            view.performSereneSegmentTick()
                            showTrackerDetails = !showTrackerDetails
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (showTrackerDetails) "hide tracker details" else "show tracker details (${recentBlocked.size})",
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    AnimatedDisclosureChevron(
                        expanded = showTrackerDetails,
                        tint = palette.textSecondary,
                        size = 14.dp,
                    )
                }
                if (showTrackerDetails) {
                    recentBlocked.take(6).forEach { ev ->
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
        }

        SiteActionButton(
            text = if (isRelaxed) "restore protection for this site" else "site broken? pause protection",
            onClick = {
                view.performSereneToggle(!isRelaxed)
                onToggleRelaxation()
            },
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
    count: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceRow.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        SereneDigitCounter(
            count = count,
            color = palette.textPrimary,
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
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
            .sereneTactileCapsule(shape = RoundedCornerShape(12.dp), pressScale = 1.03f, maxDragDp = 4f)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceRow.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
