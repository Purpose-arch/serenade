package dev.purpose.serenade.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.components.SereneGlassPillChip
import dev.purpose.serenade.design.components.SereneGlassPrimaryButton
import dev.purpose.serenade.design.icons.SerenadeIcons
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.sereneGlass
import dev.purpose.serenade.design.theme.sereneRowSurface
import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError

@Composable
fun MonochromeDialogFrame(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit,
) {
    val palette = LocalSerenePalette.current
    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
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
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .sereneGlass(
                    shape = SereneShapes.Outer,
                    fillColor = palette.surfaceElevated.copy(alpha = 0.98f),
                    rimTop = palette.rimTop,
                    rimBottom = palette.rimBottom,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            extraContent?.invoke()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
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

    if (permission != null) {
        MonochromeDialogFrame(
            title = permission.origin,
            message = permission.message,
            onDismiss = {
                permission.onDeny()
                onClearPermission()
            },
        ) {
            SereneGlassPillChip(stringResource(R.string.deny), false, {
                permission.onDeny()
                onClearPermission()
            })
            Spacer(Modifier.width(8.dp))
            SereneGlassPrimaryButton(stringResource(R.string.allow), {
                permission.onAllow()
                onClearPermission()
            })
        }
    }

    if (jsDialog != null) {
        var promptText by remember(jsDialog) {
            mutableStateOf(if (jsDialog is PendingJsDialog.Prompt) jsDialog.defaultValue else "")
        }
        MonochromeDialogFrame(
            title = jsDialog.origin,
            message = when (jsDialog) {
                is PendingJsDialog.Alert -> jsDialog.message
                is PendingJsDialog.Confirm -> jsDialog.message
                is PendingJsDialog.Prompt -> jsDialog.message
            },
            onDismiss = {
                when (jsDialog) {
                    is PendingJsDialog.Alert -> jsDialog.onDismiss()
                    is PendingJsDialog.Confirm -> jsDialog.onResult(false)
                    is PendingJsDialog.Prompt -> jsDialog.onResult(null)
                }
                onClearJsDialog()
            },
            extraContent = if (jsDialog is PendingJsDialog.Prompt) {
                {
                    BasicTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .sereneRowSurface(SereneShapes.Inner, palette.surfaceRow, palette.rimTop)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            } else {
                null
            },
        ) {
            when (jsDialog) {
                is PendingJsDialog.Alert -> {
                    SereneGlassPrimaryButton(stringResource(R.string.ok), {
                        jsDialog.onDismiss()
                        onClearJsDialog()
                    })
                }
                is PendingJsDialog.Confirm -> {
                    SereneGlassPillChip(stringResource(R.string.cancel), false, {
                        jsDialog.onResult(false)
                        onClearJsDialog()
                    })
                    Spacer(Modifier.width(8.dp))
                    SereneGlassPrimaryButton(stringResource(R.string.ok), {
                        jsDialog.onResult(true)
                        onClearJsDialog()
                    })
                }
                is PendingJsDialog.Prompt -> {
                    SereneGlassPillChip(stringResource(R.string.cancel), false, {
                        jsDialog.onResult(null)
                        onClearJsDialog()
                    })
                    Spacer(Modifier.width(8.dp))
                    SereneGlassPrimaryButton(stringResource(R.string.ok), {
                        jsDialog.onResult(promptText)
                        onClearJsDialog()
                    })
                }
            }
        }
    }

    if (sslError != null) {
        MonochromeDialogFrame(
            title = stringResource(R.string.insecure_connection),
            message = "${sslError.origin}\n${sslError.reason}",
            onDismiss = {
                sslError.onBack()
                onClearSslError()
            },
        ) {
            SereneGlassPillChip(stringResource(R.string.proceed_once), false, {
                sslError.onProceedOnce()
                onClearSslError()
            })
            Spacer(Modifier.width(8.dp))
            SereneGlassPrimaryButton(stringResource(R.string.back), {
                sslError.onBack()
                onClearSslError()
            })
        }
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
            text = stringResource(R.string.tab_crashed),
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(18.dp))
        SereneGlassPrimaryButton(
            text = stringResource(R.string.reload),
            onClick = onReload,
        )
    }
}
