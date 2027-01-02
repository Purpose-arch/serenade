package dev.purpose.serenade.ui.controllers

import android.app.Application
import dev.purpose.serenade.R
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.media.download.BlobDownloadSaver
import dev.purpose.serenade.media.download.DownloadOpener
import dev.purpose.serenade.media.download.DownloadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Isolated controller for HTTP downloads, `blob:`/`data:` persistence, completion toasts, and file opening.
 */
class DownloadsController(
    private val app: Application,
    private val repository: BrowserRepository,
    private val scope: CoroutineScope,
    private val onToast: (message: String, actionLabel: String?, onAction: (() -> Unit)?, onTap: (() -> Unit)?) -> Unit,
) {
    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val knownCompletedIds = mutableSetOf<Long>()
    private var initialized = false

    init {
        scope.launch {
            repository.downloads.collect { list ->
                if (!initialized) {
                    list.filter { it.status == "completed" }.forEach { knownCompletedIds.add(it.id) }
                    initialized = true
                    return@collect
                }
                val latest = list.firstOrNull {
                    it.status == "completed" && !it.localUri.isNullOrBlank() && knownCompletedIds.add(it.id)
                } ?: return@collect
                val openLabel = app.getString(R.string.open)
                val openAction = { open(latest.localUri, latest.mimeType, latest.fileName) }
                onToast(latest.fileName, openLabel, openAction, openAction)
            }
        }
    }

    fun enqueue(url: String, fileName: String, mimeType: String, userAgent: String?) {
        scope.launch {
            val id = repository.recordDownload(url, fileName, mimeType)
            DownloadWorker.enqueue(app, id, url, fileName, mimeType, userAgent)
        }
    }

    fun saveBlob(fileName: String, mimeType: String, dataUrl: String) {
        scope.launch(Dispatchers.IO) {
            val saved = BlobDownloadSaver.saveDataUrl(
                context = app,
                fileName = fileName,
                mimeType = mimeType,
                dataUrl = dataUrl,
            )
            if (saved != null) {
                val (savedUri, byteCount) = saved
                val marker = if (dataUrl.startsWith("data:", ignoreCase = true)) "data://local" else "blob://local"
                val id = repository.recordDownload(marker, fileName, mimeType)
                repository.updateDownload(id, byteCount, byteCount, "completed", savedUri)
            } else {
                onToast("could not save: $fileName", null, null, null)
            }
        }
    }

    fun open(localUri: String?, mimeType: String?, fileName: String?) {
        if (!DownloadOpener.open(app, localUri, mimeType, fileName)) {
            onToast("could not open file", null, null, null)
        }
    }
}
