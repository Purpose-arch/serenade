package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.SereneGlassPrimaryButton
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError
import dev.purpose.serenade.ui.PendingExternalAppPrompt
import kotlinx.coroutines.launch
import java.util.Locale

private val IosAlertShape = RoundedCornerShape(24.dp)

@Composable
private fun DialogActionButton(
    label: String,
    color: Color,
    fontWeight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val view = LocalView.current
    val motionMode = rememberMotionMode()
    val reducedMotion = motionMode.prefersReducedMotion
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val labelScale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 1.09f else 1f,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> snap()
            pressed -> SereneMotion.TouchSpring
            else -> SereneMotion.SettleSpring
        },
        label = "dialogBtnScale",
    )
    val pressHighlight by animateColorAsState(
        targetValue = if (pressed) {
            if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
        } else {
            Color.Transparent
        },
        animationSpec = if (motionMode == SereneMotionMode.OFF) snap() else SereneMotion.ColorTween,
        label = "dialogBtnBg",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(pressHighlight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    view.performSereneSegmentTick()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.lowercase(Locale.ROOT),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = fontWeight),
            color = color,
            modifier = Modifier.graphicsLayer {
                scaleX = labelScale
                scaleY = labelScale
            },
        )
    }
}

/**
 * Calm iOS 15-style alert dialog with spring card pop and symmetrical grow-on-press buttons.
 */
