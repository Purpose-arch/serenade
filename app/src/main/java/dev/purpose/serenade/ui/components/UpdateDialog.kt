package dev.purpose.serenade.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.R
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
import dev.purpose.serenade.media.update.GitHubReleaseInfo
import kotlin.math.roundToInt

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
    val reducedMotion = rememberPrefersReducedMotion()

    val cardEnter = if (reducedMotion) {
        fadeIn(tween(100))
    } else {
        scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f))
    }
    val cardExit = if (reducedMotion) {
        fadeOut(tween(80))
    } else {
        scaleOut(targetScale = 0.96f, animationSpec = tween(140))
    }

    AnimatedVisibility(
        visible = updateState != null,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140)),
    ) {
        val state = updateState ?: return@AnimatedVisibility
        val release = state.release
        val hasApk = release.apkDownloadUrl != null
        val badge = if (release.prerelease) " · beta" else ""
        val notes = release.body.trim().lines()
            .filter { it.isNotBlank() }
            .take(5)
            .joinToString("\n")
            .take(260)

        val message = buildString {
            append("${state.currentVersion.lowercase()} → ${release.tagName.lowercase()}$badge")
            if (notes.isNotBlank()) {
                append("\n\n")
                append(notes)
            }
            if (state.error != null) {
                append("\n\n")
                append(state.error.lowercase())
            }
        }

        val rawFraction = if (state.totalBytes > 0L) {
            (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val smoothFraction by animateFloatAsState(
            targetValue = rawFraction,
            animationSpec = tween(180, easing = SereneMotion.EaseOutCubic),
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(smoothFraction.coerceAtLeast(0.05f))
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
