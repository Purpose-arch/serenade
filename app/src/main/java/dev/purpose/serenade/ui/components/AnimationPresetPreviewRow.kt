package dev.purpose.serenade.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.components.SereneLiquidSegmentedControl
import dev.purpose.serenade.design.theme.AnimationPreset
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import kotlinx.coroutines.delay

/**
 * Interactive live preview of `AnimationPreset` (FULL / REDUCED / OFF) right inside SettingsScreen
 * so users immediately see the difference in motion, scale, and crossfade timing.
 */
@Composable
fun AnimationPresetPreviewRow(
    selectedPreset: String,
    onSelectPreset: (String) -> Unit,
) {
    val palette = LocalSerenePalette.current
    val activePreset = runCatching { AnimationPreset.valueOf(selectedPreset) }
        .getOrDefault(AnimationPreset.FULL)
    val previewMode = when (activePreset) {
        AnimationPreset.FULL -> SereneMotionMode.FULL
        AnimationPreset.REDUCED -> SereneMotionMode.REDUCED
        AnimationPreset.OFF -> SereneMotionMode.OFF
    }

    var pulse by remember { mutableStateOf(false) }
    LaunchedEffect(activePreset) {
        pulse = false
        delay(60)
        pulse = true
        delay(380)
        pulse = false
    }

    val slideFraction by animateFloatAsState(
        targetValue = if (pulse) 1f else 0f,
        animationSpec = when (previewMode) {
            SereneMotionMode.FULL -> SereneMotion.MorphSpring
            SereneMotionMode.REDUCED, SereneMotionMode.OFF -> SereneMotion.modeAwareFade(previewMode)
        },
        label = "animPreviewSlide",
    )
    val pillColor by animateColorAsState(
        targetValue = if (pulse) palette.accent else palette.accent.copy(alpha = 0.55f),
        animationSpec = SereneMotion.modeAwareFade(previewMode),
        label = "animPreviewColor",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "animations",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
            )
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 22.dp)
                    .clip(SereneShapes.Capsule)
                    .background(palette.surfaceSubtle.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 14.dp)
                        .graphicsLayer {
                            if (previewMode == SereneMotionMode.FULL) {
                                translationX = slideFraction * 40.dp.toPx()
                                scaleX = 1f + 0.14f * slideFraction
                                scaleY = 1f - 0.08f * slideFraction
                            } else {
                                alpha = 0.45f + 0.55f * slideFraction
                            }
                        }
                        .clip(SereneShapes.Capsule)
                        .background(pillColor),
                )
            }
        }
        SereneLiquidSegmentedControl(
            items = listOf(
                AnimationPreset.FULL.name to "full",
                AnimationPreset.REDUCED.name to "reduced",
                AnimationPreset.OFF.name to "off",
            ),
            selected = activePreset.name,
            onSelect = { onSelectPreset(it) },
        )
    }
}
