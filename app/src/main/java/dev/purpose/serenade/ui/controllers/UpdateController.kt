package dev.purpose.serenade.ui.controllers

import android.app.Application
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.media.update.GitHubUpdateChecker
import dev.purpose.serenade.media.update.UpdateCheckResult
import dev.purpose.serenade.ui.BrowserFeatureActions
import dev.purpose.serenade.ui.components.InAppUpdateState
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Isolated controller for GitHub release update checks, APK download progress, and install intent.
 */
class UpdateController(
    private val app: Application,
    private val repository: BrowserRepository,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
) {
    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _updateState = MutableStateFlow<InAppUpdateState?>(null)
    val updateState: StateFlow<InAppUpdateState?> = _updateState.asStateFlow()

    private var downloadJob: Job? = null
    private var pendingApk: File? = null

    fun checkForUpdates(repoSlugOrUrl: String, currentVersion: String, includeBeta: Boolean) {
        if (_isChecking.value) return
        val slug = repoSlugOrUrl.trim()
        if (slug.isEmpty()) {
            onToast("update repository is not configured")
            return
        }
        _isChecking.value = true
        onToast("checking for updates...")
        scope.launch {
            val result = GitHubUpdateChecker.checkLatest(
                currentVersion = currentVersion,
                repoSlugOrUrl = slug,
                includeBetas = includeBeta,
                context = app,
                forceRefresh = true,
            )
            _isChecking.value = false
            when (result) {
                is UpdateCheckResult.Available -> _updateState.value = InAppUpdateState(result.release, currentVersion)
                is UpdateCheckResult.UpToDate -> {
                    val tag = result.latestTag?.lowercase(Locale.ROOT)
                    val msg = if (!tag.isNullOrBlank()) "you are up to date ($tag)" else "you are up to date"
                    onToast(msg)
                }
                is UpdateCheckResult.Error -> onToast("update check failed: ${result.message}")
            }
            repository.prefs.update { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
        }
    }

    fun startDownload() {
        val cur = _updateState.value ?: return
        if (cur.isDownloading) return
        downloadJob?.cancel()
        _updateState.value = cur.copy(
            isDownloading = true,
            downloadedBytes = 0L,
            totalBytes = cur.release.preferredApkAsset?.size ?: -1L,
            error = null,
        )
        downloadJob = scope.launch {
            val apk = BrowserFeatureActions.downloadUpdateApk(app, cur) { done, total ->
                _updateState.update { it?.copy(downloadedBytes = done, totalBytes = total) }
            }
            if (apk != null) {
                pendingApk = apk
                _updateState.update { it?.copy(isDownloading = false, readyToInstall = true) }
                if (!GitHubUpdateChecker.installApk(app, apk)) {
                    onToast("allow installs from this source")
                }
            } else {
                _updateState.update { it?.copy(isDownloading = false, error = "could not download update") }
            }
        }
    }

    fun installReady() {
        val apk = pendingApk ?: return
        if (!GitHubUpdateChecker.installApk(app, apk)) {
            onToast("allow installs from this source")
        }
    }

    fun dismiss() {
        downloadJob?.cancel()
        _updateState.value = null
    }
}
