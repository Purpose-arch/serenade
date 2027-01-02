package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.media.update.GitHubReleaseInfo
import kotlin.math.roundToInt
import java.util.Locale

data class InAppUpdateState(
    val release: GitHubReleaseInfo,
    val currentVersion: String,
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val readyToInstall: Boolean = false,
    val error: String? = null,
)

@Composable
fun InAppUpdateDialogHost(
    updateState: InAppUpdateState?,
    onStartDownload: () -> Unit,
    onInstallReady: () -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSerenePalette.current
    val motionMode = rememberMotionMode()
    var retainedState by remember { mutableStateOf(updateState) }
    val dialogTransition = remember { androidx.compose.animation.core.MutableTransitionState(updateState != null) }
    dialogTransition.targetState = updateState != null
    LaunchedEffect(updateState, dialogTransition.isIdle, dialogTransition.currentState) {
        if (updateState != null) {
            retainedState = updateState
        } else if (dialogTransition.isIdle && !dialogTransition.currentState) {
            retainedState = null
        }
    }

    val cardEnter = when (motionMode) {
        SereneMotionMode.FULL -> fadeIn(SereneMotion.MorphSpring) +
            scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.MorphSpring)
        SereneMotionMode.REDUCED, SereneMotionMode.OFF -> fadeIn(SereneMotion.modeAwareFade(motionMode))
    }
    val cardExit = when (motionMode) {
        SereneMotionMode.FULL -> fadeOut(SereneMotion.SettleSpring) +
            scaleOut(targetScale = 0.96f, animationSpec = SereneMotion.SettleSpring)
        SereneMotionMode.REDUCED, SereneMotionMode.OFF -> fadeOut(SereneMotion.modeAwareFade(motionMode))
    }

    AnimatedVisibility(
        visibleState = dialogTransition,
        enter = fadeIn(SereneMotion.modeAwareFade(motionMode)),
        exit = fadeOut(SereneMotion.modeAwareFade(motionMode)),
    ) {
        val state = retainedState ?: return@AnimatedVisibility
        val release = state.release
        val hasApk = release.apkDownloadUrl != null
        val badge = if (release.prerelease) " · beta" else ""
        val notes = release.body.trim().lines()
            .filter { it.isNotBlank() }
            .take(5)
            .joinToString("\n")
            .take(260)

        val message = buildString {
            append("${state.currentVersion.lowercase(Locale.ROOT)} → ${release.tagName.lowercase(Locale.ROOT)}$badge")
            if (notes.isNotBlank()) {
                append("\n\n")
                append(notes)
            }
            if (state.error != null) {
                append("\n\n")
                append(state.error.lowercase(Locale.ROOT))
            }
        }

        val rawFraction = if (state.totalBytes > 0L) {
            (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val smoothFraction by animateFloatAsState(
            targetValue = rawFraction,
            animationSpec = if (motionMode == SereneMotionMode.FULL) {
                SereneMotion.TouchSpring
            } else {
                SereneMotion.modeAwareFade(motionMode)
            },
            label = "updateDownloadProgress",
        )

        MonochromeDialogFrame(
            title = stringResource(R.string.update_available, release.tagName),
            message = message,
            onDismiss = onDismiss,
            extraContent = if (state.isDownloading) {
                {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.textSecondary.copy(alpha = 0.2f)),
                        ) {
                            val barWidth = if (state.downloadedBytes > 0L) smoothFraction.coerceAtLeast(0.02f) else 0f
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barWidth)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(palette.accent),
                            )
                        }
                        val progressLabel = if (state.totalBytes > 0L) {
                            val pct = (smoothFraction * 100f).roundToInt().coerceIn(0, 100)
                            "$pct% · ${formatShortBytes(state.downloadedBytes)} / ${formatShortBytes(state.totalBytes)}"
                        } else {
                            formatShortBytes(state.downloadedBytes)
                        }
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = palette.textSecondary,
                        )
                    }
                }
            } else {
                null
            },
            secondaryLabel = if (state.isDownloading) null else stringResource(R.string.later),
            onSecondary = if (state.isDownloading) null else onDismiss,
            primaryLabel = when {
                state.isDownloading -> stringResource(R.string.cancel)
                state.readyToInstall -> stringResource(R.string.install)
                hasApk -> stringResource(R.string.update_now)
                else -> stringResource(R.string.open)
            },
            onPrimary = when {
                state.isDownloading -> onDismiss
                state.readyToInstall -> onInstallReady
                hasApk -> onStartDownload
                else -> { { onOpenReleasePage(release.htmlUrl) } }
            },
            cardModifier = Modifier.animateEnterExit(enter = cardEnter, exit = cardExit),
        )
    }
}
