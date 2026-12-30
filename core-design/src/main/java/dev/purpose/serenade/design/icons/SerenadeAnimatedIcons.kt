package dev.purpose.serenade.design.icons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.rememberMotionMode
import kotlinx.coroutines.delay

/**
 * Animated glyph components for Section 10 of TODO.md.
 * All frame-by-frame motion lives in `graphicsLayer { ... }` (zero recomposition)
 * and degrades cleanly across `FULL` / `REDUCED` / `OFF`.
 */
@Composable
fun AnimatedReloadStopIcon(
    isLoading: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val mode = rememberMotionMode()
    val spinAngle = if (isLoading && mode == SereneMotionMode.FULL) {
        val infinite = rememberInfiniteTransition(label = "reloadSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 920, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "reloadAngle",
        ).value
    } else {
        0f
    }

    AnimatedContent(
        targetState = isLoading,
        modifier = modifier.size(size),
        transitionSpec = {
            if (mode == SereneMotionMode.FULL) {
                (fadeIn(SereneMotion.TouchSpring) + scaleIn(initialScale = 0.72f, animationSpec = SereneMotion.TouchSpring))
                    .togetherWith(
                        fadeOut(SereneMotion.SettleSpring) + scaleOut(targetScale = 0.72f, animationSpec = SereneMotion.SettleSpring),
                    )
            } else {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            }
        },
        label = "reloadStopMorph",
    ) { loading ->
        Icon(
            imageVector = if (loading) SerenadeIcons.Stop else SerenadeIcons.Reload,
            contentDescription = if (loading) "stop" else "reload",
            tint = tint,
            modifier = Modifier
                .size(size)
                .graphicsLayer { rotationZ = if (loading) 0f else spinAngle },
        )
    }
}

@Composable
fun AnimatedBookmarkIcon(
    bookmarked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val mode = rememberMotionMode()
    val scale by animateFloatAsState(
        targetValue = if (bookmarked) 1.0f else 0.96f,
        animationSpec = if (mode == SereneMotionMode.FULL) {
            SereneMotion.TouchSpring
        } else {
            SereneMotion.modeAwareFade(mode)
        },
        label = "bookmarkPop",
    )
    AnimatedContent(
        targetState = bookmarked,
        modifier = modifier.size(size),
        transitionSpec = {
            if (mode == SereneMotionMode.FULL) {
                (fadeIn(SereneMotion.TouchSpring) + scaleIn(initialScale = 0.76f, animationSpec = SereneMotion.MorphSpring))
                    .togetherWith(fadeOut(SereneMotion.SettleSpring) + scaleOut(targetScale = 0.80f))
            } else {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            }
        },
        label = "bookmarkMorph",
    ) { saved ->
        Icon(
            imageVector = if (saved) SerenadeIcons.BookmarkFilled else SerenadeIcons.Bookmark,
            contentDescription = if (saved) "remove bookmark" else "add bookmark",
            tint = tint,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

@Composable
fun AnimatedSecurityLockIcon(
    isSecure: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    val mode = rememberMotionMode()
    AnimatedContent(
        targetState = isSecure,
        modifier = modifier.size(size),
        transitionSpec = {
            if (mode == SereneMotionMode.FULL) {
                (fadeIn(SereneMotion.TouchSpring) + scaleIn(initialScale = 0.82f, animationSpec = SereneMotion.TouchSpring))
                    .togetherWith(fadeOut(SereneMotion.SettleSpring) + scaleOut(targetScale = 0.82f))
            } else {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            }
        },
        label = "lockMorph",
    ) { secure ->
        Icon(
            imageVector = if (secure) SerenadeIcons.Lock else SerenadeIcons.LockOpen,
            contentDescription = if (secure) "secure connection" else "insecure connection",
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
fun AnimatedCopyCheckIcon(
    copiedTrigger: Int,
    tint: Color,
    accentTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    resetAfterMs: Long = 1500L,
) {
    val mode = rememberMotionMode()
    var showCheck by remember { mutableStateOf(false) }

    LaunchedEffect(copiedTrigger) {
        if (copiedTrigger == 0) return@LaunchedEffect
        showCheck = true
        delay(resetAfterMs)
        showCheck = false
    }

    AnimatedContent(
        targetState = showCheck,
        modifier = modifier.size(size),
        transitionSpec = {
            if (mode == SereneMotionMode.FULL) {
                (fadeIn(SereneMotion.TouchSpring) + scaleIn(initialScale = 0.72f, animationSpec = SereneMotion.TouchSpring))
                    .togetherWith(fadeOut(SereneMotion.SettleSpring) + scaleOut(targetScale = 0.72f))
            } else {
                fadeIn(SereneMotion.modeAwareFade(mode)) togetherWith fadeOut(SereneMotion.modeAwareFade(mode))
            }
        },
        label = "copyCheckMorph",
    ) { checked ->
        Icon(
            imageVector = if (checked) SerenadeIcons.Check else SerenadeIcons.Copy,
            contentDescription = if (checked) "copied" else "copy",
            tint = if (checked) accentTint else tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
fun AnimatedDisclosureChevron(
    expanded: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
) {
    val mode = rememberMotionMode()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (mode == SereneMotionMode.FULL) {
            SereneMotion.TouchSpring
        } else {
            SereneMotion.modeAwareFade(mode)
        },
        label = "chevronRot",
    )
    Icon(
        imageVector = SerenadeIcons.Forward,
        contentDescription = null,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation },
    )
}

/** Subtle living lift for `SerenadeIcons.TextBlocks` when PageTextExtractorSheet expands. */
@Composable
fun AnimatedTextBlocksIcon(
    active: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val mode = rememberMotionMode()
    val shiftY by animateFloatAsState(
        targetValue = if (active) -1.5f else 0f,
        animationSpec = if (mode == SereneMotionMode.FULL) SereneMotion.TouchSpring else SereneMotion.modeAwareFade(mode),
        label = "textBlocksShift",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = if (mode == SereneMotionMode.FULL) SereneMotion.TouchSpring else SereneMotion.modeAwareFade(mode),
        label = "textBlocksScale",
    )
    Icon(
        imageVector = SerenadeIcons.TextBlocks,
        contentDescription = "page text",
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = shiftY
                scaleX = scale
                scaleY = scale
            },
    )
}

/** Calm pulsing presence for `SerenadeIcons.Picker` while element hide/zap mode is active. */
@Composable
fun AnimatedPickerIcon(
    active: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val mode = rememberMotionMode()
    val pulseScale = if (active && mode == SereneMotionMode.FULL) {
        val infinite = rememberInfiniteTransition(label = "pickerPulse")
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = SereneMotion.EaseInOut),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pickerPulseScale",
        ).value
    } else {
        1f
    }
    Icon(
        imageVector = SerenadeIcons.Picker,
        contentDescription = "element picker",
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            },
    )
}
