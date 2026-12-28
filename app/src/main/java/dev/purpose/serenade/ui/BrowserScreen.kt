package dev.purpose.serenade.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import dev.purpose.serenade.BuildConfig
import dev.purpose.serenade.adblock.FilterUpdateWorker
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.SereneGlassToastHost
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.engine.AuthTabLauncher
import dev.purpose.serenade.engine.HardenedWebSettings
import dev.purpose.serenade.engine.SerenadeWebChromeClient
import dev.purpose.serenade.engine.SerenadeWebViewClient
import dev.purpose.serenade.engine.UserscriptInjector
import dev.purpose.serenade.ui.components.AdaptiveAddressBar
import dev.purpose.serenade.ui.components.ArchiveSheet
import dev.purpose.serenade.ui.components.BookmarksSheet
import dev.purpose.serenade.ui.components.BottomOmniboxSheet
import dev.purpose.serenade.ui.components.BrowserDialogsHost
import dev.purpose.serenade.ui.components.CrashRecoveryOverlay
import dev.purpose.serenade.ui.components.DepthStackTabSwitcher
import dev.purpose.serenade.ui.components.DownloadsSheet
import dev.purpose.serenade.ui.components.FlagsDebugScreen
import dev.purpose.serenade.ui.components.HistorySheet
import dev.purpose.serenade.ui.components.NewTabScreen
import dev.purpose.serenade.ui.components.PrismMorphMenu
import dev.purpose.serenade.ui.components.SettingsScreen
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
    onRequestFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
) {
    val state by viewModel.uiState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()
    val closedTabs by viewModel.closedTabs.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val filterLists by viewModel.filterLists.collectAsState()
    val userscripts by viewModel.userscripts.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    val activeTab = state.activeTab
    val darkeningActive = activeTab.darkModeOverride ?: settings.algorithmicDarkeningDefault

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (activeTab.isNewTab) {
            NewTabScreen(
                isPrivate = activeTab.isPrivate,
                onSearchClick = { viewModel.setOverlay(ActiveOverlay.OMNIBOX) },
                onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
            )
        } else if (activeTab.isCrashed) {
            CrashRecoveryOverlay(
                onReload = { viewModel.navigateActive(activeTab.url) },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                val bar: @Composable () -> Unit = {
                    AdaptiveAddressBar(
                        domain = activeTab.displayDomain,
                        isSecure = activeTab.isSecure,
                        isLoading = activeTab.isLoading,
                        sampledColorHex = activeTab.dominantColorHex,
                        darkeningActive = darkeningActive,
                        position = settings.addressBarPosition,
                        onBarClick = { viewModel.setOverlay(ActiveOverlay.OMNIBOX) },
                        onBarLongClick = {
                            clipboard.setText(AnnotatedString(activeTab.url))
                            viewModel.showToast("скопировано")
                        },
                        onSwipeTab = { delta -> viewModel.cycleTab(delta) },
                        onSwipeToTabs = {
                            val wv = viewModel.webViewPool.getExisting(activeTab.id)
                            viewModel.captureThumbnail(activeTab.id, wv)
                            viewModel.setOverlay(ActiveOverlay.TABS)
                        },
                        onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
                        onMenuAnchorPositioned = { rect -> menuAnchor = rect },
                    )
                }

                if (settings.addressBarPosition == AddressBarPosition.TOP) {
                    bar()
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    key(activeTab.id) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { _ ->
                                val wv = viewModel.webViewPool.getOrCreate(
                                    tabId = activeTab.id,
                                    isPrivate = activeTab.isPrivate,
                                ) { webView ->
                                    HardenedWebSettings.apply(
                                        webView = webView,
                                        darkeningEnabled = darkeningActive,
                                        blockThirdPartyCookies = settings.blockThirdPartyCookies,
                                        desktopMode = activeTab.isDesktopMode,
                                        bfCacheEnabled = settings.bfCacheEnabled,
                                    )
                                    UserscriptInjector.installDocumentStartPolyfill(context, webView)
                                    webView.webViewClient = SerenadeWebViewClient(
                                        context = context,
                                        tabId = activeTab.id,
                                        adblockManager = viewModel.adblockManager,
                                        isHttpsOnlyEnabled = { viewModel.settings.value.httpsOnlyEnabled },
                                        onPageStartedCallback = { u -> viewModel.onPageStarted(activeTab.id, u) },
                                        onPageFinishedCallback = { u, t ->
                                            viewModel.onPageFinished(activeTab.id, u, t)
                                            UserscriptInjector.injectMatching(
                                                context,
                                                webView,
                                                u,
                                                viewModel.userscripts.value,
                                            )
                                        },
                                        onDominantColorSampled = { c -> viewModel.onDominantColor(activeTab.id, c) },
                                        onHistoryStateChanged = { b, f -> viewModel.onHistoryState(activeTab.id, b, f) },
                                        onHttpsUpgradeFailed = { httpUrl ->
                                            viewModel.showToast(
                                                message = "сайт не поддерживает https",
                                                actionLabel = "открыть http?",
                                                onAction = { webView.loadUrl(httpUrl) },
                                            )
                                        },
                                        onExternalAppIntent = { label, intent ->
                                            viewModel.offerExternalApp(label, intent)
                                        },
                                        onOAuthDetected = { oauthUrl ->
                                            AuthTabLauncher.launch(context, oauthUrl)
                                        },
                                        onSslErrorPrompt = { err -> viewModel.setSslError(err) },
                                        onRenderCrash = { id -> viewModel.onRenderProcessCrash(id) },
                                    )
                                    webView.webChromeClient = SerenadeWebChromeClient(
                                        onProgressChangedCallback = {},
                                        onTitleChangedCallback = { t ->
                                            viewModel.onPageFinished(activeTab.id, webView.url ?: activeTab.url, t)
                                        },
                                        onShowCustomViewCallback = onShowCustomView,
                                        onHideCustomViewCallback = onHideCustomView,
                                        onShowFileChooserCallback = onRequestFileChooser,
                                        onPermissionPrompt = { p -> viewModel.setPermissionPrompt(p) },
                                        onJsDialog = { d -> viewModel.setJsDialog(d) },
                                        onOpenNewTabUrl = { u -> viewModel.openNewTab(u) },
                                    )
                                    webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                                        if (url.startsWith("blob:") || url.startsWith("data:")) {
                                            val qUrl = org.json.JSONObject.quote(url)
                                            val qName = org.json.JSONObject.quote(fileName)
                                            val qMime = org.json.JSONObject.quote(mimeType)
                                            webView.evaluateJavascript(
                                                "if(window.__serenadeFetchBlob){window.__serenadeFetchBlob($qUrl,$qName,$qMime);}",
                                                null,
                                            )
                                        } else {
                                            viewModel.enqueueDownload(url, fileName, mimeType, userAgent)
                                        }
                                    }
                                    val saved = activeTab.savedState
                                    if (saved != null) {
                                        webView.restoreState(saved)
                                    } else {
                                        webView.loadUrl(activeTab.url)
                                    }
                                }
                                if (activity != null) {
                                    viewModel.webViewPool.attachToActivity(activeTab.id, activity)
                                }
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                wv
                            },
                            update = { webView ->
                                if (webView.url != activeTab.url && !activeTab.isLoading && activeTab.url.startsWith("http")) {
                                    webView.loadUrl(activeTab.url)
                                }
                            },
                        )
                    }
                }

                if (settings.addressBarPosition == AddressBarPosition.BOTTOM) {
                    bar()
                }
            }
        }

        // Animated Menu (`⋯`)
        PrismMorphMenu(
            visible = state.overlay == ActiveOverlay.PRISM_MENU,
            anchorRect = menuAnchor,
            canGoBack = activeTab.canGoBack,
            canGoForward = activeTab.canGoForward,
            isBookmarked = state.isCurrentBookmarked,
            isDesktopMode = activeTab.isDesktopMode,
            isDarkModeOn = darkeningActive,
            onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
            onBack = { viewModel.webViewPool.getExisting(activeTab.id)?.goBack() },
            onForward = { viewModel.webViewPool.getExisting(activeTab.id)?.goForward() },
            onReload = { viewModel.webViewPool.getExisting(activeTab.id)?.reload() },
            onToggleBookmark = { viewModel.toggleBookmarkCurrent() },
            onShare = {
                if (!activeTab.isNewTab && activeTab.url.isNotBlank()) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, activeTab.url)
                    }
                    runCatching { context.startActivity(Intent.createChooser(share, "share")) }
                }
            },
            onToggleDesktop = { viewModel.toggleDesktopMode() },
            onToggleDarkMode = { viewModel.toggleSiteDarkMode() },
            onOpenBookmarks = { viewModel.setOverlay(ActiveOverlay.BOOKMARKS) },
            onOpenHistory = { viewModel.setOverlay(ActiveOverlay.HISTORY) },
            onOpenDownloads = { viewModel.setOverlay(ActiveOverlay.DOWNLOADS) },
            onOpenSettings = { viewModel.setOverlay(ActiveOverlay.SETTINGS) },
        )

        // Animated keyboard-anchored Omnibox with single-back dismissal
        BottomOmniboxSheet(
            visible = state.overlay == ActiveOverlay.OMNIBOX,
            initialText = if (activeTab.isNewTab) "" else activeTab.url,
            suggestionsEnabled = settings.suggestionsEnabled,
            suggestions = state.suggestions,
            onQueryChanged = { viewModel.updateSuggestions(it) },
            onSubmit = { viewModel.navigateActive(it) },
            onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
        )

        // Animated 3D Depth Stack Tab Switcher
        AnimatedVisibility(
            visible = state.overlay == ActiveOverlay.TABS,
            enter = fadeIn(tween(SereneMotion.OVERLAY_FADE_MS, easing = SereneMotion.EaseOutCubic)) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = SereneMotion.SearchOpenSpring,
                ),
            exit = fadeOut(tween(SereneMotion.STATE_DURATION_MS, easing = SereneMotion.EaseInCubic)) +
                scaleOut(
                    targetScale = 0.95f,
                    animationSpec = SereneMotion.SearchCloseSpring,
                ),
        ) {
            DepthStackTabSwitcher(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                closedCount = closedTabs.size,
                thumbnailProvider = { id -> viewModel.getThumbnail(id) },
                onSelectTab = { id -> viewModel.selectTab(id) },
                onCloseTab = { id -> viewModel.closeTab(id) },
                onToggleMute = { id -> viewModel.toggleAudioMute(id) },
                onOpenArchive = { viewModel.setOverlay(ActiveOverlay.ARCHIVE) },
                onTogglePrivate = { viewModel.togglePrivateTab() },
                onNewTab = { viewModel.openNewTab() },
                onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
            )
        }

        // Animated full-screen sheets (FlClash tab/page slide + fade)
        val sheetOverlay = when (state.overlay) {
            ActiveOverlay.ARCHIVE,
            ActiveOverlay.BOOKMARKS,
            ActiveOverlay.HISTORY,
            ActiveOverlay.DOWNLOADS,
            ActiveOverlay.SETTINGS,
            ActiveOverlay.FLAGS,
            -> state.overlay
            else -> null
        }
        AnimatedContent(
            targetState = sheetOverlay,
            transitionSpec = {
                val enter = slideInHorizontally(
                    animationSpec = tween(SereneMotion.TAB_SLIDE_MS, easing = SereneMotion.EaseOutCubic),
                    initialOffsetX = { it / 6 },
                ) + fadeIn(tween(SereneMotion.OVERLAY_FADE_MS, easing = SereneMotion.EaseOutCubic))
                val exit = slideOutHorizontally(
                    animationSpec = tween(SereneMotion.OVERLAY_FADE_MS, easing = SereneMotion.EaseInCubic),
                    targetOffsetX = { it / 8 },
                ) + fadeOut(tween(SereneMotion.STATE_DURATION_MS, easing = SereneMotion.EaseInCubic))
                enter togetherWith exit
            },
            label = "sheetOverlayTransition",
        ) { overlay ->
            when (overlay) {
                ActiveOverlay.ARCHIVE -> ArchiveSheet(
                    items = closedTabs,
                    onRestore = { entry -> viewModel.restoreClosedTab(entry) },
                    onClearAll = { scope.launch { viewModel.repository.clearClosedTabs() } },
                    onClose = { viewModel.setOverlay(ActiveOverlay.TABS) },
                )
                ActiveOverlay.BOOKMARKS -> BookmarksSheet(
                    items = bookmarks,
                    onOpenUrl = { u -> viewModel.navigateActive(u) },
                    onDelete = { u -> scope.launch { viewModel.repository.toggleBookmark(u, "") } },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.HISTORY -> HistorySheet(
                    items = history,
                    onOpenUrl = { u -> viewModel.navigateActive(u) },
                    onClearAll = { scope.launch { viewModel.repository.clearHistory() } },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.DOWNLOADS -> DownloadsSheet(
                    items = downloads,
                    onDelete = { id -> scope.launch { viewModel.repository.deleteDownload(id) } },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.SETTINGS -> SettingsScreen(
                    settings = settings,
                    filterLists = filterLists,
                    userscripts = userscripts,
                    onUpdateSettings = { t -> viewModel.updateSettings(t) },
                    onToggleFilterList = { id, en -> scope.launch { viewModel.repository.setFilterListEnabled(id, en) } },
                    onAddCustomFilterList = { url -> scope.launch { viewModel.repository.addCustomFilterList("", url) } },
                    onRefreshFiltersNow = { FilterUpdateWorker.triggerNow(context) },
                    onToggleUserscript = { id, en -> scope.launch { viewModel.repository.setUserscriptEnabled(id, en) } },
                    onDeleteUserscript = { id -> scope.launch { viewModel.repository.deleteUserscript(id) } },
                    onCheckUpdates = {
                        viewModel.checkForUpdates(BuildConfig.GITHUB_REPO_SLUG, BuildConfig.VERSION_NAME)
                    },
                    onOpenFlags = { viewModel.setOverlay(ActiveOverlay.FLAGS) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
                ActiveOverlay.FLAGS -> FlagsDebugScreen(
                    settings = settings,
                    liveWebViews = viewModel.webViewPool.liveCount(),
                    adblockManager = viewModel.adblockManager,
                    onUpdateSettings = { t -> viewModel.updateSettings(t) },
                    onClose = { viewModel.setOverlay(ActiveOverlay.SETTINGS) },
                )
                else -> Unit
            }
        }

        BrowserDialogsHost(
            permission = state.pendingPermission,
            jsDialog = state.pendingJsDialog,
            sslError = state.pendingSslError,
            onClearPermission = { viewModel.setPermissionPrompt(null) },
            onClearJsDialog = { viewModel.setJsDialog(null) },
            onClearSslError = { viewModel.setSslError(null) },
        )

        SereneGlassToastHost(
            toast = state.toast,
            onDismiss = { viewModel.dismissToast() },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
