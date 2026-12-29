package dev.purpose.serenade.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.hypot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import dev.purpose.serenade.BuildConfig
import dev.purpose.serenade.adblock.FilterUpdateWorker
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.SereneGlassToastHost
import dev.purpose.serenade.design.theme.LocalSerenePalette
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
import org.json.JSONObject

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

    val palette = LocalSerenePalette.current
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    var barHeightPx by remember { mutableIntStateOf(0) }
    var tabSlideDir by remember { mutableIntStateOf(0) }
    var pendingHeroZoom by remember { mutableStateOf(false) }
    var pendingIrisBloom by remember { mutableStateOf(false) }
    val tabTransitionOffsetX = remember { Animatable(0f) }
    val heroZoomProgress = remember { Animatable(1f) }
    val irisBloomProgress = remember { Animatable(1f) }
    val tabSlideDistancePx = with(density) { 96.dp.toPx() }
    val activeTab = state.activeTab
    // Site dark mode automatically follows the app theme (Graphite = dark, Glass = light).
    val darkeningActive = palette.isDark

    LaunchedEffect(activeTab.id) {
        val dir = tabSlideDir
        if (dir != 0) {
            tabSlideDir = 0
            tabTransitionOffsetX.snapTo(dir * tabSlideDistancePx)
            tabTransitionOffsetX.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
            )
        }
        if (pendingHeroZoom) {
            pendingHeroZoom = false
            heroZoomProgress.snapTo(0f)
            heroZoomProgress.animateTo(
                targetValue = 1f,
                animationSpec = SereneMotion.HeroZoomEnterSpring,
            )
        }
        if (pendingIrisBloom) {
            pendingIrisBloom = false
            irisBloomProgress.snapTo(0f)
            irisBloomProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SereneMotion.BLOOM_SPAN_MS,
                    easing = SereneMotion.BloomCurve,
                ),
            )
        }
    }

    // Keep system status/nav bar icon polarity crisp on NewTab, Crash overlay, and every full-screen sheet
    val overlayOverridesBars = state.overlay != ActiveOverlay.NONE || activeTab.isNewTab || activeTab.isCrashed
    LaunchedEffect(overlayOverridesBars, palette.isDark, state.overlay) {
        if (!overlayOverridesBars) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, view)
        val useLightIcons = when (state.overlay) {
            ActiveOverlay.TABS, ActiveOverlay.OMNIBOX -> false
            else -> !palette.isDark
        }
        controller.isAppearanceLightStatusBars = useLightIcons
        controller.isAppearanceLightNavigationBars = useLightIcons
    }

    LaunchedEffect(settings.addressBarPosition, activeTab.id, activeTab.isNewTab) {
        if (activeTab.isNewTab) return@LaunchedEffect
        val wv = viewModel.webViewPool.getExisting(activeTab.id) ?: return@LaunchedEffect
        val edge = if (settings.addressBarPosition == AddressBarPosition.BOTTOM) "bottom" else "top"
        wv.evaluateJavascript(
            "(function(){window.__serenadeBarEdge='$edge';return typeof window.__serenadeSampleEdgeColor==='function'?window.__serenadeSampleEdgeColor('$edge'):'';})()",
        ) { raw ->
            val cleaned = raw?.trim()?.trim('"')?.lowercase().orEmpty()
            if (cleaned.startsWith("#") && cleaned.length == 7) {
                viewModel.onDominantColor(activeTab.id, cleaned)
            }
        }
    }

    // Apply theme-linked site darkening only when theme or active tab changes (avoids recomposition churn).
    LaunchedEffect(darkeningActive, activeTab.id, activeTab.isNewTab) {
        if (activeTab.isNewTab) return@LaunchedEffect
        val wv = viewModel.webViewPool.getExisting(activeTab.id) ?: return@LaunchedEffect
        val isChallenge = HardenedWebSettings.isAuthOrChallengeUrl(wv.url)
        HardenedWebSettings.applyDarkening(
            webView = wv,
            enabled = if (isChallenge) false else darkeningActive,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        if (activeTab.isNewTab) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val p = irisBloomProgress.value
                        if (p >= 0.999f) {
                            drawContent()
                        } else {
                            val origin = Offset(size.width * 0.85f, size.height * 0.92f)
                            val maxR = hypot(size.width, size.height) * 1.15f
                            val radius = (maxR * p).coerceAtLeast(1f)
                            val path = Path().apply {
                                addOval(Rect(center = origin, radius = radius))
                            }
                            clipPath(path) {
                                this@drawWithContent.drawContent()
                            }
                            drawCircle(
                                color = palette.accent.copy(alpha = (1f - p) * 0.34f),
                                radius = radius,
                                center = origin,
                            )
                        }
                    },
            ) {
                NewTabScreen(
                    isPrivate = activeTab.isPrivate,
                    favorites = bookmarks,
                    position = settings.addressBarPosition,
                    onOpenFavorite = { url -> viewModel.navigateActive(url) },
                    onRemoveFavorite = { url ->
                        viewModel.removeBookmark(url, showFeedback = true)
                    },
                    onSearchClick = { viewModel.setOverlay(ActiveOverlay.OMNIBOX) },
                    onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
                    onMenuAnchorPositioned = { rect -> menuAnchor = rect },
                    onSwipeToTabs = { viewModel.setOverlay(ActiveOverlay.TABS) },
                    onSwipeTab = { delta ->
                        tabSlideDir = delta
                        viewModel.cycleTab(delta)
                    },
                )
            }
        } else if (activeTab.isCrashed) {
            CrashRecoveryOverlay(
                onReload = { viewModel.navigateActive(activeTab.url) },
            )
        } else {
            val isBarBottom = settings.addressBarPosition == AddressBarPosition.BOTTOM
            val barInsetDp = with(density) { barHeightPx.toDp() }

            // Fixed-slot Box layout: WebView stays in the exact same composition slot when switching
            // TOP <-> BOTTOM, eliminating the blank/empty rectangle bug caused by Column reordering.
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isBarBottom) {
                                Modifier
                                    .statusBarsPadding()
                                    .imePadding()
                                    .padding(bottom = barInsetDp)
                            } else {
                                Modifier
                                    .navigationBarsPadding()
                                    .imePadding()
                                    .padding(top = barInsetDp)
                            },
                        )
                        .graphicsLayer {
                            val hz = heroZoomProgress.value
                            translationX = tabTransitionOffsetX.value
                            translationY = (1f - hz) * 24f * density.density
                            val s = 0.84f + 0.16f * hz
                            scaleX = s
                            scaleY = s
                            alpha = 0.65f + 0.35f * hz.coerceIn(0f, 1f)
                        },
                ) {
                    key(activeTab.id, activeTab.crashCount) {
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
                                    UserscriptInjector.installDocumentStartPolyfill(
                                        context = context,
                                        webView = webView,
                                        hasEnabledScripts = viewModel.userscripts.value.any { it.enabled },
                                    )
                                    webView.addJavascriptInterface(
                                        object {
                                            @JavascriptInterface
                                            fun postMessage(payload: String) {
                                                runCatching {
                                                    val obj = JSONObject(payload)
                                                    val name = obj.optString("name", "download.bin")
                                                    val mime = obj.optString("mime", "application/octet-stream")
                                                    val dataUrl = obj.optString("dataUrl", "")
                                                    if (dataUrl.isNotBlank()) {
                                                        viewModel.saveBlobDownload(name, mime, dataUrl)
                                                    }
                                                }
                                            }
                                        },
                                        "SerenadeBlobBridge",
                                    )
                                    webView.addJavascriptInterface(
                                        object {
                                            @JavascriptInterface
                                            fun postMessage(payload: String) {
                                                runCatching {
                                                    val obj = JSONObject(payload)
                                                    when (obj.optString("type")) {
                                                        "spa_route" -> {
                                                            val url = obj.optString("url", "")
                                                            val color = obj.optString("color", "")
                                                            webView.post {
                                                                viewModel.onSpaRoute(activeTab.id, url, color)
                                                            }
                                                        }
                                                        "edge_color" -> {
                                                            val color = obj.optString("color", "").lowercase()
                                                            if (color.startsWith("#") && color.length == 7) {
                                                                webView.post {
                                                                    viewModel.onDominantColor(activeTab.id, color)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        "SerenadePageBridge",
                                    )
                                    webView.webViewClient = SerenadeWebViewClient(
                                        context = context,
                                        tabId = activeTab.id,
                                        adblockManager = viewModel.adblockManager,
                                        isHttpsOnlyEnabled = { viewModel.settings.value.httpsOnlyEnabled },
                                        isBarAtBottom = {
                                            viewModel.settings.value.addressBarPosition == AddressBarPosition.BOTTOM
                                        },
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
                                            val qUrl = JSONObject.quote(url)
                                            val qName = JSONObject.quote(fileName)
                                            val qMime = JSONObject.quote(mimeType)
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
                                        viewModel.clearTabSavedState(activeTab.id)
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
                        )
                    }
                }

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
                    onSwipeTab = { delta ->
                        tabSlideDir = delta
                        viewModel.cycleTab(delta)
                    },
                    onSwipeToTabs = {
                        val wv = viewModel.webViewPool.getExisting(activeTab.id)
                        viewModel.captureThumbnail(activeTab.id, wv)
                        viewModel.setOverlay(ActiveOverlay.TABS)
                    },
                    onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
                    onMenuAnchorPositioned = { rect -> menuAnchor = rect },
                    modifier = Modifier
                        .align(if (isBarBottom) Alignment.BottomCenter else Alignment.TopCenter)
                        .onSizeChanged { size -> barHeightPx = size.height },
                )
            }
        }

        // Animated iOS 15 context menu (`⋯`)
        PrismMorphMenu(
            visible = state.overlay == ActiveOverlay.PRISM_MENU,
            anchorRect = menuAnchor,
            canGoBack = activeTab.canGoBack,
            canGoForward = activeTab.canGoForward,
            isBookmarked = state.isCurrentBookmarked,
            isDesktopMode = activeTab.isDesktopMode,
            isDarkModeOn = darkeningActive,
            isNewTab = activeTab.isNewTab,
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
            onOpenTabs = {
                val wv = viewModel.webViewPool.getExisting(activeTab.id)
                viewModel.captureThumbnail(activeTab.id, wv)
                viewModel.setOverlay(ActiveOverlay.TABS)
            },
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

        // Smooth vertical glide + fade transition for the Depth Stack Tab Switcher
        AnimatedVisibility(
            visible = state.overlay == ActiveOverlay.TABS,
            enter = fadeIn(tween(220, easing = SereneMotion.EaseOutCubic)) +
                slideInVertically(
                    animationSpec = SereneMotion.TabStackEnterOffsetSpring,
                    initialOffsetY = { (it * 0.14f).toInt() },
                ),
            exit = fadeOut(tween(180, easing = SereneMotion.EaseInCubic)) +
                slideOutVertically(
                    animationSpec = SereneMotion.TabStackExitOffsetSpring,
                    targetOffsetY = { (it * 0.14f).toInt() },
                ),
        ) {
            DepthStackTabSwitcher(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                closedCount = closedTabs.size,
                thumbnailProvider = { id -> viewModel.getThumbnail(id) },
                onSelectTab = { id ->
                    pendingHeroZoom = true
                    viewModel.selectTab(id)
                },
                onCloseTab = { id -> viewModel.closeTab(id) },
                onToggleMute = { id -> viewModel.toggleAudioMute(id) },
                onOpenArchive = { viewModel.setOverlay(ActiveOverlay.ARCHIVE) },
                onTogglePrivate = { viewModel.togglePrivateTab() },
                onNewTab = {
                    pendingIrisBloom = true
                    viewModel.openNewTab()
                },
                onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
            )
        }

        // Authentic iOS 15 navigation push/pop full-screen sheets (slide + fade, no collapsing scale)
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
                when {
                    // Pushing a sheet (NONE -> sheet, or SETTINGS -> FLAGS)
                    initialState == null && targetState != null ||
                        initialState == ActiveOverlay.SETTINGS && targetState == ActiveOverlay.FLAGS -> {
                        val enter = slideInHorizontally(
                            animationSpec = SereneMotion.IosSheetEnterSpring,
                            initialOffsetX = { (it * 0.92f).toInt() },
                        ) + fadeIn(tween(200, easing = SereneMotion.EaseOutCubic))
                        val exit = slideOutHorizontally(
                            animationSpec = SereneMotion.IosSheetExitSpring,
                            targetOffsetX = { -(it * 0.22f).toInt() },
                        ) + fadeOut(tween(200, easing = SereneMotion.EaseOutCubic))
                        enter togetherWith exit
                    }
                    // Popping a sheet back (sheet -> NONE, or FLAGS -> SETTINGS)
                    else -> {
                        val enter = slideInHorizontally(
                            animationSpec = SereneMotion.IosSheetEnterSpring,
                            initialOffsetX = { -(it * 0.22f).toInt() },
                        ) + fadeIn(tween(200, easing = SereneMotion.EaseOutCubic))
                        val exit = slideOutHorizontally(
                            animationSpec = SereneMotion.IosSheetExitSpring,
                            targetOffsetX = { it },
                        ) + fadeOut(tween(200, easing = SereneMotion.EaseInCubic))
                        enter togetherWith exit
                    }
                }
            },
            label = "sheetOverlayTransition",
        ) { overlay ->
            if (overlay == null) return@AnimatedContent
            val backTarget = when (overlay) {
                ActiveOverlay.ARCHIVE -> ActiveOverlay.TABS
                ActiveOverlay.FLAGS -> ActiveOverlay.SETTINGS
                else -> ActiveOverlay.NONE
            }
            val scopeSwipe = rememberCoroutineScope()
            val edgeWidthPx = with(density) { 28.dp.toPx() }
            val screenWidthPx = with(density) {
                LocalConfiguration.current.screenWidthDp.dp.toPx().coerceAtLeast(1f)
            }
            val dragX = remember(overlay) { Animatable(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(overlay, screenWidthPx) {
                        var startedAtEdge = false
                        detectHorizontalDragGestures(
                            onDragStart = { start ->
                                startedAtEdge = start.x <= edgeWidthPx
                            },
                            onDragCancel = {
                                if (startedAtEdge) {
                                    startedAtEdge = false
                                    scopeSwipe.launch {
                                        dragX.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 420f))
                                    }
                                }
                            },
                            onDragEnd = {
                                if (!startedAtEdge) return@detectHorizontalDragGestures
                                startedAtEdge = false
                                val progress = dragX.value / screenWidthPx
                                if (progress > 0.28f) {
                                    scopeSwipe.launch {
                                        dragX.animateTo(screenWidthPx, spring(dampingRatio = 0.92f, stiffness = 480f))
                                        viewModel.setOverlay(backTarget)
                                    }
                                } else {
                                    scopeSwipe.launch {
                                        dragX.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 420f))
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (!startedAtEdge) return@detectHorizontalDragGestures
                                change.consume()
                                val next = (dragX.value + dragAmount).coerceIn(0f, screenWidthPx)
                                scopeSwipe.launch { dragX.snapTo(next) }
                            },
                        )
                    }
                    .graphicsLayer {
                        translationX = dragX.value
                        shadowElevation = if (dragX.value > 1f) 20f * density.density else 0f
                    },
            ) {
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
                        onDelete = { u -> viewModel.removeBookmark(u) },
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
        }

        BrowserDialogsHost(
            permission = state.pendingPermission,
            jsDialog = state.pendingJsDialog,
            sslError = state.pendingSslError,
            onClearPermission = { viewModel.setPermissionPrompt(null) },
            onClearJsDialog = { viewModel.setJsDialog(null) },
            onClearSslError = { viewModel.setSslError(null) },
        )

        val toastLiftBottom = if (activeTab.isNewTab || settings.addressBarPosition == AddressBarPosition.BOTTOM || state.overlay == ActiveOverlay.TABS) {
            72.dp
        } else {
            0.dp
        }
        SereneGlassToastHost(
            toast = state.toast,
            onDismiss = { viewModel.dismissToast() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = toastLiftBottom),
        )
    }
}