@Composable
fun MonochromeDialogFrame(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    primaryColor: Color? = null,
    cardModifier: Modifier = Modifier,
) {
    val palette = LocalSerenePalette.current
    val dividerColor = if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.8f)
    val surfaceColor = palette.surfaceElevated.copy(alpha = if (palette.isDark) 0.96f else 0.97f)
    val motionMode = rememberMotionMode()
    val backScale = remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.activity.compose.PredictiveBackHandler(enabled = true) { progressFlow ->
        backScale.stop()
        try {
            progressFlow.collect { event ->
                val p = if (motionMode == SereneMotionMode.OFF) 0f else event.progress.coerceIn(0f, 1f)
                backScale.snapTo(1f - 0.08f * p)
            }
            onDismiss()
        } catch (_: kotlinx.coroutines.CancellationException) {
            scope.launch { backScale.animateTo(1f, SereneMotion.SettleSpring) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (palette.isDark) 0.42f else 0.20f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = cardModifier
                .graphicsLayer {
                    val s = backScale.value
                    scaleX = s
                    scaleY = s
                }
                .widthIn(min = 264.dp, max = 296.dp)
                .clip(IosAlertShape)
                .background(surfaceColor, IosAlertShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title.lowercase(Locale.ROOT),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                )
                if (extraContent != null) {
                    Spacer(Modifier.height(6.dp))
                    extraContent()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(dividerColor),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secondaryLabel != null && onSecondary != null) {
                    DialogActionButton(
                        label = secondaryLabel,
                        color = palette.accent,
                        modifier = Modifier.weight(1f),
                        onClick = onSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(dividerColor),
                    )
                }
                if (primaryLabel != null && onPrimary != null) {
                    DialogActionButton(
                        label = primaryLabel,
                        color = primaryColor ?: palette.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        onClick = onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
fun BrowserDialogsHost(
    permission: PendingPermissionPrompt?,
    jsDialog: PendingJsDialog?,
    sslError: PendingSslError?,
    externalApp: PendingExternalAppPrompt?,
    onClearPermission: () -> Unit,
    onClearJsDialog: () -> Unit,
    onClearSslError: () -> Unit,
    onClearExternalApp: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val motionMode = rememberMotionMode()
    var retainedPermission by remember { mutableStateOf(permission) }
    var retainedJs by remember { mutableStateOf(jsDialog) }
    var retainedSsl by remember { mutableStateOf(sslError) }
    var retainedExternalApp by remember { mutableStateOf(externalApp) }

    val permissionTransition = remember { androidx.compose.animation.core.MutableTransitionState(permission != null) }
    val jsTransition = remember { androidx.compose.animation.core.MutableTransitionState(jsDialog != null) }
    val sslTransition = remember { androidx.compose.animation.core.MutableTransitionState(sslError != null) }
    val externalAppTransition = remember { androidx.compose.animation.core.MutableTransitionState(externalApp != null) }

    permissionTransition.targetState = permission != null
    jsTransition.targetState = jsDialog != null
    sslTransition.targetState = sslError != null
    externalAppTransition.targetState = externalApp != null

    LaunchedEffect(permission, permissionTransition.isIdle, permissionTransition.currentState) {
        if (permission != null) {
            retainedPermission = permission
        } else if (permissionTransition.isIdle && !permissionTransition.currentState) {
            retainedPermission = null
        }
    }
    LaunchedEffect(jsDialog, jsTransition.isIdle, jsTransition.currentState) {
        if (jsDialog != null) {
            retainedJs = jsDialog
        } else if (jsTransition.isIdle && !jsTransition.currentState) {
            retainedJs = null
        }
    }
    LaunchedEffect(sslError, sslTransition.isIdle, sslTransition.currentState) {
        if (sslError != null) {
            retainedSsl = sslError
        } else if (sslTransition.isIdle && !sslTransition.currentState) {
            retainedSsl = null
        }
    }
    LaunchedEffect(externalApp, externalAppTransition.isIdle, externalAppTransition.currentState) {
        if (externalApp != null) {
            retainedExternalApp = externalApp
        } else if (externalAppTransition.isIdle && !externalAppTransition.currentState) {
            retainedExternalApp = null
        }
    }

    val enterFade = fadeIn(SereneMotion.modeAwareFade(motionMode, 180))
    val exitFade = fadeOut(SereneMotion.modeAwareFade(motionMode, 130))
    val cardEnter = when (motionMode) {
        SereneMotionMode.OFF -> fadeIn(snap())
        SereneMotionMode.REDUCED -> enterFade
        SereneMotionMode.FULL -> scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.MorphSpring) + enterFade
    }
    val cardExit = when (motionMode) {
        SereneMotionMode.OFF -> fadeOut(snap())
        SereneMotionMode.REDUCED -> exitFade
        SereneMotionMode.FULL -> scaleOut(targetScale = 0.96f, animationSpec = SereneMotion.SettleSpring) + exitFade
    }

    AnimatedVisibility(
        visibleState = permissionTransition,
        enter = enterFade,
        exit = exitFade,
    ) {
        val active = retainedPermission ?: return@AnimatedVisibility
        MonochromeDialogFrame(
            title = active.origin,
            message = active.message,
            onDismiss = {
                active.onDeny()
                onClearPermission()
            },
            secondaryLabel = stringResource(R.string.deny),
            onSecondary = {
                active.onDeny()
                onClearPermission()
            },
            primaryLabel = stringResource(R.string.allow),
            onPrimary = {
                active.onAllow()
                onClearPermission()
            },
            cardModifier = Modifier.animateEnterExit(enter = cardEnter, exit = cardExit),
        )
    }

    AnimatedVisibility(
        visibleState = jsTransition,
        enter = enterFade,
        exit = exitFade,
    ) {
        val active = retainedJs ?: return@AnimatedVisibility
        var promptText by remember(active) {
            mutableStateOf(if (active is PendingJsDialog.Prompt) active.defaultValue else "")
        }
        MonochromeDialogFrame(
            title = active.origin,
            message = when (active) {
                is PendingJsDialog.Alert -> active.message
                is PendingJsDialog.Confirm -> active.message
                is PendingJsDialog.Prompt -> active.message
            },
            onDismiss = {
                when (active) {
                    is PendingJsDialog.Alert -> active.onDismiss()
                    is PendingJsDialog.Confirm -> active.onResult(false)
                    is PendingJsDialog.Prompt -> active.onResult(null)
                }
                onClearJsDialog()
            },
            extraContent = if (active is PendingJsDialog.Prompt) {
                {
                    BasicTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.surfaceSubtle.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            } else {
                null
            },
            secondaryLabel = if (active is PendingJsDialog.Alert) null else stringResource(R.string.cancel),
            onSecondary = if (active is PendingJsDialog.Alert) {
                null
            } else {
                {
                    when (active) {
                        is PendingJsDialog.Confirm -> active.onResult(false)
                        is PendingJsDialog.Prompt -> active.onResult(null)
                        else -> Unit
                    }
                    onClearJsDialog()
                }
            },
            primaryLabel = stringResource(R.string.ok),
            onPrimary = {
                when (active) {
                    is PendingJsDialog.Alert -> active.onDismiss()
                    is PendingJsDialog.Confirm -> active.onResult(true)
                    is PendingJsDialog.Prompt -> active.onResult(promptText)
                }
                onClearJsDialog()
            },
            cardModifier = Modifier.animateEnterExit(enter = cardEnter, exit = cardExit),
        )
    }

    AnimatedVisibility(
        visibleState = sslTransition,
        enter = enterFade,
        exit = exitFade,
    ) {
        val active = retainedSsl ?: return@AnimatedVisibility
        MonochromeDialogFrame(
            title = stringResource(R.string.insecure_connection),
            message = "${active.origin}\n${active.reason}",
            onDismiss = {
                active.onBack()
                onClearSslError()
            },
            secondaryLabel = stringResource(R.string.proceed_once),
            onSecondary = {
                active.onProceedOnce()
                onClearSslError()
            },
            primaryLabel = stringResource(R.string.back),
            onPrimary = {
                active.onBack()
                onClearSslError()
            },
            cardModifier = Modifier.animateEnterExit(enter = cardEnter, exit = cardExit),
        )
    }

    AnimatedVisibility(
        visibleState = externalAppTransition,
        enter = enterFade,
        exit = exitFade,
    ) {
        val active = retainedExternalApp ?: return@AnimatedVisibility
        MonochromeDialogFrame(
            title = stringResource(R.string.open_in_app, active.appLabel),
            message = active.targetSummary.ifBlank { active.appLabel },
            onDismiss = {
                active.onStay()
                onClearExternalApp()
            },
            secondaryLabel = stringResource(R.string.stay_in_browser),
            onSecondary = {
                active.onStay()
                onClearExternalApp()
            },
            primaryLabel = stringResource(R.string.open),
            onPrimary = {
                active.onOpen()
                onClearExternalApp()
            },
            cardModifier = Modifier.animateEnterExit(enter = cardEnter, exit = cardExit),
        )
    }
}

@Composable
fun CrashRecoveryOverlay(onReload: () -> Unit) {
    val palette = LocalSerenePalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = SerenadeIcons.Alert,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(32.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.tab_crashed).lowercase(Locale.ROOT),
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(18.dp))
        SereneGlassPrimaryButton(
            text = stringResource(R.string.reload).lowercase(Locale.ROOT),
            onClick = onReload,
        )
    }
}
