package dev.purpose.serenade.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.performSereneToggle
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.design.theme.sereneGlass
import dev.purpose.serenade.design.theme.sereneRowSurface
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun <T> SereneLiquidSegmentedControl(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = SereneTokens.SegmentedHeight,
    enabled: Boolean = true,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    if (items.isEmpty()) return

    val currentItems by rememberUpdatedState(items)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val selectedIndex = items.indexOfFirst { it.first == selected }
    val hasSelection = selectedIndex >= 0
    val count = items.size
    var innerWidthPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableIntStateOf(selectedIndex.coerceAtLeast(0)) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.coerceAtLeast(0).toFloat()) }
    val animFraction = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    val pillSpring = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 480f) }
    val reducedMotion = rememberPrefersReducedMotion()

    LaunchedEffect(selectedIndex, isDragging, reducedMotion) {
        if (!isDragging && selectedIndex >= 0) {
            dragIndex = selectedIndex
            if (reducedMotion) {
                animFraction.snapTo(selectedIndex.toFloat())
            } else {
                animFraction.animateTo(selectedIndex.toFloat(), pillSpring)
            }
        }
    }

    val activeIdx = if (isDragging) dragIndex else selectedIndex
    val dragSlopPx = with(density) { 6.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .sereneRowSurface(
                shape = SereneShapes.Capsule,
                fillColor = palette.surfaceSubtle,
                borderColor = palette.rimTop.copy(alpha = 0.45f),
                borderWidth = 0.6.dp,
            )
            .clip(SereneShapes.Capsule)
            .padding(4.dp),
    ) {
        val slotWidthPx = if (innerWidthPx > 0) (innerWidthPx.toFloat() / count) else 1f
        val slotWidthDp = with(density) { slotWidthPx.toDp() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((height - 8.dp).coerceAtLeast(32.dp))
                .onSizeChanged { innerWidthPx = it.width }
                .pointerInput(count, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val slot = width / count
                        val startX = down.position.x
                        var moved = false
                        var releasedNormally = false
                        dragIndex = (startX / slot).toInt().coerceIn(0, count - 1)
                        dragFraction = animFraction.value
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    releasedNormally = change.position.y in -60f..(size.height + 60f)
                                    break
                                }
                                if (!moved && abs(change.position.x - startX) > dragSlopPx) {
                                    moved = true
                                    isDragging = true
                                    view.performSereneSegmentTick()
                                }
                                if (moved) {
                                    dragFraction = ((change.position.x / slot) - 0.5f)
                                        .coerceIn(0f, (count - 1).toFloat())
                                    val nextIdx = (change.position.x / slot).toInt().coerceIn(0, count - 1)
                                    if (nextIdx != dragIndex) {
                                        dragIndex = nextIdx
                                        view.performSereneSegmentTick()
                                    }
                                    change.consume()
                                }
                            }
                        } finally {
                            val finalIdx = dragIndex.coerceIn(0, count - 1)
                            if (moved) {
                                val frac = dragFraction.coerceIn(0f, (count - 1).toFloat())
                                scope.launch { animFraction.snapTo(frac) }
                            }
                            isDragging = false
                            if (releasedNormally && finalIdx < currentItems.size) {
                                val chosen = currentItems[finalIdx].first
                                if (chosen != currentSelected) {
                                    view.performSereneSegmentTick()
                                    currentOnSelect(chosen)
                                }
                            }
                        }
                    }
                },
        ) {
            if (innerWidthPx > 0 && (hasSelection || isDragging)) {
                Box(
                    modifier = Modifier
                        .offset {
                            val frac = if (isDragging) dragFraction else animFraction.value
                            IntOffset((frac * slotWidthPx).roundToInt(), 0)
                        }
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .sereneGlass(
                            shape = SereneShapes.Capsule,
                            fillColor = if (palette.isDark) Color(0x3DFFFFFF) else Color.White,
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                            rimWidth = 0.7.dp,
                            specularTopAlpha = if (palette.isDark) 0.10f else 0.04f,
                        ),
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, (_, label) ->
                    val isActive = index == activeIdx
                    val textColor by animateColorAsState(
                        targetValue = if (isActive) palette.textPrimary else palette.textSecondary,
                        animationSpec = SereneMotion.ColorTween,
                        label = "segText",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SereneGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val reducedMotion = rememberPrefersReducedMotion()
    var pressed by remember { mutableStateOf(false) }
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChange by rememberUpdatedState(onCheckedChange)

    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.accent else palette.surfaceSubtle,
        animationSpec = SereneMotion.ColorTween,
        label = "swTrack",
    )
    val checkedProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "swProg",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "swOff",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && !reducedMotion) 29.dp else 24.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "swW",
    )
    val thumbFill = if (checked && AdaptiveColorUtils.isLightSurface(palette.accent)) {
        Color.Black
    } else {
        Color.White
    }
    val effectiveOffset = (thumbOffset - (thumbWidth - 24.dp) * checkedProgress).coerceIn(0.dp, 22.dp)

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
            .clip(SereneShapes.Capsule)
            .background(trackColor, SereneShapes.Capsule)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var released = false
                    pressed = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                released = change.position.x in -60f..(size.width + 60f) &&
                                    change.position.y in -60f..(size.height + 60f)
                                change.consume()
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        pressed = false
                        if (released) {
                            val next = !currentChecked
                            view.performSereneToggle(next)
                            currentOnChange(next)
                        }
                    }
                }
            }
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = effectiveOffset)
                .size(width = thumbWidth, height = 24.dp)
                .shadow(elevation = 2.dp, shape = SereneShapes.Capsule)
                .sereneGlass(
                    shape = SereneShapes.Capsule,
                    fillColor = thumbFill,
                    rimTop = Color.White.copy(alpha = if (thumbFill == Color.Black) 0.25f else 1f),
                    rimBottom = Color(0x22000000),
                    rimWidth = 0.5.dp,
                    specularTopAlpha = 0.14f,
                ),
        )
    }
}

