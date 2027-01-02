package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.SereneDigitCounter
import dev.purpose.serenade.design.components.SereneIosNavBar
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import androidx.compose.runtime.LaunchedEffect
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.delay

data class ExtractedTextBlock(
    val id: Int,
    val text: String,
    val kind: String = "text",
)

private val BlockCardShape = RoundedCornerShape(16.dp)
private val WhitespaceRegex = Regex("\\s+")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageTextExtractorSheet(
    blocks: List<ExtractedTextBlock>,
    isLoading: Boolean,
    onCopySelected: (String, Int) -> Unit,
    onSaveSelected: (String, Int) -> Unit,
    onCopySingle: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val groupedBg = if (palette.isDark) palette.background else Color(0xFFF2F2F7)
    val cardBg = if (palette.isDark) Color(0xFF1A1A1F) else Color(0xFFFFFFFF)
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    var searchQuery by remember { mutableStateOf("") }
    val selectedIds = remember(blocks) { mutableStateListOf<Int>() }

    val filteredBlocks by remember(blocks, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (q.isEmpty()) blocks else blocks.filter { it.text.contains(q, ignoreCase = true) }
        }
    }

    val allFilteredSelected by remember(filteredBlocks) {
        derivedStateOf {
            filteredBlocks.isNotEmpty() && filteredBlocks.all { it.id in selectedIds }
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(groupedBg)
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SereneIosNavBar(
                title = stringResource(R.string.text_blocks),
                onBack = onClose,
                showDivider = scrolled,
                backgroundColor = groupedBg,
                trailing = if (filteredBlocks.isNotEmpty()) {
                    {
                        Text(
                            text = stringResource(
                                if (allFilteredSelected) R.string.deselect_all else R.string.select_all,
                            ).lowercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                            modifier = Modifier
                                .sereneTactileCapsule(
                                    shape = SereneShapes.Capsule,
                                    pressScale = 1.06f,
                                    maxDragDp = 4f,
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        view.performSereneSegmentTick()
                                        if (allFilteredSelected) {
                                            selectedIds.removeAll(filteredBlocks.map { it.id }.toSet())
                                        } else {
                                            filteredBlocks.forEach { b ->
                                                if (b.id !in selectedIds) selectedIds.add(b.id)
                                            }
                                        }
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    null
                },
            )

            if (!isLoading && blocks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(SereneShapes.Capsule)
                            .background(if (palette.isDark) Color(0xFF232329) else Color(0xFFE5E5EA))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = SerenadeIcons.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.filter_blocks).lowercase(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary.copy(alpha = 0.7f),
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(SereneMotion.modeAwareFade(motionMode, 120)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.75f, animationSpec = SereneMotion.TouchSpring),
                            exit = fadeOut(SereneMotion.modeAwareFade(motionMode, 100)) +
                                androidx.compose.animation.scaleOut(targetScale = 0.75f, animationSpec = SereneMotion.SettleSpring),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .sereneTactileCapsule(
                                        shape = SereneShapes.Capsule,
                                        pressScale = 1.18f,
                                        maxDragDp = 4f,
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            view.performSereneSegmentTick()
                                            searchQuery = ""
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = SerenadeIcons.Close,
                                    contentDescription = "clear",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SereneDigitCounter(
                            count = selectedIds.size,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = "/${blocks.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            androidx.compose.animation.Crossfade(
                targetState = when {
                    isLoading -> "loading"
                    filteredBlocks.isEmpty() -> "empty"
                    else -> "list"
                },
                animationSpec = SereneMotion.modeAwareFade(motionMode, 180),
                label = "textExtractorState",
            ) { state ->
                when (state) {
                    "loading" -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    "empty" -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.no_text_found).lowercase(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = if (selectedIds.isNotEmpty()) 96.dp else 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(filteredBlocks, key = { _, b -> b.id }) { index, block ->
                            val blockReveal = remember(block.id) {
                                Animatable(if (motionMode != SereneMotionMode.FULL) 1f else 0f)
                            }
                            LaunchedEffect(block.id, motionMode) {
                                if (motionMode != SereneMotionMode.FULL) {
                                    blockReveal.snapTo(1f)
                                    return@LaunchedEffect
                                }
                                val stagger = SereneMotion.staggerDelayMs(index).toLong()
                                if (stagger > 0L) delay(stagger)
                                blockReveal.animateTo(1f, SereneMotion.MorphSpring)
                            }
                            val isSelected = block.id in selectedIds
                            val cardInteraction = remember(block.id) { MutableInteractionSource() }
                            val cardPressed by cardInteraction.collectIsPressedAsState()
                            val cardPressScale by animateFloatAsState(
                                targetValue = if (cardPressed && motionMode == SereneMotionMode.FULL) 0.985f else 1f,
                                animationSpec = when {
                                    motionMode == SereneMotionMode.OFF -> snap()
                                    cardPressed -> SereneMotion.TouchSpring
                                    else -> SereneMotion.SettleSpring
                                },
                                label = "blockPressScale",
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (isSelected) {
                                    palette.accent
                                } else {
                                    if (palette.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
                                },
                                animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                                label = "blockBorder",
                            )
                            val fillColor by animateColorAsState(
                                targetValue = if (isSelected) {
                                    palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.10f)
                                } else {
                                    cardBg
                                },
                                animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                                label = "blockFill",
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .graphicsLayer {
                                        val rv = blockReveal.value
                                        alpha = rv.coerceIn(0f, 1f)
                                        scaleX = cardPressScale
                                        scaleY = cardPressScale
                                        if (!reducedMotion) {
                                            translationY = (1f - rv) * 14f
                                        }
                                    }
                                    .clip(BlockCardShape)
                                    .background(fillColor, BlockCardShape)
                                    .border(
                                        width = if (isSelected) 1.2.dp else 0.6.dp,
                                        color = borderColor,
                                        shape = BlockCardShape,
                                    )
                                    .combinedClickable(
                                        interactionSource = cardInteraction,
                                        indication = null,
                                        onClick = {
                                            view.performSereneSegmentTick()
                                            if (isSelected) selectedIds.remove(block.id) else selectedIds.add(block.id)
                                        },
                                        onLongClick = {
                                            view.performSereneSegmentTick()
                                            onCopySingle(block.text)
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val checkScale by animateFloatAsState(
                                    targetValue = if (isSelected) 1f else 0.88f,
                                    animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.TouchSpring,
                                    label = "checkScale",
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(20.dp)
                                        .graphicsLayer { scaleX = checkScale; scaleY = checkScale }
                                        .clip(CircleShape)
                                        .background(if (isSelected) palette.accent else Color.Transparent)
                                        .border(
                                            width = 1.4.dp,
                                            color = if (isSelected) palette.accent else palette.textSecondary.copy(alpha = 0.45f),
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = isSelected,
                                        enter = fadeIn(SereneMotion.modeAwareFade(motionMode, 120)) +
                                            androidx.compose.animation.scaleIn(initialScale = 0.6f, animationSpec = SereneMotion.TouchSpring),
                                        exit = fadeOut(SereneMotion.modeAwareFade(motionMode, 100)) +
                                            androidx.compose.animation.scaleOut(targetScale = 0.6f, animationSpec = SereneMotion.SettleSpring),
                                    ) {
                                        Icon(
                                            imageVector = SerenadeIcons.Check,
                                            contentDescription = null,
                                            tint = if (palette.isDark) Color.Black else Color.White,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }

                                val textStyle = when (block.kind) {
                                    "heading" -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    "code" -> MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                                    else -> MaterialTheme.typography.bodyMedium
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (block.kind != "text") {
                                        Text(
                                            text = block.kind,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = palette.accent.copy(alpha = 0.78f),
                                        )
                                    }
                                    Text(
                                        text = block.text,
                                        style = textStyle,
                                        color = palette.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Floating Liquid Glass action bar when >= 1 block is selected
        AnimatedVisibility(
            visible = selectedIds.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            enter = if (reducedMotion) {
                fadeIn(SereneMotion.modeAwareFade(motionMode))
            } else {
                fadeIn(SereneMotion.SearchOpenSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.SearchOpenOffsetSpring,
                        initialOffsetY = { it },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(SereneMotion.modeAwareFade(motionMode))
            } else {
                fadeOut(SereneMotion.SearchCloseSpring) +
                    slideOutVertically(
                        animationSpec = SereneMotion.SearchCloseOffsetSpring,
                        targetOffsetY = { it },
                    )
            },
        ) {
            val orderedSelected = blocks.filter { it.id in selectedIds }
            val combinedText = orderedSelected.joinToString("\n\n") { it.text }
            val wordCount = remember(combinedText) {
                combinedText.trim().split(WhitespaceRegex).count { it.isNotEmpty() }
            }
            Row(
                modifier = Modifier
                    .shadow(
                        elevation = 14.dp,
                        shape = SereneShapes.Capsule,
                        ambientColor = Color.Black.copy(alpha = 0.28f),
                        spotColor = Color.Black.copy(alpha = 0.28f),
                    )
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.96f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.75.dp,
                        specularTopAlpha = 0.10f,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f, maxDragDp = 4f)
                        .clip(SereneShapes.Capsule)
                        .background(palette.accent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onCopySelected(combinedText, orderedSelected.size)
                            },
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = SerenadeIcons.Copy,
                        contentDescription = null,
                        tint = if (palette.isDark) Color.Black else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${stringResource(R.string.copy).lowercase()} · $wordCount w",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (palette.isDark) Color.Black else Color.White,
                    )
                }

                Row(
                    modifier = Modifier
                        .sereneTactileCapsule(shape = SereneShapes.Capsule, pressScale = 1.05f, maxDragDp = 4f)
                        .clip(SereneShapes.Capsule)
                        .background(if (palette.isDark) Color(0xFF2B2B33) else Color(0xFFE9E9EE))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                view.performSereneSegmentTick()
                                onSaveSelected(combinedText, orderedSelected.size)
                            },
                        )
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = SerenadeIcons.SaveFile,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.save).lowercase(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary,
                    )
                }
            }
        }
    }
}
