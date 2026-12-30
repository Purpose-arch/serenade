package dev.purpose.serenade.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.purpose.serenade.adblock.AdblockManager
import dev.purpose.serenade.adblock.FilterUpdateWorker
import dev.purpose.serenade.data.db.BookmarkEntity
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.data.db.DownloadEntity
import dev.purpose.serenade.data.db.FilterListEntity
import dev.purpose.serenade.data.db.HistoryEntryEntity
import dev.purpose.serenade.data.db.UserscriptEntity
import dev.purpose.serenade.data.prefs.BrowserSettings
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.data.repository.OmniboxSuggestion
import dev.purpose.serenade.data.search.SearchResolver
import dev.purpose.serenade.design.components.SereneToastData
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.EngineBootstrap
import dev.purpose.serenade.engine.HardenedWebSettings
import dev.purpose.serenade.engine.PendingJsDialog
import dev.purpose.serenade.engine.PendingPermissionPrompt
import dev.purpose.serenade.engine.PendingSslError
import dev.purpose.serenade.engine.ThumbnailCache
import dev.purpose.serenade.engine.WebViewPool
import dev.purpose.serenade.R
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.purpose.serenade.media.download.DownloadOpener
import dev.purpose.serenade.media.download.DownloadWorker
import dev.purpose.serenade.media.download.ImageActionHelper
import dev.purpose.serenade.media.update.GitHubUpdateChecker
import dev.purpose.serenade.media.update.UpdateCheckResult
import dev.purpose.serenade.ui.components.ExtractedTextBlock
import dev.purpose.serenade.ui.components.InAppUpdateState
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BrowserRepository(application)
    val adblockManager = AdblockManager(application)
    val webViewPool = WebViewPool(application)
    val thumbnailCache = ThumbnailCache(application)

    val settings: StateFlow<BrowserSettings> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())
    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<HistoryEntryEntity>> = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val closedTabs: StateFlow<List<ClosedTabEntity>> = repository.closedTabs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val filterLists: StateFlow<List<FilterListEntity>> = repository.filterLists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val userscripts: StateFlow<List<UserscriptEntity>> = repository.userscripts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val initialTab = BrowserTab()
    private val _uiState = MutableStateFlow(BrowserUiState(tabs = listOf(initialTab), activeTabId = initialTab.id))
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val knownCompletedDownloadIds = mutableSetOf<Long>()
    private var downloadsInitialized = false
    private var suggestionsJob: kotlinx.coroutines.Job? = null
    private var updateDownloadJob: kotlinx.coroutines.Job? = null
    private var pendingUpdateApk: File? = null
    private var lastNormalTabId: String = initialTab.id
    private var lastPrivateTabId: String? = null
    private var persistTabsJob: kotlinx.coroutines.Job? = null
    private val elementRulesCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    init {
        EngineBootstrap.warmUp(application)
        adblockManager.installServiceWorkerInterceptor()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            adblockManager.initialize()
            repository.ensureDefaultFilterLists()
            FilterUpdateWorker.schedulePeriodic(application)
            repository.getAllElementRules().groupBy { it.host.lowercase() }.forEach { (h, list) ->
                elementRulesCache[h] = list.map { it.selector }
            }
            val savedTabs = BrowserFeatureActions.restoreBrowserTabs(repository.getOpenTabs())
            if (savedTabs != null) {
                val (tabs, activeId) = savedTabs
                val cur = _uiState.value
                if (cur.tabs.size == 1 && cur.tabs[0].id == initialTab.id && cur.tabs[0].isNewTab) {
                    lastNormalTabId = activeId
                    _uiState.update { it.copy(tabs = tabs, activeTabId = activeId, isPrivateMode = false) }
                    refreshBookmarkState()
                }
            }
        }
        viewModelScope.launch { settings.collect { s -> adblockManager.enabled = s.adblockEnabled } }
        viewModelScope.launch {
            repository.downloads.collect { list ->
                if (!downloadsInitialized) {
                    list.filter { it.status == "completed" }.forEach { knownCompletedDownloadIds.add(it.id) }
                    downloadsInitialized = true
                    return@collect
                }
                val newlyCompleted = list.filter {
                    it.status == "completed" && !it.localUri.isNullOrBlank() && knownCompletedDownloadIds.add(it.id)
                }
                val latest = newlyCompleted.firstOrNull() ?: return@collect
                val openLabel = getApplication<Application>().getString(R.string.open)
                val openAction = {
                    openDownload(latest.localUri, latest.mimeType, latest.fileName)
                }
                showToast(
                    message = latest.fileName,
                    actionLabel = openLabel,
                    onAction = openAction,
                    onTap = openAction,
                )
            }
        }
    }

    fun getThumbnail(tabId: String): Bitmap? = thumbnailCache.get(tabId)

    fun captureThumbnail(tabId: String, webView: WebView?) {
        if (webView == null) return
        val isPrivate = _uiState.value.tabs.firstOrNull { it.id == tabId }?.isPrivate == true
        thumbnailCache.captureFromWebView(tabId, webView, persistToDisk = !isPrivate)
    }

    fun clearTabSavedState(tabId: String) {
        updateTab(tabId) { it.copy(savedState = null, isHibernated = false) }
    }

    fun setOverlay(overlay: ActiveOverlay) {
        _uiState.update { it.copy(overlay = overlay) }
    }

    fun setInPipMode(active: Boolean) {
        _uiState.update { s -> if (s.isInPipMode == active) s else s.copy(isInPipMode = active, overlay = if (active) ActiveOverlay.NONE else s.overlay) }
    }

    fun onAudioPlayingChanged(tabId: String, playing: Boolean) {
        if (_uiState.value.tabs.firstOrNull { it.id == tabId }?.isAudioPlaying == playing) return
        updateTab(tabId) { it.copy(isAudioPlaying = playing) }
    }

    fun closeTopOverlay(): Boolean {
        val current = _uiState.value.overlay
        return when (current) {
            ActiveOverlay.PRISM_MENU, ActiveOverlay.OMNIBOX, ActiveOverlay.TABS,
            ActiveOverlay.BOOKMARKS, ActiveOverlay.HISTORY, ActiveOverlay.DOWNLOADS,
            ActiveOverlay.TEXT_BLOCKS, ActiveOverlay.SETTINGS -> { setOverlay(ActiveOverlay.NONE); true }
            ActiveOverlay.ARCHIVE -> { setOverlay(ActiveOverlay.TABS); true }
            ActiveOverlay.FLAGS -> { setOverlay(ActiveOverlay.SETTINGS); true }
            ActiveOverlay.NONE -> false
        }
    }

    fun navigateActive(rawInput: String) {
        val s = settings.value
        val resolved = SearchResolver.resolve(rawInput, s.appLanguage, s.httpsOnlyEnabled)
        if (resolved == SearchResolver.FLAGS_URL) {
            setOverlay(ActiveOverlay.FLAGS)
            return
        }
        val active = _uiState.value.activeTab
        val tabId = active.id
        val prevHost = SearchResolver.extractDisplayDomain(active.url)
        val nextHost = if (resolved == SearchResolver.NEW_TAB_URL) "" else SearchResolver.extractDisplayDomain(resolved)
        updateTab(tabId) {
            it.copy(
                url = resolved,
                isLoading = resolved != SearchResolver.NEW_TAB_URL,
                isCrashed = false,
                dominantColorHex = if (resolved == SearchResolver.NEW_TAB_URL || nextHost != prevHost) "" else it.dominantColorHex,
            )
        }
        setOverlay(ActiveOverlay.NONE)
        if (resolved != SearchResolver.NEW_TAB_URL) webViewPool.getExisting(tabId)?.loadUrl(resolved)
        refreshBookmarkState(); persistOpenTabs()
    }
    fun openExternalLink(rawInput: String) {
        val resolved = SearchResolver.resolve(rawInput, settings.value.appLanguage, settings.value.httpsOnlyEnabled)
        if (resolved == SearchResolver.FLAGS_URL) { setOverlay(ActiveOverlay.FLAGS); return }
        if (_uiState.value.activeTab.isNewTab) navigateActive(rawInput) else openNewTab(resolved, isPrivate = false)
    }

    fun openNewTab(url: String = SearchResolver.NEW_TAB_URL, isPrivate: Boolean = _uiState.value.isPrivateMode) {
        captureActiveThumbnail()
        val newTab = BrowserTab(url = url, isPrivate = isPrivate)
        if (isPrivate) lastPrivateTabId = newTab.id else lastNormalTabId = newTab.id
        _uiState.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
                isPrivateMode = isPrivate,
                overlay = ActiveOverlay.NONE,
            )
        }
        trimPool(); refreshBookmarkState(); persistOpenTabs()
    }

    fun selectTab(tabId: String) {
        if (_uiState.value.activeTabId != tabId) {
            captureActiveThumbnail()
        }
        _uiState.update { state ->
            val target = state.tabs.firstOrNull { it.id == tabId } ?: return@update state
            if (target.isPrivate) lastPrivateTabId = target.id else lastNormalTabId = target.id
            state.copy(
                activeTabId = tabId,
                isPrivateMode = target.isPrivate,
                overlay = ActiveOverlay.NONE,
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(lastActiveAtMs = System.currentTimeMillis()) else tab
                },
            )
        }
        trimPool(); refreshBookmarkState(); persistOpenTabs()
    }

    private fun captureActiveThumbnail() {
        val active = _uiState.value.activeTab
        if (active.isNewTab || active.isCrashed) return
        webViewPool.getExisting(active.id)?.let { wv ->
            thumbnailCache.captureFromWebView(active.id, wv, persistToDisk = !active.isPrivate)
        }
    }

    fun cycleTab(delta: Int) {
        val state = _uiState.value
        val spaceTabs = state.visibleTabs
        val count = spaceTabs.size
        if (count < 2) return
        val idx = spaceTabs.indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
        val nextIdx = ((idx + delta) % count + count) % count
        if (nextIdx != idx) selectTab(spaceTabs[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        val state = _uiState.value
        val target = state.tabs.firstOrNull { it.id == tabId } ?: return
        webViewPool.destroyTab(tabId, target.isPrivate)
        thumbnailCache.remove(tabId)

        if (!target.isPrivate && !target.isNewTab) {
            val archivedIdDeferred = kotlinx.coroutines.CompletableDeferred<Long>()
            viewModelScope.launch {
                val id = repository.archiveClosedTab(target.url, target.title)
                archivedIdDeferred.complete(id)
            }
            showToast(
                message = "closed",
                actionLabel = "undo",
                onAction = {
                    viewModelScope.launch {
                        val archivedId = archivedIdDeferred.await()
                        if (archivedId > 0L) repository.removeClosedTab(archivedId)
                    }
                    openNewTab(target.url, isPrivate = false)
                },
            )
        }

        val remaining = state.tabs.filterNot { it.id == tabId }
        val sameSpaceRemaining = remaining.filter { it.isPrivate == target.isPrivate }
        if (sameSpaceRemaining.isNotEmpty()) {
            val nextActive = if (state.activeTabId == tabId) sameSpaceRemaining.last().id else state.activeTabId
            if (target.isPrivate) lastPrivateTabId = nextActive else lastNormalTabId = nextActive
            _uiState.update { it.copy(tabs = remaining, activeTabId = nextActive) }
        } else if (target.isPrivate) {
            // Last private tab closed: wipe private profile & return cleanly to Normal space.
            lastPrivateTabId = null
            val normalTabs = remaining.filterNot { it.isPrivate }
            if (normalTabs.isEmpty()) {
                val fresh = BrowserTab(isPrivate = false)
                lastNormalTabId = fresh.id
                _uiState.update { it.copy(tabs = listOf(fresh), activeTabId = fresh.id, isPrivateMode = false) }
            } else {
                val backId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
                lastNormalTabId = backId
                _uiState.update { it.copy(tabs = remaining, activeTabId = backId, isPrivateMode = false) }
            }
        } else {
            val fresh = BrowserTab(isPrivate = false)
            lastNormalTabId = fresh.id
            _uiState.update { it.copy(tabs = remaining + fresh, activeTabId = fresh.id, isPrivateMode = false) }
        }
        refreshBookmarkState(); persistOpenTabs()
    }

    fun togglePrivateTab() {
        val state = _uiState.value
        val enteringPrivate = !state.isPrivateMode
        captureActiveThumbnail()
        if (enteringPrivate) {
            val privateTabs = state.tabs.filter { it.isPrivate }
            if (privateTabs.isEmpty()) {
                openNewTab(isPrivate = true)
            } else {
                val targetId = privateTabs.firstOrNull { it.id == lastPrivateTabId }?.id ?: privateTabs.last().id
                lastPrivateTabId = targetId
                _uiState.update {
                    it.copy(isPrivateMode = true, activeTabId = targetId, overlay = ActiveOverlay.NONE)
                }
                refreshBookmarkState()
            }
        } else {
            val normalTabs = state.tabs.filterNot { it.isPrivate }
            if (normalTabs.isEmpty()) {
                openNewTab(isPrivate = false)
            } else {
                val targetId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
                lastNormalTabId = targetId
                _uiState.update {
                    it.copy(isPrivateMode = false, activeTabId = targetId, overlay = ActiveOverlay.NONE)
                }
                refreshBookmarkState()
            }
        }
    }

    fun closeAllPrivateTabs() {
        val state = _uiState.value
        val privateTabs = state.tabs.filter { it.isPrivate }
        privateTabs.forEach { tab ->
            webViewPool.destroyTab(tab.id, isPrivate = true)
            thumbnailCache.remove(tab.id)
        }
        webViewPool.wipePrivateProfile()
        lastPrivateTabId = null
        val normalTabs = state.tabs.filterNot { it.isPrivate }
        if (normalTabs.isEmpty()) {
            val fresh = BrowserTab(isPrivate = false)
            lastNormalTabId = fresh.id
            _uiState.update {
                it.copy(tabs = listOf(fresh), activeTabId = fresh.id, isPrivateMode = false, overlay = ActiveOverlay.NONE)
            }
        } else {
            val targetId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
            lastNormalTabId = targetId
            _uiState.update {
                it.copy(tabs = normalTabs, activeTabId = targetId, isPrivateMode = false, overlay = ActiveOverlay.NONE)
            }
        }
        showToast("private tabs cleared")
        refreshBookmarkState()
    }

    fun restoreClosedTab(entry: ClosedTabEntity) {
        viewModelScope.launch {
            repository.removeClosedTab(entry.id)
        }
        openNewTab(url = entry.url)
    }

    fun toggleAudioMute(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val muted = !tab.isAudioMuted
        webViewPool.setAudioMuted(tabId, muted)
        updateTab(tabId) { it.copy(isAudioMuted = muted) }
    }

    fun toggleDesktopMode() {
        val tab = _uiState.value.activeTab
        val next = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        webViewPool.getExisting(tab.id)?.let { wv -> HardenedWebSettings.applyDesktopMode(wv, next); wv.reload() }
        persistOpenTabs()
    }

    fun toggleBookmarkCurrent() {
        val tab = _uiState.value.activeTab
        if (tab.isNewTab) return
        viewModelScope.launch {
            val saved = repository.toggleBookmark(tab.url, tab.title)
            _uiState.update { it.copy(isCurrentBookmarked = saved) }
            showToast(if (saved) "saved to bookmarks" else "removed from bookmarks")
        }
    }

    fun removeBookmark(url: String, showFeedback: Boolean = false) {
        viewModelScope.launch {
            repository.removeBookmark(url); refreshBookmarkState()
            if (showFeedback) showToast("removed from bookmarks")
        }
    }

    fun updateSuggestions(query: String) {
        suggestionsJob?.cancel()
        if (!settings.value.suggestionsEnabled || query.trim().length < 2) {
            if (_uiState.value.suggestions.isNotEmpty()) {
                _uiState.update { it.copy(suggestions = emptyList()) }
            }
            return
        }
        suggestionsJob = viewModelScope.launch {
            kotlinx.coroutines.delay(80L)
            val results = repository.searchSuggestions(query)
            _uiState.update { it.copy(suggestions = results) }
        }
    }

    fun onPageStarted(tabId: String, url: String) {
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (prev != null && prev.url == url && prev.isLoading && !prev.isCrashed) return
        updateTab(tabId) { it.copy(url = url, isLoading = true, isCrashed = false) }
        refreshBookmarkState()
    }

    fun onTitleChanged(tabId: String, title: String) {
        val cleaned = title.trim()
        if (cleaned.isEmpty()) return
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (prev.title == cleaned) return
        updateTab(tabId) { it.copy(title = cleaned) }; persistOpenTabs()
    }

    fun onPageFinished(tabId: String, url: String, title: String) {
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val nextTitle = title.ifBlank { prev?.title.orEmpty() }
        if (prev != null && prev.url == url && prev.title == nextTitle && !prev.isLoading) return
        updateTab(tabId) {
            it.copy(
                url = url,
                title = title.ifBlank { it.title },
                isLoading = false,
            )
        }
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val isHttp = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        if (tab != null && !tab.isPrivate && !tab.isNewTab && isHttp) viewModelScope.launch { repository.recordVisit(url, title.ifBlank { tab.title }) }
        if (tab != null && !tab.isNewTab && isHttp) {
            webViewPool.getExisting(tabId)?.let { wv ->
                wv.postDelayed({
                    if (wv.isAttachedToWindow) thumbnailCache.captureFromWebView(tabId, wv, persistToDisk = !tab.isPrivate)
                }, 180L)
            }
        }
        refreshBookmarkState(); persistOpenTabs()
    }

    fun onSpaRoute(tabId: String, url: String, colorHex: String) {
        if (url.isBlank()) return
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val nextColor = if (colorHex.startsWith("#") && colorHex.length == 7) colorHex else prev?.dominantColorHex.orEmpty()
        if (prev != null && prev.url == url && prev.dominantColorHex == nextColor) return
        updateTab(tabId) {
            it.copy(
                url = url,
                dominantColorHex = if (colorHex.startsWith("#") && colorHex.length == 7) colorHex else it.dominantColorHex,
            )
        }
        webViewPool.getExisting(tabId)?.let { wv ->
            onHistoryState(tabId, wv.canGoBack(), wv.canGoForward())
        }
        refreshBookmarkState(); persistOpenTabs()
    }

    fun saveBlobDownload(fileName: String, mimeType: String, dataUrl: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val saved = dev.purpose.serenade.media.download.BlobDownloadSaver.saveDataUrl(
                context = getApplication(),
                fileName = fileName,
                mimeType = mimeType,
                dataUrl = dataUrl,
            )
            if (saved != null) {
                val (savedUri, byteCount) = saved
                val id = repository.recordDownload(dataUrl.take(128), fileName, mimeType)
                repository.updateDownload(id, byteCount, byteCount, "completed", savedUri)
            } else {
                showToast("could not save: $fileName")
            }
        }
    }

    fun onDominantColor(tabId: String, hexColor: String) {
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (prev != null && prev.dominantColorHex == hexColor) return
        updateTab(tabId) { it.copy(dominantColorHex = hexColor) }
    }

    fun onHistoryState(tabId: String, canBack: Boolean, canForward: Boolean) {
        val prev = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (prev != null && prev.canGoBack == canBack && prev.canGoForward == canForward) return
        updateTab(tabId) { it.copy(canGoBack = canBack, canGoForward = canForward) }
    }

    fun onRenderProcessCrash(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val now = System.currentTimeMillis()
        val withinWindow = (now - tab.firstCrashAtMs) < 20_000L
        val count = if (withinWindow) tab.crashCount + 1 else 1
        val firstAt = if (withinWindow) tab.firstCrashAtMs else now

        webViewPool.destroyTab(tabId, tab.isPrivate)
        if (count <= 2) {
            updateTab(tabId) {
                it.copy(
                    crashCount = count,
                    firstCrashAtMs = firstAt,
                    isCrashed = false,
                    isLoading = true,
                    savedState = null,
                    isHibernated = false,
                )
            }
        } else {
            updateTab(tabId) {
                it.copy(
                    crashCount = count,
                    firstCrashAtMs = firstAt,
                    isCrashed = true,
                    isLoading = false,
                    savedState = null,
                    isHibernated = false,
                )
            }
        }
    }

    fun enqueueDownload(url: String, fileName: String, mimeType: String, userAgent: String?) {
        viewModelScope.launch {
            val id = repository.recordDownload(url, fileName, mimeType)
            DownloadWorker.enqueue(getApplication(), id, url, fileName, mimeType, userAgent)
        }
    }

    fun openTextBlocks() {
        val tab = _uiState.value.activeTab
        val wv = webViewPool.getExisting(tab.id)
        if (tab.isNewTab || wv == null) { setOverlay(ActiveOverlay.TABS); return }
        _uiState.update { it.copy(overlay = ActiveOverlay.TEXT_BLOCKS, isExtractingTextBlocks = true, extractedTextBlocks = emptyList()) }
        BrowserFeatureActions.evaluatePageTextExtractor(getApplication(), wv) { blocks ->
            _uiState.update { it.copy(extractedTextBlocks = blocks, isExtractingTextBlocks = false) }
        }
    }

    fun copyTextToClipboard(text: String, toastMessage: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("text", text))
        showToast(toastMessage)
    }

    fun saveExtractedTextBlocks(text: String, blockCount: Int) {
        val tab = _uiState.value.activeTab
        viewModelScope.launch {
            val saved = BrowserFeatureActions.saveTextBlocksAndRecord(getApplication(), repository, tab.title.ifBlank { tab.displayDomain }, text)
            if (saved != null) {
                showToast("saved ($blockCount): ${saved.fileName}", getApplication<Application>().getString(R.string.open), { openDownload(saved.uri, "text/plain", saved.fileName) })
            } else showToast("could not save file")
        }
    }

    fun openImageContextMenu(imageUrl: String) = _uiState.update { it.copy(pendingImageContextUrl = imageUrl) }
    fun dismissImageContextMenu() = _uiState.update { it.copy(pendingImageContextUrl = null) }

    fun shareImage(imageUrl: String) {
        val ua = webViewPool.getExisting(_uiState.value.activeTab.id)?.settings?.userAgentString
        viewModelScope.launch { if (!ImageActionHelper.shareImage(getApplication(), imageUrl, ua)) showToast("could not share") }
    }

    fun copyImage(imageUrl: String) {
        val ua = webViewPool.getExisting(_uiState.value.activeTab.id)?.settings?.userAgentString
        viewModelScope.launch {
            val copied = ImageActionHelper.copyImage(getApplication(), imageUrl, ua)
            showToast(if (copied) "image copied" else "link copied")
        }
    }

    fun downloadImage(imageUrl: String) = BrowserFeatureActions.handleImageDownload(
        imageUrl, webViewPool.getExisting(_uiState.value.activeTab.id),
        onEnqueue = { u, n, m, ua -> enqueueDownload(u, n, m, ua) },
        onSaveDataUrl = { n, m, d -> saveBlobDownload(n, m, d) },
    )

    fun refreshFiltersNow() {
        if (_uiState.value.isRefreshingFilters) return
        val app = getApplication<Application>()
        val workId = FilterUpdateWorker.triggerNow(app)
        _uiState.update { it.copy(isRefreshingFilters = true) }
        showToast("refreshing filters...")
        viewModelScope.launch {
            WorkManager.getInstance(app).getWorkInfoByIdFlow(workId).collect { info ->
                if (info == null || !info.state.isFinished) return@collect
                _uiState.update { it.copy(isRefreshingFilters = false) }
                if (info.state == WorkInfo.State.SUCCEEDED) {
                    val (lists, rules, kept) = BrowserFeatureActions.extractFilterResult(info.outputData)
                    showToast(BrowserFeatureActions.formatFilterSuccessMessage(lists, rules, kept))
                } else showToast(info.outputData.getString(FilterUpdateWorker.KEY_RESULT_ERROR) ?: "failed to refresh filters")
            }
        }
    }

    fun openDownload(localUri: String?, mimeType: String?, fileName: String?) {
        val opened = DownloadOpener.open(getApplication(), localUri, mimeType, fileName)
        if (!opened) {
            showToast("could not open file")
        }
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        viewModelScope.launch {
            val before = settings.value
            var after = before
            repository.prefs.update { current ->
                transform(current).also { after = it }
            }
            adblockManager.enabled = after.adblockEnabled
            _uiState.value.tabs.forEach { tab ->
                webViewPool.getExisting(tab.id)?.let { wv ->
                    HardenedWebSettings.applyCookiePolicy(wv, after.blockThirdPartyCookies)
                    HardenedWebSettings.applyBfCache(wv, after.bfCacheEnabled)
                }
            }
        }
    }

    fun showToast(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        onTap: (() -> Unit)? = null,
    ) {
        _uiState.update {
            it.copy(toast = SereneToastData(id = System.nanoTime(), message = message.lowercase(), actionLabel = actionLabel?.lowercase(), onAction = onAction, onTap = onTap))
        }
    }

    fun dismissToast() = _uiState.update { it.copy(toast = null) }

    fun setPermissionPrompt(prompt: PendingPermissionPrompt?) =
        _uiState.update { it.copy(pendingPermission = prompt) }

    fun setJsDialog(dialog: PendingJsDialog?) =
        _uiState.update { it.copy(pendingJsDialog = dialog) }

    fun setSslError(err: PendingSslError?) =
        _uiState.update { it.copy(pendingSslError = err) }
    fun setExternalAppPrompt(p: PendingExternalAppPrompt?) = _uiState.update { it.copy(pendingExternalApp = p) }

    fun checkForUpdates(repoSlugOrUrl: String, currentVersion: String) {
        if (_uiState.value.isCheckingUpdates) return
        _uiState.update { it.copy(isCheckingUpdates = true) }
        showToast("checking for updates...")
        viewModelScope.launch {
            val result = GitHubUpdateChecker.checkLatest(currentVersion, repoSlugOrUrl.ifBlank { "Purpose-arch/serenade" }, settings.value.includeBetaUpdates, getApplication())
            _uiState.update { it.copy(isCheckingUpdates = false) }
            when (result) {
                is UpdateCheckResult.Available -> _uiState.update { it.copy(updateState = InAppUpdateState(result.release, currentVersion)) }
                is UpdateCheckResult.UpToDate -> showToast("you are up to date")
                is UpdateCheckResult.Error -> showToast("update check failed: ${result.message}")
            }
            repository.prefs.update { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
        }
    }

    fun startInAppUpdateDownload() {
        val cur = _uiState.value.updateState ?: return
        if (cur.isDownloading) return
        updateDownloadJob?.cancel()
        _uiState.update { it.copy(updateState = cur.copy(isDownloading = true, downloadedBytes = 0L, totalBytes = cur.release.preferredApkAsset?.size ?: -1L, error = null)) }
        updateDownloadJob = viewModelScope.launch {
            val apk = BrowserFeatureActions.downloadUpdateApk(getApplication(), cur) { done, total ->
                _uiState.update { s -> s.copy(updateState = s.updateState?.copy(downloadedBytes = done, totalBytes = total)) }
            }
            if (apk != null) {
                pendingUpdateApk = apk
                _uiState.update { s -> s.copy(updateState = s.updateState?.copy(isDownloading = false, readyToInstall = true)) }
                if (!GitHubUpdateChecker.installApk(getApplication(), apk)) showToast("allow installs from this source")
            } else {
                _uiState.update { s -> s.copy(updateState = s.updateState?.copy(isDownloading = false, error = "could not download update")) }
            }
        }
    }

    fun installReadyUpdate() {
        val apk = pendingUpdateApk ?: return
        if (!GitHubUpdateChecker.installApk(getApplication(), apk)) showToast("allow installs from this source")
    }

    fun dismissUpdateDialog() { updateDownloadJob?.cancel(); _uiState.update { it.copy(updateState = null) } }

    private fun refreshBookmarkState() {
        val url = _uiState.value.activeTab.url
        viewModelScope.launch {
            val bookmarked = repository.isBookmarked(url)
            if (_uiState.value.activeTab.url == url) {
                _uiState.update { if (it.isCurrentBookmarked == bookmarked) it else it.copy(isCurrentBookmarked = bookmarked) }
            }
        }
    }

    private fun trimPool() {
        val state = _uiState.value
        val protected = state.tabs.filter { it.isAudioPlaying || it.isPrivate }.map { it.id }.toSet()
        val hibernated = webViewPool.trimToLru(state.activeTabId, protected)
        if (hibernated.isEmpty()) return
        _uiState.update { s -> s.copy(tabs = s.tabs.map { t -> hibernated[t.id]?.let { b -> t.copy(isHibernated = true, savedState = b) } ?: t }) }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            var changed = false
            val next = state.tabs.map { t -> if (t.id == tabId) transform(t).also { if (it !== t) changed = true } else t }
            if (changed) state.copy(tabs = next) else state
        }
    }

    fun offerExternalApp(label: String, targetSummary: String, intent: Intent, onStay: () -> Unit = {}) {
        setExternalAppPrompt(PendingExternalAppPrompt(label, targetSummary, {
            runCatching { getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, onStay))
    }

    fun getElementRulesForHostSync(host: String): List<String> = elementRulesCache[host.lowercase().trim()].orEmpty()
    fun addElementRule(host: String, selector: String) {
        val h = host.lowercase().trim(); val s = selector.trim()
        if (h.isEmpty() || s.isEmpty()) return
        val cur = elementRulesCache[h].orEmpty()
        if (s !in cur) elementRulesCache[h] = cur + s
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { repository.addElementRule(h, s) }
        showToast("block hidden for $h")
    }
    fun clearElementRulesForCurrentSite() {
        val tab = _uiState.value.activeTab; val h = SearchResolver.extractHost(tab.url)?.lowercase().orEmpty()
        if (h.isEmpty()) return
        elementRulesCache.remove(h)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { repository.clearElementRulesForHost(h) }
        BrowserFeatureActions.applyElementRulesToWebView(webViewPool.getExisting(tab.id), emptyList())
        showToast("cleared rules for $h")
    }
    fun startElementPicker() {
        val tab = _uiState.value.activeTab; val wv = webViewPool.getExisting(tab.id)
        if (tab.isNewTab || wv == null) { showToast("open a website first"); return }
        BrowserFeatureActions.startElementPicker(getApplication(), wv)
    }
    private fun persistOpenTabs() {
        persistTabsJob?.cancel()
        persistTabsJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(250L)
            val s = _uiState.value
            repository.saveOpenTabs(BrowserFeatureActions.buildOpenTabEntities(s.tabs, s.activeTabId))
        }
    }
    override fun onCleared() {
        _uiState.value.tabs.forEach { webViewPool.destroyTab(it.id, it.isPrivate) }
        thumbnailCache.shutdown()
        super.onCleared()
    }
}
