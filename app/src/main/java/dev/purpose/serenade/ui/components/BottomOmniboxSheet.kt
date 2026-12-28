package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.data.repository.OmniboxSuggestion
import dev.purpose.serenade.design.components.SereneGlassPillChip
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.sereneGlass

/**
 * Keyboard-anchored omnibox with smooth GPU-only enter/exit (zero layout fight with IME).
 * Single Back gesture clears focus, hides keyboard, and smoothly dismisses the bar — even when
 * Android's IME intercepts the Back gesture before BackHandler.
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
    val densityObj = LocalDensity.current
    val density = densityObj.density
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val progress = remember { Animatable(0f) }
    var isRendered by remember { mutableStateOf(visible) }
    var imeWasVisible by remember { mutableStateOf(false) }

    val imeBottomPx = WindowInsets.ime.getBottom(densityObj)
    val isImeVisible = imeBottomPx > 0

    var field by remember(initialText, visible) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length),
            ),
        )
    }
    val clipText = remember(visible) {
        if (visible) clipboard.getText()?.text?.trim().orEmpty() else ""
    }

    val dismissNow = {
        imeWasVisible = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    BackHandler(enabled = visible) {
        dismissNow()
    }

    // If the user dismissed the keyboard with the system back gesture while omnibox is open,
    // close the omnibox immediately so one back gesture always leaves search.
    LaunchedEffect(visible, isImeVisible) {
        if (!visible) {
            imeWasVisible = false
            return@LaunchedEffect
        }
        if (isImeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            dismissNow()
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            isRendered = true
            imeWasVisible = false
            withFrameNanos { }
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = SereneMotion.SearchOpenSpring,
            )
        } else if (isRendered) {
            imeWasVisible = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            progress.animateTo(
                targetValue = 0f,
                animationSpec = SereneMotion.SearchCloseSpring,
            )
            isRendered = false
        }
    }

    if (!isRendered) return

    val p = progress.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = p }
            .background(Color.Black.copy(alpha = 0.50f))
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
                    val inv = 1f - p
                    translationY = inv * 38f * density
                    val scale = (0.94f + 0.06f * p).coerceIn(0.90f, 1.02f)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    alpha = p.coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (suggestionsEnabled && suggestions.isNotEmpty()) {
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
                    items(suggestions, key = { it.url }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    imeWasVisible = false
                                    keyboardController?.hide()
                                    onSubmit(item.url)
                                }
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

            if (suggestionsEnabled && clipText.isNotBlank()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    SereneGlassPillChip(
                        label = stringResource(R.string.paste_and_go),
                        selected = false,
                        onClick = {
                            imeWasVisible = false
                            keyboardController?.hide()
                            onSubmit(clipText)
                        },
                    )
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
                    .padding(horizontal = 18.dp),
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
                    if (field.text.isEmpty()) {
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
                if (field.text.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable {
                                field = TextFieldValue("")
                                onQueryChanged("")
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SerenadeIcons.Close,
                            contentDescription = "clear",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
