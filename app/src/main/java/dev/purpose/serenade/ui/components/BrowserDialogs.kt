package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.SereneGlassPrimaryButton
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError

private val IosAlertShape = RoundedCornerShape(14.dp)
private val AlertEnterSpring = spring<Float>(dampingRatio = 0.80f, stiffness = 420f)
private val AlertExitSpring = spring<Float>(dampingRatio = 0.92f, stiffness = 520f)

/**
 * Calm iOS 15-style alert dialog with authentic `1.10 -> 1.0` scale-in entrance,
 * symmetric `1.0 -> 0.95` scale-out exit, hairline separators, and equal-width action cells.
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
) {
    val palette = LocalSerenePalette.current
    val dividerColor = if (palette.isDark) Color(0xFF38383A) else Color(0xFFC6C6C8).copy(alpha = 0.8f)
    val surfaceColor = if (palette.isDark) Color(0xF51E1E20) else Color(0xF7F9F9FB)
    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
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
                    text = title.lowercase(),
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
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onSecondary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = secondaryLabel.lowercase(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.accent,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .fillMaxHeight()
                            .background(dividerColor),
                    )
                }
                if (primaryLabel != null && onPrimary != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = primaryLabel.lowercase(),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryColor ?: palette.accent,
                        )
                    }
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
    onClearPermission: () -> Unit,
    onClearJsDialog: () -> Unit,
    onClearSslError: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    var retainedPermission by remember { mutableStateOf(permission) }
    var retainedJs by remember { mutableStateOf(jsDialog) }
    var retainedSsl by remember { mutableStateOf(sslError) }

    LaunchedEffect(permission) { if (permission != null) retainedPermission = permission }
    LaunchedEffect(jsDialog) { if (jsDialog != null) retainedJs = jsDialog }
    LaunchedEffect(sslError) { if (sslError != null) retainedSsl = sslError }

    AnimatedVisibility(
        visible = permission != null,
        enter = fadeIn(AlertEnterSpring) + scaleIn(initialScale = 1.10f, animationSpec = AlertEnterSpring),
        exit = fadeOut(AlertExitSpring) + scaleOut(targetScale = 0.95f, animationSpec = AlertExitSpring),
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
        )
    }

    AnimatedVisibility(
        visible = jsDialog != null,
        enter = fadeIn(AlertEnterSpring) + scaleIn(initialScale = 1.10f, animationSpec = AlertEnterSpring),
        exit = fadeOut(AlertExitSpring) + scaleOut(targetScale = 0.95f, animationSpec = AlertExitSpring),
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
        )
    }

    AnimatedVisibility(
        visible = sslError != null,
        enter = fadeIn(AlertEnterSpring) + scaleIn(initialScale = 1.10f, animationSpec = AlertEnterSpring),
        exit = fadeOut(AlertExitSpring) + scaleOut(targetScale = 0.95f, animationSpec = AlertExitSpring),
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
            text = stringResource(R.string.tab_crashed).lowercase(),
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(18.dp))
        SereneGlassPrimaryButton(
            text = stringResource(R.string.reload).lowercase(),
            onClick = onReload,
        )
    }
}
