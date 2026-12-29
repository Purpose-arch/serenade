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
import dev.purpose.serenade.media.download.DownloadOpener
import dev.purpose.serenade.media.download.DownloadWorker
import dev.purpose.serenade.media.update.GitHubUpdateChecker
import dev.purpose.serenade.media.update.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActiveOverlay {
    NONE,
    PRISM_MENU,
    OMNIBOX,
    TABS,
    ARCHIVE,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    SETTINGS,
    FLAGS,
}

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val isPrivateMode: Boolean = false,
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val isCurrentBookmarked: Boolean = false,
    val suggestions: List<OmniboxSuggestion> = emptyList(),
    val toast: SereneToastData? = null,
    val pendingPermission: PendingPermissionPrompt? = null,
    val pendingJsDialog: PendingJsDialog? = null,
    val pendingSslError: PendingSslError? = null,
) {
    val visibleTabs: List<BrowserTab>
        get() = tabs.filter { it.isPrivate == isPrivateMode }

    val privateTabCount: Int
        get() = tabs.count { it.isPrivate }

    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId }
            ?: visibleTabs.firstOrNull()
            ?: tabs.first()
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BrowserRepository(application)
    val adblockManager = AdblockManager(application)
    val webViewPool = WebViewPool(application)
    val thumbnailCache = ThumbnailCache(application)

    val settings: StateFlow<BrowserSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BrowserSettings(),
    )
    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val history: StateFlow<List<HistoryEntryEntity>> = repository.history.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val closedTabs: StateFlow<List<ClosedTabEntity>> = repository.closedTabs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val filterLists: StateFlow<List<FilterListEntity>> = repository.filterLists.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val userscripts: StateFlow<List<UserscriptEntity>> = repository.userscripts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )

    private val initialTab = BrowserTab()
    private val _uiState = MutableStateFlow(
        BrowserUiState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
        ),
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val knownCompletedDownloadIds = mutableSetOf<Long>()
    private var downloadsInitialized = false
    private var suggestionsJob: kotlinx.coroutines.Job? = null
    private var lastNormalTabId: String = initialTab.id
    private var lastPrivateTabId: String? = null

    init {
        EngineBootstrap.warmUp(application)
        adblockManager.installServiceWorkerInterceptor()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            adblockManager.initialize()
            repository.ensureDefaultFilterLists()
            FilterUpdateWorker.schedulePeriodic(application)
        }
        viewModelScope.launch {
            settings.collect { s ->
                adblockManager.enabled = s.adblockEnabled
            }
        }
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

    fun closeTopOverlay(): Boolean {
        val current = _uiState.value.overlay
        return when (current) {
            ActiveOverlay.PRISM_MENU,
            ActiveOverlay.OMNIBOX,
            ActiveOverlay.TABS,
            ActiveOverlay.BOOKMARKS,
            ActiveOverlay.HISTORY,
            ActiveOverlay.DOWNLOADS,
            ActiveOverlay.SETTINGS,
            -> {
                setOverlay(ActiveOverlay.NONE)
                true
            }
            ActiveOverlay.ARCHIVE -> {
                setOverlay(ActiveOverlay.TABS)
                true
            }
            ActiveOverlay.FLAGS -> {
                setOverlay(ActiveOverlay.SETTINGS)
                true
            }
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
        if (resolved != SearchResolver.NEW_TAB_URL) {
            webViewPool.getExisting(tabId)?.loadUrl(resolved)
        }
        refreshBookmarkState()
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
        trimPool()
        refreshBookmarkState()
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
        trimPool()
        refreshBookmarkState()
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
                message = "закрыто",
                actionLabel = "вернуть",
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
        refreshBookmarkState()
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
        showToast("инкогнито очищено")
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
        webViewPool.getExisting(tab.id)?.let { wv ->
            HardenedWebSettings.applyDesktopMode(wv, next)
            wv.reload()
        }
    }

    fun toggleBookmarkCurrent() {
        val tab = _uiState.value.activeTab
        if (tab.isNewTab) return
        viewModelScope.launch {
            val saved = repository.toggleBookmark(tab.url, tab.title)
            _uiState.update { it.copy(isCurrentBookmarked = saved) }
            showToast(if (saved) "в избранном" else "убрано из избранного")
        }
    }

    fun removeBookmark(url: String, showFeedback: Boolean = false) {
        viewModelScope.launch {
            repository.removeBookmark(url)
            refreshBookmarkState()
            if (showFeedback) {
                showToast("убрано из избранного")
            }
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
        updateTab(tabId) { it.copy(title = cleaned) }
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
        val isHttp = url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        if (tab != null && !tab.isPrivate && !tab.isNewTab && isHttp) {
            viewModelScope.launch { repository.recordVisit(url, title.ifBlank { tab.title }) }
        }
        if (tab != null && !tab.isNewTab && isHttp) {
            webViewPool.getExisting(tabId)?.let { wv ->
                wv.postDelayed({
                    if (wv.isAttachedToWindow) thumbnailCache.captureFromWebView(tabId, wv, persistToDisk = !tab.isPrivate)
                }, 180L)
            }
        }
        refreshBookmarkState()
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
        refreshBookmarkState()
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
                showToast("ошибка сохранения: $fileName")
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
            showToast("загрузка: $fileName")
        }
    }

    fun openDownload(localUri: String?, mimeType: String?, fileName: String?) {
        val opened = DownloadOpener.open(getApplication(), localUri, mimeType, fileName)
        if (!opened) {
            showToast("не удалось открыть файл")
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
            val darkNow = after.isDarkTheme
            _uiState.value.tabs.forEach { tab ->
                webViewPool.getExisting(tab.id)?.let { wv ->
                    HardenedWebSettings.applyCookiePolicy(wv, after.blockThirdPartyCookies)
                    HardenedWebSettings.applyBfCache(wv, after.bfCacheEnabled)
                    val hasChallenge = (wv.webViewClient as? dev.purpose.serenade.engine.SerenadeWebViewClient)?.hasActiveChallenge == true
                    if (before.isDarkTheme != darkNow && !hasChallenge && !HardenedWebSettings.isAuthOrChallengeUrl(wv.url)) {
                        HardenedWebSettings.applyDarkening(wv, darkNow)
                    }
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
            it.copy(
                toast = SereneToastData(
                    id = System.nanoTime(),
                    message = message.lowercase(),
                    actionLabel = actionLabel?.lowercase(),
                    onAction = onAction,
                    onTap = onTap,
                ),
            )
        }
    }

    fun dismissToast() = _uiState.update { it.copy(toast = null) }

    fun setPermissionPrompt(prompt: PendingPermissionPrompt?) =
        _uiState.update { it.copy(pendingPermission = prompt) }

    fun setJsDialog(dialog: PendingJsDialog?) =
        _uiState.update { it.copy(pendingJsDialog = dialog) }

    fun setSslError(err: PendingSslError?) =
        _uiState.update { it.copy(pendingSslError = err) }

    fun checkForUpdates(repoSlugOrUrl: String, currentVersion: String) {
        val trimmed = repoSlugOrUrl.trim().ifBlank { "Purpose-arch/serenade" }
        val endpointUrl = if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            trimmed
        } else {
            "https://api.github.com/repos/${trimmed.trim('/')}/releases/latest"
        }
        viewModelScope.launch {
            showToast("проверка обновлений...")
            when (val result = GitHubUpdateChecker.checkLatest(currentVersion, endpointUrl)) {
                is UpdateCheckResult.Available -> {
                    val info = result.release
                    val apkUrl = info.apkDownloadUrl
                    showToast(
                        message = "доступна ${info.tagName}",
                        actionLabel = if (apkUrl != null) "обновить" else "открыть",
                        onAction = {
                            if (apkUrl != null) {
                                viewModelScope.launch {
                                    showToast("загрузка ${info.tagName}...")
                                    val apkFile = GitHubUpdateChecker.downloadApk(
                                        context = getApplication(),
                                        downloadUrl = apkUrl,
                                        tagName = info.tagName,
                                        currentVersion = currentVersion,
                                    )
                                    if (apkFile != null) {
                                        val started = GitHubUpdateChecker.installApk(getApplication(), apkFile)
                                        if (!started) {
                                            showToast("разрешите установку из этого источника")
                                        }
                                    } else {
                                        showToast("не удалось скачать обновление")
                                    }
                                }
                            } else {
                                openNewTab(info.htmlUrl)
                            }
                        },
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    showToast("установлена последняя версия")
                }
                is UpdateCheckResult.Error -> {
                    showToast("ошибка проверки: ${result.message}")
                }
            }
            repository.prefs.update { it.copy(lastUpdateCheckAt = System.currentTimeMillis()) }
        }
    }

    private fun refreshBookmarkState() {
        val url = _uiState.value.activeTab.url
        viewModelScope.launch {
            val bookmarked = repository.isBookmarked(url)
            if (_uiState.value.activeTab.url == url) {
                _uiState.update {
                    if (it.isCurrentBookmarked == bookmarked) it else it.copy(isCurrentBookmarked = bookmarked)
                }
            }
        }
    }

    private fun trimPool() {
        val state = _uiState.value
        val protected = state.tabs.filter { it.isAudioPlaying || it.isPrivate }.map { it.id }.toSet()
        val hibernated = webViewPool.trimToLru(state.activeTabId, protected)
        if (hibernated.isNotEmpty()) {
            _uiState.update { s ->
                s.copy(
                    tabs = s.tabs.map { tab ->
                        val bundle = hibernated[tab.id]
                        if (bundle != null) tab.copy(isHibernated = true, savedState = bundle) else tab
                    },
                )
            }
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            var changed = false
            val nextTabs = state.tabs.map { tab ->
                if (tab.id == tabId) {
                    val updated = transform(tab)
                    if (updated !== tab) changed = true
                    updated
                } else {
                    tab
                }
            }
            if (changed) state.copy(tabs = nextTabs) else state
        }
    }

    fun offerExternalApp(label: String, intent: Intent) {
        showToast(
            message = "открыть в $label?",
            actionLabel = "открыть",
            onAction = {
                runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    getApplication<Application>().startActivity(intent)
                }
            },
        )
    }

    override fun onCleared() {
        _uiState.value.tabs.forEach { webViewPool.destroyTab(it.id, it.isPrivate) }
        thumbnailCache.shutdown()
        super.onCleared()
    }
}