@Composable
fun SereneGlassCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val reducedMotion = rememberPrefersReducedMotion()
    val fill by animateColorAsState(
        targetValue = if (checked) palette.accent else Color.Transparent,
        animationSpec = SereneMotion.ColorTween,
        label = "chkFill",
    )
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "chkDraw",
    )
    val checkPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    val markColor = if (AdaptiveColorUtils.isLightSurface(palette.accent)) Color.Black else Color.White

    Box(
        modifier = modifier
            .size(24.dp)
            .semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(checked)
            }
            .sereneGlass(
                shape = SereneShapes.Capsule,
                fillColor = fill,
                rimTop = if (checked) palette.specularLine else palette.textSecondary.copy(alpha = 0.45f),
                rimBottom = if (checked) palette.accent else palette.textSecondary.copy(alpha = 0.35f),
                rimWidth = 1.2.dp,
                specularTopAlpha = if (checked) 0.10f else 0f,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (progress > 0.01f) {
            Canvas(modifier = Modifier.size(13.dp)) {
                checkPath.reset()
                checkPath.moveTo(size.width * 0.16f, size.height * 0.52f)
                checkPath.lineTo(size.width * 0.41f, size.height * 0.78f)
                checkPath.lineTo(size.width * 0.85f, size.height * 0.24f)
                pathMeasure.setPath(checkPath, false)
                segmentPath.reset()
                pathMeasure.getSegment(0f, pathMeasure.length * progress, segmentPath, true)
                drawPath(
                    path = segmentPath,
                    color = markColor,
                    style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
fun SereneGlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = LocalSerenePalette.current.accent,
    contentColor: Color = if (AdaptiveColorUtils.isLightSurface(containerColor)) {
        Color.Black
    } else {
        Color.White
    },
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(SereneTokens.IconButtonSize)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .semantics { role = Role.Button }
            .sereneTactileCapsule(
                enabled = enabled,
                shape = SereneShapes.Capsule,
                pressScale = 1.06f,
                glowColor = Color.White,
                glowAlpha = 0.22f,
            )
            .sereneGlass(
                shape = SereneShapes.Capsule,
                fillColor = containerColor,
                rimTop = Color(0x66FFFFFF),
                rimBottom = Color(0x14000000),
                rimWidth = 0.65.dp,
                specularTopAlpha = 0.12f,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun SereneGlassPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = LocalSerenePalette.current.accent,
) {
    val palette = LocalSerenePalette.current
    val bg by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.22f) else palette.surfaceRow,
        animationSpec = SereneMotion.ColorTween,
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) palette.textPrimary else palette.textSecondary,
        animationSpec = SereneMotion.ColorTween,
        label = "chipFg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.60f) else palette.rimTop,
        animationSpec = SereneMotion.ColorTween,
        label = "chipBorder",
    )
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .semantics { role = Role.Button }
            .sereneTactileCapsule(
                enabled = enabled,
                shape = SereneShapes.Capsule,
                pressScale = 1.055f,
                glowColor = accentColor,
                glowAlpha = 0.16f,
            )
            .sereneRowSurface(
                shape = SereneShapes.Capsule,
                fillColor = bg,
                borderColor = border,
                borderWidth = 0.75.dp,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = SereneTokens.PillPaddingH, vertical = SereneTokens.PillPaddingV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
