package dev.purpose.serenade.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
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
import dev.purpose.serenade.ui.controllers.BrowserDialogQueue
import dev.purpose.serenade.ui.controllers.DownloadsController
import dev.purpose.serenade.ui.controllers.PageToolsController
import dev.purpose.serenade.ui.controllers.SitePolicyController
import dev.purpose.serenade.ui.controllers.TabSessionController
import dev.purpose.serenade.ui.controllers.UpdateController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    val repository = BrowserRepository(application)
    val adblockManager = AdblockManager(application)
    val webViewPool = WebViewPool(application)
    val thumbnailCache = ThumbnailCache(application)

    val settings: StateFlow<BrowserSettings> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())
    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<HistoryEntryEntity>> = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val closedTabs: StateFlow<List<ClosedTabEntity>> = repository.closedTabs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val filterLists: StateFlow<List<FilterListEntity>> = repository.filterLists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val userscripts: StateFlow<List<UserscriptEntity>> = repository.userscripts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val sitePolicy = SitePolicyController(repository, viewModelScope) { msg -> showToast(msg) }
    private val tabSession = TabSessionController(
        repository = repository,
        webViewPool = webViewPool,
        thumbnailCache = thumbnailCache,
        scope = viewModelScope,
        onToast = { msg, action, onAction -> showToast(msg, action, onAction) },
        onActiveTabChanged = { refreshBookmarkState() },
        onTabClosed = { closedTabId -> applyDialogEntry(dialogQueue.removeByTab(closedTabId)) },
    )
    private val downloadsController = DownloadsController(
        app = application,
        repository = repository,
        scope = viewModelScope,
        onToast = { msg, action, onAction, onTap -> showToast(msg, action, onAction, onTap) },
    )
    private val pageTools = PageToolsController(
        app = application,
        repository = repository,
        scope = viewModelScope,
        onToast = { msg, action, onAction -> showToast(msg, action, onAction) },
        onOpenDownload = { uri, mime, name -> openDownload(uri, mime, name) },
    )
    private val updateController = UpdateController(
        app = application,
        repository = repository,
        scope = viewModelScope,
        onToast = { msg -> showToast(msg) },
    )
    private val dialogQueue = BrowserDialogQueue()

    val downloads: StateFlow<List<DownloadEntity>> = downloadsController.downloads
    private var suggestionsJob: Job? = null

    init {
        _uiState.update {
            it.copy(
                tabs = tabSession.tabs.value,
                activeTabId = tabSession.activeTabId.value,
                isPrivateMode = tabSession.isPrivateMode.value,
            )
        }
        adblockManager.installServiceWorkerInterceptor()
        sitePolicy.preload()
        tabSession.restoreSavedTabs()

        viewModelScope.launch(Dispatchers.IO) {
            EngineBootstrap.warmUp(application)
            adblockManager.initialize()
            repository.ensureDefaultFilterLists()
            FilterUpdateWorker.schedulePeriodic(application)
        }
        viewModelScope.launch { settings.collect { s -> adblockManager.enabled = s.adblockEnabled } }
        viewModelScope.launch { tabSession.tabs.collect { t -> _uiState.update { it.copy(tabs = t) } } }
        viewModelScope.launch { tabSession.activeTabId.collect { id -> _uiState.update { it.copy(activeTabId = id) } } }
        viewModelScope.launch { tabSession.isPrivateMode.collect { pm -> _uiState.update { it.copy(isPrivateMode = pm) } } }
        viewModelScope.launch { pageTools.extractedBlocks.collect { b -> _uiState.update { it.copy(extractedTextBlocks = b) } } }
        viewModelScope.launch { pageTools.isExtracting.collect { e -> _uiState.update { it.copy(isExtractingTextBlocks = e) } } }
        viewModelScope.launch { updateController.isChecking.collect { c -> _uiState.update { it.copy(isCheckingUpdates = c) } } }
        viewModelScope.launch { updateController.updateState.collect { u -> _uiState.update { it.copy(updateState = u) } } }
    }

    fun getThumbnail(tabId: String): Bitmap? = thumbnailCache.get(tabId)
    fun captureThumbnail(tabId: String, webView: WebView?) = tabSession.captureThumbnail(tabId, webView)
    fun clearTabSavedState(tabId: String) = tabSession.updateTab(tabId) { it.copy(savedState = null, isHibernated = false) }
    fun setOverlay(overlay: ActiveOverlay) = _uiState.update { it.copy(overlay = overlay) }

    fun setInPipMode(active: Boolean) {
        _uiState.update { s -> if (s.isInPipMode == active) s else s.copy(isInPipMode = active, overlay = if (active) ActiveOverlay.NONE else s.overlay) }
    }

    fun onAudioPlayingChanged(tabId: String, playing: Boolean) {
        if (tabSession.tabs.value.firstOrNull { it.id == tabId }?.isAudioPlaying == playing) return
        tabSession.updateTab(tabId) { it.copy(isAudioPlaying = playing) }
    }

    fun closeTopOverlay(): Boolean = when (_uiState.value.overlay) {
        ActiveOverlay.PRISM_MENU, ActiveOverlay.OMNIBOX, ActiveOverlay.TABS,
        ActiveOverlay.BOOKMARKS, ActiveOverlay.HISTORY, ActiveOverlay.DOWNLOADS,
        ActiveOverlay.TEXT_BLOCKS, ActiveOverlay.SETTINGS, ActiveOverlay.SITE_INFO, -> {
            setOverlay(ActiveOverlay.NONE); true
        }
        ActiveOverlay.ARCHIVE -> { setOverlay(ActiveOverlay.TABS); true }
        ActiveOverlay.FLAGS -> { setOverlay(ActiveOverlay.SETTINGS); true }
        ActiveOverlay.NONE -> false
    }

    fun navigateActive(rawInput: String) {
        val s = settings.value
        val resolved = SearchResolver.resolve(rawInput, s.appLanguage, s.httpsOnlyEnabled)
        if (resolved == SearchResolver.FLAGS_URL) { setOverlay(ActiveOverlay.FLAGS); return }
        val active = tabSession.activeTab
        val prevHost = SearchResolver.extractDisplayDomain(active.url)
        val nextHost = if (resolved == SearchResolver.NEW_TAB_URL) "" else SearchResolver.extractDisplayDomain(resolved)
        tabSession.updateTab(active.id) {
            it.copy(
                url = resolved,
                isLoading = resolved != SearchResolver.NEW_TAB_URL,
                isCrashed = false,
                dominantColorHex = if (resolved == SearchResolver.NEW_TAB_URL || nextHost != prevHost) "" else it.dominantColorHex,
            )
        }
        setOverlay(ActiveOverlay.NONE)
        if (resolved != SearchResolver.NEW_TAB_URL) webViewPool.getExisting(active.id)?.loadUrl(resolved)
        refreshBookmarkState(); tabSession.persistOpenTabs()
    }

    fun openExternalLink(rawInput: String) {
        val resolved = SearchResolver.resolve(rawInput, settings.value.appLanguage, settings.value.httpsOnlyEnabled)
        if (resolved == SearchResolver.FLAGS_URL) { setOverlay(ActiveOverlay.FLAGS); return }
        if (tabSession.activeTab.isNewTab) navigateActive(rawInput) else openNewTab(resolved, isPrivate = false)
    }

    fun openNewTab(url: String = SearchResolver.NEW_TAB_URL, isPrivate: Boolean = tabSession.isPrivateMode.value) {
        setOverlay(ActiveOverlay.NONE); tabSession.openNewTab(url, isPrivate)
    }
    fun selectTab(tabId: String) { setOverlay(ActiveOverlay.NONE); tabSession.selectTab(tabId) }
    fun cycleTab(delta: Int) = tabSession.cycleTab(delta)
    fun closeTab(tabId: String) = tabSession.closeTab(tabId)
    fun togglePrivateTab() { setOverlay(ActiveOverlay.NONE); tabSession.togglePrivateTab() }
    fun closeAllPrivateTabs() { setOverlay(ActiveOverlay.NONE); tabSession.closeAllPrivateTabs() }
    fun restoreClosedTab(entry: ClosedTabEntity) { setOverlay(ActiveOverlay.NONE); tabSession.restoreClosedTab(entry) }

    fun toggleAudioMute(tabId: String) {
        val tab = tabSession.tabs.value.firstOrNull { it.id == tabId } ?: return
        val muted = !tab.isAudioMuted
        webViewPool.setAudioMuted(tabId, muted)
        tabSession.updateTab(tabId) { it.copy(isAudioMuted = muted) }
    }

    fun toggleDesktopMode() {
        val tab = tabSession.activeTab
        val next = !tab.isDesktopMode
        tabSession.updateTab(tab.id) { it.copy(isDesktopMode = next) }
        webViewPool.getExisting(tab.id)?.let { wv -> HardenedWebSettings.applyDesktopMode(wv, next); wv.reload() }
        tabSession.persistOpenTabs()
    }

    fun toggleBookmarkCurrent() {
        val tab = tabSession.activeTab
        if (tab.isNewTab) return
        viewModelScope.launch {
            val saved = repository.toggleBookmark(tab.url, tab.title)
            _uiState.update { it.copy(isCurrentBookmarked = saved) }
            showToast(localizedString(if (saved) dev.purpose.serenade.R.string.toast_saved_bookmark else dev.purpose.serenade.R.string.toast_removed_bookmark))
        }
    }

    fun removeBookmark(url: String, showFeedback: Boolean = false) {
        viewModelScope.launch {
            repository.removeBookmark(url); refreshBookmarkState()
            if (showFeedback) showToast(localizedString(dev.purpose.serenade.R.string.toast_removed_bookmark))
        }
    }

    fun updateSuggestions(query: String) {
        suggestionsJob?.cancel()
        if (!settings.value.suggestionsEnabled || query.trim().length < 2) {
            if (_uiState.value.suggestions.isNotEmpty()) _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionsJob = viewModelScope.launch {
            delay(80L)
            _uiState.update { it.copy(suggestions = repository.searchSuggestions(query)) }
        }
    }

    fun onPageStarted(tabId: String, url: String) {
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId }
        if (prev != null && prev.url == url && prev.isLoading && !prev.isCrashed) return
        tabSession.updateTab(tabId) { it.copy(url = url, isLoading = true, isCrashed = false) }
        refreshBookmarkState()
    }

    fun onTitleChanged(tabId: String, title: String) {
        val cleaned = title.trim()
        if (cleaned.isEmpty()) return
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId } ?: return
        if (prev.title == cleaned) return
        tabSession.updateTab(tabId) { it.copy(title = cleaned) }; tabSession.persistOpenTabs()
    }

    fun onPageFinished(tabId: String, url: String, title: String) {
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId }
        val nextTitle = title.ifBlank { prev?.title.orEmpty() }
        if (prev != null && prev.url == url && prev.title == nextTitle && !prev.isLoading) return
        tabSession.updateTab(tabId) { it.copy(url = url, title = nextTitle, isLoading = false) }
        val tab = tabSession.tabs.value.firstOrNull { it.id == tabId }
        val isHttp = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)
        if (tab != null && !tab.isPrivate && !tab.isNewTab && isHttp) {
            viewModelScope.launch { repository.recordVisit(url, title.ifBlank { tab.title }) }
        }
        if (tab != null && !tab.isNewTab && isHttp) {
            val expectedUrl = url
            webViewPool.getExisting(tabId)?.let { wv ->
                wv.postDelayed({
                    if (wv.isAttachedToWindow && tabSession.tabs.value.firstOrNull { it.id == tabId }?.url == expectedUrl) {
                        thumbnailCache.captureFromWebView(tabId, wv, persistToDisk = !tab.isPrivate)
                    }
                }, 180L)
            }
        }
        if (tabId == tabSession.activeTabId.value) {
            refreshBookmarkState()
        }
        tabSession.persistOpenTabs()
    }

    fun onSpaRoute(tabId: String, url: String, colorHex: String) {
        if (url.isBlank()) return
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId }
        val nextColor = if (colorHex.startsWith("#") && colorHex.length == 7) colorHex else prev?.dominantColorHex.orEmpty()
        if (prev != null && prev.url == url && prev.dominantColorHex == nextColor) return
        tabSession.updateTab(tabId) { it.copy(url = url, dominantColorHex = nextColor) }
        webViewPool.getExisting(tabId)?.let { wv -> onHistoryState(tabId, wv.canGoBack(), wv.canGoForward()) }
        refreshBookmarkState(); tabSession.persistOpenTabs()
    }

    fun onDominantColor(tabId: String, hexColor: String) {
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId }
        if (prev != null && prev.dominantColorHex == hexColor) return
        tabSession.updateTab(tabId) { it.copy(dominantColorHex = hexColor) }
    }

    fun onHistoryState(tabId: String, canBack: Boolean, canForward: Boolean) {
        val prev = tabSession.tabs.value.firstOrNull { it.id == tabId }
        if (prev != null && prev.canGoBack == canBack && prev.canGoForward == canForward) return
        tabSession.updateTab(tabId) { it.copy(canGoBack = canBack, canGoForward = canForward) }
    }

    fun onRenderProcessCrash(tabId: String) {
        val tab = tabSession.tabs.value.firstOrNull { it.id == tabId } ?: return
        val now = System.currentTimeMillis()
        val withinWindow = (now - tab.firstCrashAtMs) < 20_000L
        val count = if (withinWindow) tab.crashCount + 1 else 1
        val firstAt = if (withinWindow) tab.firstCrashAtMs else now
        applyDialogEntry(dialogQueue.removeByTab(tabId))
        webViewPool.destroyTab(tabId, tab.isPrivate)
        tabSession.updateTab(tabId) {
            it.copy(crashCount = count, firstCrashAtMs = firstAt, isCrashed = count > 2, isLoading = count <= 2, savedState = null, isHibernated = false)
        }
    }

    fun enqueueDownload(url: String, fileName: String, mimeType: String, userAgent: String?) =
        downloadsController.enqueue(url, fileName, mimeType, userAgent)
    fun saveBlobDownload(fileName: String, mimeType: String, dataUrl: String) =
        downloadsController.saveBlob(fileName, mimeType, dataUrl)
    fun openDownload(localUri: String?, mimeType: String?, fileName: String?) =
        downloadsController.open(localUri, mimeType, fileName)

    fun openTextBlocks() {
        val tab = tabSession.activeTab
        val wv = webViewPool.getExisting(tab.id)
        if (tab.isNewTab || wv == null) { setOverlay(ActiveOverlay.TABS); return }
        setOverlay(ActiveOverlay.TEXT_BLOCKS)
        pageTools.extractTextBlocks(wv)
    }

    fun copyTextToClipboard(text: String, toastMessage: String) = pageTools.copyToClipboard(text, toastMessage)
    fun saveExtractedTextBlocks(text: String, blockCount: Int) {
        val tab = tabSession.activeTab
        pageTools.saveExtractedText(tab.title.ifBlank { tab.displayDomain }, text, blockCount)
    }

    fun openImageContextMenu(imageUrl: String) = _uiState.update { it.copy(pendingImageContextUrl = imageUrl) }
    fun dismissImageContextMenu() = _uiState.update { it.copy(pendingImageContextUrl = null) }
    fun shareImage(imageUrl: String) = pageTools.shareImage(imageUrl, webViewPool.getExisting(tabSession.activeTab.id)?.settings?.userAgentString)
    fun copyImage(imageUrl: String) = pageTools.copyImage(imageUrl, webViewPool.getExisting(tabSession.activeTab.id)?.settings?.userAgentString)
    fun downloadImage(imageUrl: String) = BrowserFeatureActions.handleImageDownload(
        imageUrl, webViewPool.getExisting(tabSession.activeTab.id),
        onEnqueue = { u, n, m, ua -> enqueueDownload(u, n, m, ua) },
        onSaveDataUrl = { n, m, d -> saveBlobDownload(n, m, d) },
    )

    fun trimUnderMemoryPressure() = tabSession.trimUnderMemoryPressure()

    fun refreshFiltersNow() {
        if (_uiState.value.isRefreshingFilters) return
        val app = getApplication<Application>()
        val workId = FilterUpdateWorker.triggerNow(app)
        _uiState.update { it.copy(isRefreshingFilters = true) }
        showToast(localizedString(dev.purpose.serenade.R.string.refreshing_filters))
        viewModelScope.launch {
            val info = WorkManager.getInstance(app).getWorkInfoByIdFlow(workId)
                .first { it != null && it.state.isFinished }
            _uiState.update { it.copy(isRefreshingFilters = false) }
            if (info?.state == WorkInfo.State.SUCCEEDED) {
                val (lists, rules, kept) = BrowserFeatureActions.extractFilterResult(info.outputData)
                showToast(BrowserFeatureActions.formatFilterSuccessMessage(lists, rules, kept))
            } else showToast(info?.outputData?.getString(FilterUpdateWorker.KEY_RESULT_ERROR) ?: localizedString(dev.purpose.serenade.R.string.failed_refresh_filters))
        }
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        viewModelScope.launch {
            var after = settings.value
            repository.prefs.update { current -> transform(current).also { after = it } }
            adblockManager.enabled = after.adblockEnabled
            tabSession.tabs.value.forEach { tab ->
                webViewPool.getExisting(tab.id)?.let { wv ->
                    HardenedWebSettings.applyCookiePolicy(wv, after.blockThirdPartyCookies)
                    HardenedWebSettings.applyBfCache(wv, after.bfCacheEnabled)
                }
            }
        }
    }

    private fun localizedString(@androidx.annotation.StringRes resId: Int, vararg formatArgs: Any): String {
        val app = getApplication<Application>()
        val lang = if (settings.value.appLanguage.equals("ru", ignoreCase = true)) "ru" else "en"
        val config = android.content.res.Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(lang))
        }
        val res = app.createConfigurationContext(config).resources
        return if (formatArgs.isEmpty()) res.getString(resId) else res.getString(resId, *formatArgs)
    }

    fun showToast(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, onTap: (() -> Unit)? = null) {
        _uiState.update {
            it.copy(toast = SereneToastData(id = System.nanoTime(), message = message.lowercase(Locale.ROOT), actionLabel = actionLabel?.lowercase(Locale.ROOT), onAction = onAction, onTap = onTap))
        }
    }
    fun dismissToast() = _uiState.update { it.copy(toast = null) }

    private fun applyDialogEntry(entry: BrowserDialogQueue.Entry?) {
        _uiState.update {
            it.copy(
                pendingPermission = (entry as? BrowserDialogQueue.Entry.Permission)?.prompt,
                pendingJsDialog = (entry as? BrowserDialogQueue.Entry.JsDialog)?.dialog,
                pendingSslError = (entry as? BrowserDialogQueue.Entry.SslError)?.error,
                pendingExternalApp = (entry as? BrowserDialogQueue.Entry.ExternalApp)?.prompt,
            )
        }
    }
    fun setPermissionPrompt(prompt: PendingPermissionPrompt?, tabId: String? = null) = applyDialogEntry(
        if (prompt != null) dialogQueue.enqueue(BrowserDialogQueue.Entry.Permission(prompt, tabId)) else dialogQueue.dismissActive(),
    )
    fun setJsDialog(dialog: PendingJsDialog?, tabId: String? = null) = applyDialogEntry(
        if (dialog != null) dialogQueue.enqueue(BrowserDialogQueue.Entry.JsDialog(dialog, tabId)) else dialogQueue.dismissActive(),
    )
    fun setSslError(err: PendingSslError?, tabId: String? = null) = applyDialogEntry(
        if (err != null) dialogQueue.enqueue(BrowserDialogQueue.Entry.SslError(err, tabId)) else dialogQueue.dismissActive(),
    )
    fun setExternalAppPrompt(p: PendingExternalAppPrompt?, tabId: String? = null) = applyDialogEntry(
        if (p != null) dialogQueue.enqueue(BrowserDialogQueue.Entry.ExternalApp(p, tabId)) else dialogQueue.dismissActive(),
    )
    fun offerExternalApp(label: String, targetSummary: String, intent: Intent, tabId: String? = null, onStay: () -> Unit = {}) {
        setExternalAppPrompt(
            PendingExternalAppPrompt(label, targetSummary, {
                runCatching { getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, onStay),
            tabId = tabId,
        )
    }

    fun checkForUpdates(repoSlugOrUrl: String, currentVersion: String) =
        updateController.checkForUpdates(repoSlugOrUrl, currentVersion, settings.value.includeBetaUpdates)
    fun startInAppUpdateDownload() = updateController.startDownload()
    fun installReadyUpdate() = updateController.installReady()
    fun dismissUpdateDialog() = updateController.dismiss()

    fun getElementRulesForHostSync(host: String): List<String> = sitePolicy.getElementRulesForHostSync(host)
    fun addElementRule(host: String, selector: String) = sitePolicy.addElementRule(host, selector)
    fun removeElementRule(host: String, selector: String) {
        sitePolicy.removeElementRule(host, selector)
        showToast(localizedString(dev.purpose.serenade.R.string.toast_restored_element, host.lowercase(Locale.ROOT).trim()))
    }
    fun clearElementRulesForCurrentSite() {
        val tab = tabSession.activeTab
        val h = SearchResolver.extractHost(tab.url)?.lowercase(Locale.ROOT).orEmpty()
        if (h.isEmpty()) return
        sitePolicy.clearElementRulesForHost(h)
        BrowserFeatureActions.applyElementRulesToWebView(webViewPool.getExisting(tab.id), emptyList())
    }
    fun toggleSiteRelaxationForCurrentSite(): Boolean {
        val tab = tabSession.activeTab
        val h = SearchResolver.extractHost(tab.url)?.lowercase(Locale.ROOT).orEmpty()
        if (h.isEmpty()) return false
        val relaxed = sitePolicy.toggleTemporaryRelaxation(h)
        webViewPool.getExisting(tab.id)?.reload()
        return relaxed
    }
    fun isCurrentSiteRelaxed(): Boolean {
        val h = SearchResolver.extractHost(tabSession.activeTab.url)?.lowercase(Locale.ROOT).orEmpty()
        return h.isNotEmpty() && sitePolicy.isTemporarilyRelaxed(h)
    }

    fun startElementPicker() {
        val tab = tabSession.activeTab; val wv = webViewPool.getExisting(tab.id)
        if (tab.isNewTab || wv == null) { showToast(localizedString(dev.purpose.serenade.R.string.toast_open_website_first)); return }
        pageTools.startElementPicker(wv)
    }
    fun startElementZapper() {
        val tab = tabSession.activeTab; val wv = webViewPool.getExisting(tab.id)
        if (tab.isNewTab || wv == null) { showToast(localizedString(dev.purpose.serenade.R.string.toast_open_website_first)); return }
        pageTools.startElementZapper(wv)
    }
    fun startElementUnpicker() {
        val tab = tabSession.activeTab; val wv = webViewPool.getExisting(tab.id)
        val h = SearchResolver.extractHost(tab.url)?.lowercase(Locale.ROOT).orEmpty()
        if (tab.isNewTab || wv == null || h.isEmpty()) { showToast(localizedString(dev.purpose.serenade.R.string.toast_open_website_first)); return }
        pageTools.startElementUnpicker(wv, h, sitePolicy.getElementRulesForHostSync(h))
    }

    fun blockedCountForActiveTab(): Int = adblockManager.eventLog.countForTab(tabSession.activeTabId.value)
    fun recentBlockedForActiveTab() = adblockManager.eventLog.recentForTab(tabSession.activeTabId.value)

    fun clearClosedTabs() {
        viewModelScope.launch { repository.clearClosedTabs() }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun deleteDownload(id: Long) {
        viewModelScope.launch { repository.deleteDownload(id) }
    }

    fun setFilterListEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setFilterListEnabled(id, enabled) }
    }

    fun addCustomFilterList(url: String) {
        viewModelScope.launch { repository.addCustomFilterList("", url) }
    }

    fun deleteCustomFilterList(id: Long) {
        viewModelScope.launch { repository.deleteCustomFilterList(id) }
    }

    fun setUserscriptEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setUserscriptEnabled(id, enabled) }
    }

    fun deleteUserscript(id: Long) {
        viewModelScope.launch { repository.deleteUserscript(id) }
    }

    fun saveGmValue(scriptId: Long, key: String, value: String) {
        if (key.isEmpty() || key.length > 256 || value.length > 16_384) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.setScriptValue(scriptId, key, value) }
        }
    }

    fun deleteGmValue(scriptId: Long, key: String) {
        if (key.isEmpty() || key.length > 256) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.setScriptValue(scriptId, key, "") }
        }
    }

    private fun refreshBookmarkState() {
        val url = tabSession.activeTab.url
        viewModelScope.launch {
            val bookmarked = repository.isBookmarked(url)
            if (tabSession.activeTab.url == url) {
                _uiState.update { if (it.isCurrentBookmarked == bookmarked) it else it.copy(isCurrentBookmarked = bookmarked) }
            }
        }
    }

    override fun onCleared() {
        dialogQueue.clear()
        tabSession.destroyAll()
        thumbnailCache.shutdown()
        super.onCleared()
    }
}
