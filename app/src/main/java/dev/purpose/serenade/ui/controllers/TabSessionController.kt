package dev.purpose.serenade.ui.controllers

import android.webkit.WebView
import dev.purpose.serenade.data.db.ClosedTabEntity
import dev.purpose.serenade.data.repository.BrowserRepository
import dev.purpose.serenade.data.search.SearchResolver
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.ThumbnailCache
import dev.purpose.serenade.engine.WebViewPool
import dev.purpose.serenade.ui.BrowserFeatureActions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Isolated controller for tab lifecycle, Normal/Private switching, LRU hibernation,
 * thumbnail capture, and debounced `open_tabs` persistence.
 */
class TabSessionController(
    private val repository: BrowserRepository,
    private val webViewPool: WebViewPool,
    private val thumbnailCache: ThumbnailCache,
    private val scope: CoroutineScope,
    private val onToast: (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    private val onActiveTabChanged: () -> Unit,
    private val onTabClosed: (tabId: String) -> Unit = {},
) {
    private val initialTab = BrowserTab()

    private val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _isPrivateMode = MutableStateFlow(false)
    val isPrivateMode: StateFlow<Boolean> = _isPrivateMode.asStateFlow()

    private var lastNormalTabId: String = initialTab.id
    private var lastPrivateTabId: String? = null
    private var persistJob: Job? = null

    private data class ClosedUndoSnapshot(
        val tab: BrowserTab,
        val savedState: android.os.Bundle?,
    )
    private var lastClosedUndo: ClosedUndoSnapshot? = null

    val activeTab: BrowserTab
        get() {
            val all = _tabs.value
            val curId = _activeTabId.value
            return all.firstOrNull { it.id == curId }
                ?: all.firstOrNull { it.isPrivate == _isPrivateMode.value }
                ?: all.first()
        }

    fun restoreSavedTabs() {
        scope.launch(Dispatchers.IO) {
            val savedTabs = BrowserFeatureActions.restoreBrowserTabs(repository.getOpenTabs()) ?: return@launch
            val (restored, activeId) = savedTabs
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                val cur = _tabs.value
                if (cur.size == 1 && cur[0].id == initialTab.id && cur[0].isNewTab) {
                    lastNormalTabId = activeId
                    _tabs.value = restored
                    _activeTabId.value = activeId
                    _isPrivateMode.value = false
                    onActiveTabChanged()
                }
            }
            val keepIds = _tabs.value.map { it.id }.toSet()
            thumbnailCache.pruneOrphans(keepIds)
        }
    }

    fun openNewTab(url: String = SearchResolver.NEW_TAB_URL, isPrivate: Boolean = _isPrivateMode.value) {
        captureActiveThumbnail()
        val newTab = BrowserTab(url = url, isPrivate = isPrivate)
        if (isPrivate) lastPrivateTabId = newTab.id else lastNormalTabId = newTab.id
        _tabs.update { it + newTab }
        _activeTabId.value = newTab.id
        _isPrivateMode.value = isPrivate
        trimPool()
        onActiveTabChanged()
        persistOpenTabs()
    }

    fun selectTab(tabId: String) {
        if (_activeTabId.value != tabId) captureActiveThumbnail()
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        if (target.isPrivate) lastPrivateTabId = target.id else lastNormalTabId = target.id
        _tabs.update { list ->
            list.map { tab -> if (tab.id == tabId) tab.copy(lastActiveAtMs = System.currentTimeMillis()) else tab }
        }
        _activeTabId.value = tabId
        _isPrivateMode.value = target.isPrivate
        trimPool()
        onActiveTabChanged()
        persistOpenTabs()
    }

    fun cycleTab(delta: Int) {
        val spaceTabs = _tabs.value.filter { it.isPrivate == _isPrivateMode.value }
        if (spaceTabs.size < 2) return
        val idx = spaceTabs.indexOfFirst { it.id == _activeTabId.value }.coerceAtLeast(0)
        val nextIdx = ((idx + delta) % spaceTabs.size + spaceTabs.size) % spaceTabs.size
        if (nextIdx != idx) selectTab(spaceTabs[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        val list = _tabs.value
        val target = list.firstOrNull { it.id == tabId } ?: return
        val savedBundle = if (!target.isPrivate && !target.isNewTab) {
            webViewPool.getExisting(tabId)?.let { wv ->
                android.os.Bundle().also { b -> runCatching { wv.saveState(b) } }.takeIf { !it.isEmpty }
            } ?: target.savedState
        } else {
            null
        }
        onTabClosed(tabId)
        webViewPool.destroyTab(tabId, target.isPrivate)
        thumbnailCache.remove(tabId)
        if (!target.isPrivate && !target.isNewTab) {
            val snapshot = ClosedUndoSnapshot(target, savedBundle)
            lastClosedUndo = snapshot
            val archivedIdDeferred = CompletableDeferred<Long>()
            scope.launch { archivedIdDeferred.complete(repository.archiveClosedTab(target.url, target.title)) }
            onToast("closed", "undo") {
                scope.launch {
                    val archivedId = archivedIdDeferred.await()
                    if (archivedId > 0L) repository.removeClosedTab(archivedId)
                }
                val undoSnap = lastClosedUndo?.takeIf { it.tab.id == snapshot.tab.id }
                lastClosedUndo = null
                if (undoSnap != null) {
                    val restored = BrowserTab(
                        url = undoSnap.tab.url,
                        title = undoSnap.tab.title,
                        isPrivate = false,
                        isDesktopMode = undoSnap.tab.isDesktopMode,
                        savedState = undoSnap.savedState,
                    )
                    lastNormalTabId = restored.id
                    _tabs.update { it + restored }
                    _activeTabId.value = restored.id
                    _isPrivateMode.value = false
                    trimPool()
                    onActiveTabChanged()
                    persistOpenTabs()
                } else {
                    openNewTab(target.url, isPrivate = false)
                }
            }
        }
        val remaining = list.filterNot { it.id == tabId }
        val sameSpaceRemaining = remaining.filter { it.isPrivate == target.isPrivate }
        if (sameSpaceRemaining.isNotEmpty()) {
            val nextActive = if (_activeTabId.value == tabId) sameSpaceRemaining.last().id else _activeTabId.value
            if (target.isPrivate) lastPrivateTabId = nextActive else lastNormalTabId = nextActive
            _tabs.value = remaining
            _activeTabId.value = nextActive
        } else if (target.isPrivate) {
            lastPrivateTabId = null
            val normalTabs = remaining.filterNot { it.isPrivate }
            if (normalTabs.isEmpty()) {
                val fresh = BrowserTab(isPrivate = false)
                lastNormalTabId = fresh.id
                _tabs.value = listOf(fresh)
                _activeTabId.value = fresh.id
            } else {
                val backId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
                lastNormalTabId = backId
                _tabs.value = remaining
                _activeTabId.value = backId
            }
            _isPrivateMode.value = false
        } else {
            val fresh = BrowserTab(isPrivate = false)
            lastNormalTabId = fresh.id
            _tabs.value = remaining + fresh
            _activeTabId.value = fresh.id
            _isPrivateMode.value = false
        }
        onActiveTabChanged()
        persistOpenTabs()
    }

    fun togglePrivateTab() {
        val enteringPrivate = !_isPrivateMode.value
        captureActiveThumbnail()
        if (enteringPrivate) {
            val privateTabs = _tabs.value.filter { it.isPrivate }
            if (privateTabs.isEmpty()) {
                openNewTab(isPrivate = true)
            } else {
                val targetId = privateTabs.firstOrNull { it.id == lastPrivateTabId }?.id ?: privateTabs.last().id
                lastPrivateTabId = targetId
                _isPrivateMode.value = true
                _activeTabId.value = targetId
                onActiveTabChanged()
            }
        } else {
            val normalTabs = _tabs.value.filterNot { it.isPrivate }
            if (normalTabs.isEmpty()) {
                openNewTab(isPrivate = false)
            } else {
                val targetId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
                lastNormalTabId = targetId
                _isPrivateMode.value = false
                _activeTabId.value = targetId
                onActiveTabChanged()
            }
        }
    }

    fun closeAllPrivateTabs() {
        val privateTabs = _tabs.value.filter { it.isPrivate }
        privateTabs.forEach { tab ->
            onTabClosed(tab.id)
            webViewPool.destroyTab(tab.id, isPrivate = true)
            thumbnailCache.remove(tab.id)
        }
        if (privateTabs.isEmpty()) {
            webViewPool.wipePrivateProfile()
        }
        lastPrivateTabId = null
        val normalTabs = _tabs.value.filterNot { it.isPrivate }
        if (normalTabs.isEmpty()) {
            val fresh = BrowserTab(isPrivate = false)
            lastNormalTabId = fresh.id
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            val targetId = normalTabs.firstOrNull { it.id == lastNormalTabId }?.id ?: normalTabs.last().id
            lastNormalTabId = targetId
            _tabs.value = normalTabs
            _activeTabId.value = targetId
        }
        _isPrivateMode.value = false
        onToast("private tabs cleared", null, null)
        trimPool()
        onActiveTabChanged()
        persistOpenTabs()
    }

    fun restoreClosedTab(entry: ClosedTabEntity) {
        scope.launch { repository.removeClosedTab(entry.id) }
        openNewTab(url = entry.url)
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { current ->
            var changed = false
            val next = current.map { t ->
                if (t.id == tabId) transform(t).also { if (it !== t) changed = true } else t
            }
            if (changed) next else current
        }
    }

    fun captureThumbnail(tabId: String, webView: WebView?) {
        if (webView == null) return
        val isPrivate = _tabs.value.firstOrNull { it.id == tabId }?.isPrivate == true
        thumbnailCache.captureFromWebView(tabId, webView, persistToDisk = !isPrivate)
    }

    fun captureActiveThumbnail() {
        val active = activeTab
        if (active.isNewTab || active.isCrashed) return
        webViewPool.getExisting(active.id)?.let { wv ->
            thumbnailCache.captureFromWebView(active.id, wv, persistToDisk = !active.isPrivate)
        }
    }

    fun persistOpenTabs() {
        persistJob?.cancel()
        persistJob = scope.launch(Dispatchers.IO) {
            delay(250L)
            repository.saveOpenTabs(BrowserFeatureActions.buildOpenTabEntities(_tabs.value, _activeTabId.value))
        }
    }

    fun trimPool() {
        val protected = _tabs.value.filter { it.isAudioPlaying || it.isPrivate }.map { it.id }.toSet()
        val hibernated = webViewPool.trimToLru(_activeTabId.value, protected)
        if (hibernated.isEmpty()) return
        _tabs.update { list -> list.map { t -> hibernated[t.id]?.let { b -> t.copy(isHibernated = true, savedState = b) } ?: t } }
    }

    fun trimUnderMemoryPressure() {
        val protected = _tabs.value.filter { it.isAudioPlaying || it.isPrivate }.map { it.id }.toSet()
        val hibernated = webViewPool.trimUnderMemoryPressure(_activeTabId.value, protected)
        if (hibernated.isEmpty()) return
        _tabs.update { list -> list.map { t -> hibernated[t.id]?.let { b -> t.copy(isHibernated = true, savedState = b) } ?: t } }
    }

    fun destroyAll() {
        _tabs.value.forEach { webViewPool.destroyTab(it.id, it.isPrivate) }
    }
}
