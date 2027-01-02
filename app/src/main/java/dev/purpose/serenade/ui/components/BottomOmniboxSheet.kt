package dev.purpose.serenade.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.repository.OmniboxSuggestion
import dev.purpose.serenade.design.components.sereneTactileCapsule
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneDockPhysics
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keyboard-anchored omnibox with smooth vertical glide, swipe-down-to-dismiss,
 * off-main-thread clipboard filtering, and gentle scale settle.
 */
@Composable
fun BottomOmniboxSheet(
    visible: Boolean,
    initialText: String,
    suggestionsEnabled: Boolean,
    suggestions: List<OmniboxSuggestion>,
    onQueryChanged: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

        val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDraggingSheet by remember { mutableStateOf(false) }
    val dragLiveOffsetY = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val currentDragY = { if (isDraggingSheet) dragLiveOffsetY.floatValue else dragOffsetY.value }
    val predictiveBackScale = remember { Animatable(1f) }
    var isRendered by remember { mutableStateOf(visible) }
    var imeWasVisible by remember { mutableStateOf(false) }

    val imeBottomPx = WindowInsets.ime.getBottom(densityObj)
    val isImeVisible = imeBottomPx > 0

    var field by remember {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length),
            ),
        )
    }
    LaunchedEffect(visible, initialText) {
        if (visible) {
            field = TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length),
            )
        }
    }

    // Read & filter clipboard off the main thread; ignore giant or multi-line dumps.
    var clipText by remember { mutableStateOf("") }
    LaunchedEffect(visible) {
        if (!visible) {
            clipText = ""
            return@LaunchedEffect
        }
        val candidate = withContext(Dispatchers.IO) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val desc = cm?.primaryClipDescription ?: return@runCatching ""
                val hasText = desc.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                    desc.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_HTML)
                if (!hasText) return@runCatching ""
                val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                if (raw.isNotEmpty() && raw.length <= 200 && '\n' !in raw && '\r' !in raw) raw else ""
            }.getOrDefault("")
        }
        clipText = candidate
    }

    val dismissNow = {
        imeWasVisible = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    androidx.activity.compose.PredictiveBackHandler(enabled = visible) { progressFlow ->
        dragOffsetY.stop()
        predictiveBackScale.stop()
        try {
            progressFlow.collect { event ->
                val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                dragOffsetY.snapTo(p * 42f * density)
                predictiveBackScale.snapTo(1f - 0.05f * p)
            }
            dismissNow()
        } catch (_: kotlinx.coroutines.CancellationException) {
            scope.launch { predictiveBackScale.animateTo(1f, SereneMotion.SettleSpring) }
            scope.launch { dragOffsetY.animateTo(0f, SereneMotion.SettleSpring) }
        }
    }

    LaunchedEffect(visible, isImeVisible) {
        if (!visible) {
            imeWasVisible = false
            return@LaunchedEffect
        }
        if (isImeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            // Confirm IME remains collapsed on the next frame to avoid auto-closing on brief flicker.
            withFrameNanos { }
            if (visible && imeBottomPx == 0 && !isImeVisible) {
                dismissNow()
            }
        }
    }

    LaunchedEffect(visible, isRendered) {
        if (visible && isRendered) {
            withFrameNanos { }
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            isRendered = true
            imeWasVisible = false
            dragOffsetY.snapTo(0f)
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = SereneMotion.SearchOpenSpring,
                )
            }
        } else if (isRendered) {
            imeWasVisible = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            if (reducedMotion) {
                progress.snapTo(0f)
            } else {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = SereneMotion.SearchCloseSpring,
                )
            }
            dragOffsetY.snapTo(0f)
            predictiveBackScale.snapTo(1f)
            isRendered = false
        }
    }

    if (!isRendered) return

    val dismissThresholdPx = 56f * density

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                val dragFade = (1f - (currentDragY() / (180f * density))).coerceIn(0f, 1f)
                alpha = (p * dragFade).coerceIn(0f, 1f)
            }
            .background(Color.Black.copy(alpha = if (palette.isDark) 0.44f else 0.20f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissNow,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .graphicsLayer {
                    val p = progress.value
                    val inv = 1f - p
                    translationY = (if (reducedMotion) 0f else inv * 52f * density) + currentDragY()
                    val baseScale = if (reducedMotion) 1f else 0.965f + 0.035f * p
                    val s = baseScale * predictiveBackScale.value
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                }
                .pointerInput(dismissThresholdPx) {
                    val vt = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            vt.resetTracking()
                            dragLiveOffsetY.floatValue = currentDragY()
                            isDraggingSheet = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.stop() }
                        },
                        onDragCancel = {
                            val current = dragLiveOffsetY.floatValue
                            isDraggingSheet = false
                            scope.launch {
                                dragOffsetY.snapTo(current)
                                dragOffsetY.animateTo(0f, SereneMotion.SettleSpring)
                            }
                        },
                        onDragEnd = {
                            val vy = vt.calculateVelocity().y
                            val current = dragLiveOffsetY.floatValue
                            isDraggingSheet = false
                            val projected = current + vy * 0.12f
                            if (projected > dismissThresholdPx) {
                                view.performSereneSegmentTick()
                                dismissNow()
                            } else {
                                scope.launch {
                                    dragOffsetY.snapTo(current)
                                    dragOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = SereneMotion.SettleSpring,
                                        initialVelocity = vy,
                                    )
                                }
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            vt.addPosition(change.uptimeMillis, change.position)
                            val raw = dragLiveOffsetY.floatValue + dragAmount
                            val damped = if (raw < 0f) {
                                -SereneDockPhysics.rubberBand(-raw, 24f * density)
                            } else {
                                raw
                            }
                            change.consume()
                            dragLiveOffsetY.floatValue = damped
                        },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = suggestionsEnabled && suggestions.isNotEmpty(),
                enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 160)) +
                    androidx.compose.animation.expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = if (motionMode == SereneMotionMode.FULL) SereneMotion.SpatialSizeSpring else SereneMotion.modeAwareFade(motionMode),
                    ),
                exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 120)) +
                    androidx.compose.animation.shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = if (motionMode == SereneMotionMode.FULL) SereneMotion.SpatialSizeSpring else SereneMotion.modeAwareFade(motionMode),
                    ),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .sereneGlass(
                            shape = SereneShapes.Outer,
                            fillColor = palette.surfaceElevated.copy(alpha = 0.96f),
                            rimTop = palette.rimTop,
                            rimBottom = palette.rimBottom,
                        )
                        .padding(vertical = 6.dp),
                    reverseLayout = true,
                ) {
                    itemsIndexed(suggestions, key = { _, it -> it.url }) { index, item ->
                        val itemReveal = remember(item.url) {
                            Animatable(if (motionMode != SereneMotionMode.FULL) 1f else 0f)
                        }
                        LaunchedEffect(item.url, motionMode) {
                            if (motionMode != SereneMotionMode.FULL) {
                                itemReveal.snapTo(1f)
                                return@LaunchedEffect
                            }
                            val stagger = SereneMotion.staggerDelayMs(index).toLong()
                            if (stagger > 0L) delay(stagger)
                            itemReveal.animateTo(1f, SereneMotion.MorphSpring)
                        }
                        val rowInteraction = remember(item.url) { MutableInteractionSource() }
                        val rowPressed by rowInteraction.collectIsPressedAsState()
                        val rowBg by animateColorAsState(
                            targetValue = if (rowPressed) {
                                if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                            } else {
                                Color.Transparent
                            },
                            animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
                            label = "suggestionRowBg",
                        )
                        val rowScale by animateFloatAsState(
                            targetValue = if (rowPressed && motionMode == SereneMotionMode.FULL) 0.985f else 1f,
                            animationSpec = when {
                                motionMode == SereneMotionMode.OFF -> snap()
                                rowPressed -> SereneMotion.TouchSpring
                                else -> SereneMotion.SettleSpring
                            },
                            label = "suggestionRowScale",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .graphicsLayer {
                                    val rv = itemReveal.value
                                    alpha = rv.coerceIn(0f, 1f)
                                    scaleX = rowScale
                                    scaleY = rowScale
                                    if (!reducedMotion) {
                                        translationY = (1f - rv) * 10f * density
                                    }
                                }
                                .background(rowBg)
                                .clickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    onClick = {
                                        view.performSereneSegmentTick()
                                        imeWasVisible = false
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        onSubmit(item.url)
                                    },
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (item.isBookmark) SerenadeIcons.BookmarkFilled else SerenadeIcons.History,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.98f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.85.dp,
                    )
                    .padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = SerenadeIcons.Search,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = field.text.isEmpty(),
                        enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 120)),
                        exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 90)),
                    ) {
                        Text(
                            text = stringResource(R.string.search_or_url),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    BasicTextField(
                        value = field,
                        onValueChange = {
                            field = it
                            onQueryChanged(it.text)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                view.performSereneSegmentTick()
                                imeWasVisible = false
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                onSubmit(field.text)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = field.text.isNotEmpty(),
                    enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 120)) +
                        androidx.compose.animation.scaleIn(initialScale = 0.75f, animationSpec = SereneMotion.TouchSpring),
                    exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 100)) +
                        androidx.compose.animation.scaleOut(targetScale = 0.75f, animationSpec = SereneMotion.SettleSpring),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.18f,
                                maxDragDp = 8f,
                                glowAlpha = 0.24f,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    field = TextFieldValue("")
                                    onQueryChanged("")
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SerenadeIcons.Close,
                            contentDescription = "clear",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = clipText.isNotBlank(),
                    enter = androidx.compose.animation.fadeIn(SereneMotion.modeAwareFade(motionMode, 140)) +
                        androidx.compose.animation.scaleIn(initialScale = 0.75f, animationSpec = SereneMotion.TouchSpring),
                    exit = androidx.compose.animation.fadeOut(SereneMotion.modeAwareFade(motionMode, 100)) +
                        androidx.compose.animation.scaleOut(targetScale = 0.75f, animationSpec = SereneMotion.SettleSpring),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .sereneTactileCapsule(
                                shape = SereneShapes.Capsule,
                                pressScale = 1.18f,
                                maxDragDp = 8f,
                                glowColor = palette.accent,
                                glowAlpha = 0.26f,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    view.performSereneSegmentTick()
                                    imeWasVisible = false
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onSubmit(clipText)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SerenadeIcons.Paste,
                            contentDescription = stringResource(R.string.paste_and_go),
                            tint = palette.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
