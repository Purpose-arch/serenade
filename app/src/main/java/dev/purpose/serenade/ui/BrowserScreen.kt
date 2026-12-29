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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import dev.purpose.serenade.BuildConfig
import dev.purpose.serenade.adblock.FilterUpdateWorker
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.components.SereneGlassToastHost
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneTokens
import dev.purpose.serenade.design.theme.rememberPrefersReducedMotion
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
import dev.purpose.serenade.ui.components.SheetNavigationHost
import kotlinx.coroutines.CoroutineStart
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
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reducedMotion = rememberPrefersReducedMotion()
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.toPx().coerceAtLeast(1f)
    }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    val tabSlideOffsetX = remember { Animatable(0f) }
    val heroZoomProgress = remember { Animatable(1f) }
    val sheetParallaxProgress = remember { Animatable(0f) }
    val archiveParallaxProgress = remember { Animatable(0f) }
    val barDragX = remember { Animatable(0f) }
    val barDragY = remember { Animatable(0f) }
    val spaceTabs = state.visibleTabs
    val tabCount = spaceTabs.size
    var outgoingTab by remember { mutableStateOf<dev.purpose.serenade.engine.BrowserTab?>(null) }
    var outgoingDelta by remember { mutableStateOf(0) }
    val spaceTransition = remember { Animatable(if (state.isPrivateMode) 1f else 0f) }
    LaunchedEffect(state.isPrivateMode, reducedMotion) {
        val target = if (state.isPrivateMode) 1f else 0f
        if (reducedMotion) {
            spaceTransition.snapTo(target)
        } else {
            spaceTransition.animateTo(target, SereneMotion.SpaceTransitionSpring)
        }
    }
    val spaceBg by animateColorAsState(
        targetValue = if (state.isPrivateMode) Color(0xFF0D0D14) else palette.background,
        animationSpec = tween(260, easing = SereneMotion.EaseOutCubic),
        label = "spaceBg",
    )
    val onBarDragPreview: (Float, Float) -> Unit = { dxFrac, dyFrac ->
        if (!reducedMotion) {
            val effectiveDx = if (tabCount > 1) dxFrac.coerceIn(-1f, 1f) else (dxFrac * 0.14f).coerceIn(-0.14f, 0.14f)
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                barDragX.snapTo(effectiveDx)
                barDragY.snapTo(dyFrac.coerceIn(0f, 1.15f))
            }
        }
    }
    val onBarDragRelease: (Boolean) -> Unit = { committed ->
        if (reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragX.snapTo(0f); barDragY.snapTo(0f) }
        } else if (committed) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragY.snapTo(0f) }
            if (tabCount <= 1) scope.launch { barDragX.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 280f)) }
        } else {
            scope.launch { barDragX.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 280f)) }
            scope.launch { barDragY.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 280f)) }
        }
    }
    val verticalPeekPx = with(density) { 24.dp.toPx() }
    val activeTab = state.activeTab
    val activeIdx = spaceTabs.indexOfFirst { it.id == activeTab.id }.coerceAtLeast(0)
    val prevTab = if (tabCount > 1) spaceTabs[(activeIdx - 1 + tabCount) % tabCount] else null
    val nextTab = if (tabCount > 1) spaceTabs[(activeIdx + 1) % tabCount] else null
    // Site dark mode automatically follows the app theme (Graphite = dark, Glass = light).
    val darkeningActive = palette.isDark

    val isMainSheetOpen = when (state.overlay) {
        ActiveOverlay.BOOKMARKS,
        ActiveOverlay.HISTORY,
        ActiveOverlay.DOWNLOADS,
        ActiveOverlay.SETTINGS,
        ActiveOverlay.FLAGS,
        -> true
        else -> false
    }
    val isArchiveOpen = state.overlay == ActiveOverlay.ARCHIVE

    // Drive underlying iOS parallax push/pop continuously in sync with sheet state
    LaunchedEffect(isMainSheetOpen, reducedMotion) {
        val target = if (isMainSheetOpen) 1f else 0f
        if (reducedMotion) {
            sheetParallaxProgress.snapTo(target)
        } else {
            sheetParallaxProgress.animateTo(
                targetValue = target,
                animationSpec = if (isMainSheetOpen) {
                    SereneMotion.IosSheetParallaxPushSpring
                } else {
                    SereneMotion.IosSheetParallaxPopSpring
                },
            )
        }
    }
    LaunchedEffect(isArchiveOpen, reducedMotion) {
        val target = if (isArchiveOpen) 1f else 0f
        if (reducedMotion) {
            archiveParallaxProgress.snapTo(target)
        } else {
            archiveParallaxProgress.animateTo(
                targetValue = target,
                animationSpec = if (isArchiveOpen) {
                    SereneMotion.IosSheetParallaxPushSpring
                } else {
                    SereneMotion.IosSheetParallaxPopSpring
                },
            )
        }
    }

    // Seamless drag-to-settle helpers for tab switches (zero teleport, zero alpha flash)
    val triggerCycleTab: (Int) -> Unit = { delta ->
        if (!reducedMotion && spaceTabs.size > 1) {
            outgoingTab = activeTab
            outgoingDelta = delta
            val startFrac = (delta.toFloat() + barDragX.value).coerceIn(-1f, 1f)
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                barDragX.snapTo(0f)
                barDragY.snapTo(0f)
                tabSlideOffsetX.snapTo(startFrac)
                tabSlideOffsetX.animateTo(
                    targetValue = 0f,
                    animationSpec = SereneMotion.TabSwitchSpring,
                )
                outgoingTab = null
                outgoingDelta = 0
            }
        } else {
            outgoingTab = null
            outgoingDelta = 0
            scope.launch(start = CoroutineStart.UNDISPATCHED) { barDragY.snapTo(0f) }
            scope.launch { barDragX.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 280f)) }
        }
        viewModel.cycleTab(delta)
    }
    val triggerSelectTab: (String) -> Unit = { id ->
        if (!reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                tabSlideOffsetX.snapTo(0f)
                heroZoomProgress.snapTo(0f)
                heroZoomProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = SereneMotion.HeroZoomEnterSpring,
                )
            }
        }
        viewModel.selectTab(id)
    }
    val triggerNewTab: () -> Unit = {
        if (!reducedMotion) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                tabSlideOffsetX.snapTo(0f)
                heroZoomProgress.snapTo(0f)
                heroZoomProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = SereneMotion.HeroZoomEnterSpring,
                )
            }
        }
        viewModel.openNewTab()
    }

    // Ensure horizontal drag/slide offsets can never stay stuck when any overlay opens
    LaunchedEffect(state.overlay) {
        if (state.overlay != ActiveOverlay.NONE) {
            barDragX.snapTo(0f); barDragY.snapTo(0f); tabSlideOffsetX.snapTo(0f)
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
        val wvcChallenge = (wv.webViewClient as? SerenadeWebViewClient)?.hasActiveChallenge == true
        val isChallenge = wvcChallenge || HardenedWebSettings.isAuthOrChallengeUrl(wv.url)
        HardenedWebSettings.applyDarkening(
            webView = wv,
            enabled = if (isChallenge) false else darkeningActive,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(spaceBg),
    ) {
        // Underlying browser layer: receives iOS parallax push-back + subtle dim when a sheet is pushed
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val sp = sheetParallaxProgress.value
                    translationX = -sp * screenWidthPx * 0.28f
                }
                .drawWithContent {
                    drawContent()
                    val sp = sheetParallaxProgress.value
                    if (sp > 0.005f) {
                        drawRect(color = Color.Black.copy(alpha = (sp * 0.26f).coerceIn(0f, 0.26f)))
                    }
                },
        ) {
            val isBarBottom = settings.addressBarPosition == AddressBarPosition.BOTTOM
            val addressBarContent: @Composable () -> Unit = {
                AdaptiveAddressBar(
                    domain = activeTab.displayDomain,
                    isSecure = activeTab.isSecure,
                    isLoading = activeTab.isLoading,
                    sampledColorHex = if (activeTab.isNewTab) "" else activeTab.dominantColorHex,
                    darkeningActive = darkeningActive,
                    position = settings.addressBarPosition,
                    isNewTab = activeTab.isNewTab,
                    isPrivate = activeTab.isPrivate,
                    onBarClick = { viewModel.setOverlay(ActiveOverlay.OMNIBOX) },
                    onBarLongClick = {
                        if (!activeTab.isNewTab) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("url", activeTab.url))
                            viewModel.showToast("скопировано")
                        }
                    },
                    onSwipeTab = triggerCycleTab,
                    onSwipeToTabs = {
                        val wv = viewModel.webViewPool.getExisting(activeTab.id)
                        viewModel.captureThumbnail(activeTab.id, wv)
                        viewModel.setOverlay(ActiveOverlay.TABS)
                    },
                    onMenuClick = { viewModel.setOverlay(ActiveOverlay.PRISM_MENU) },
                    onMenuAnchorPositioned = { rect -> menuAnchor = rect },
                    onDragPreview = onBarDragPreview,
                    onDragRelease = onBarDragRelease,
                )
            }

            // True Column shell: mathematically zero extra gap above or below the bar in TOP or BOTTOM mode.
            Column(modifier = Modifier.fillMaxSize()) {
                if (!isBarBottom) addressBarContent()

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(if (isBarBottom) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                        .clipToBounds(),
                ) {
                    val dragXNow = barDragX.value
                    val slideXNow = tabSlideOffsetX.value
                    val previewTab = when {
                        outgoingTab != null && abs(slideXNow) > 0.001f -> outgoingTab
                        dragXNow < -0.005f -> nextTab
                        dragXNow > 0.005f -> prevTab
                        else -> null
                    }
                    if (previewTab != null && !reducedMotion) {
                        val previewThumb = remember(previewTab.id, previewTab.url) { viewModel.getThumbnail(previewTab.id) }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (outgoingTab != null && abs(slideXNow) > 0.001f) {
                                        val dir = if (outgoingDelta >= 0) -1f else 1f
                                        translationX = (slideXNow + dir) * screenWidthPx + (if (outgoingDelta >= 0) 2f else -2f)
                                    } else {
                                        val side = if (dragXNow < 0f) 1f else -1f
                                        translationX = (side + dragXNow) * screenWidthPx + (if (dragXNow < 0f) -2f else 2f)
                                    }
                                }
                                .background(if (previewTab.isPrivate) Color(0xFF0D0D14) else palette.background),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (previewThumb != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = previewThumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                androidx.compose.material3.Text(
                                    text = if (previewTab.isNewTab) "new tab" else previewTab.displayDomain.lowercase(),
                                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                    color = palette.textSecondary.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val slideX = tabSlideOffsetX.value
                                val hz = heroZoomProgress.value
                                val dx = barDragX.value
                                val dy = barDragY.value
                                val pullDir = if (isBarBottom) -1f else 1f
                                translationX = (slideX + dx) * screenWidthPx
                                translationY = (1f - hz) * 24f * density.density + pullDir * dy * verticalPeekPx
                                val s = 0.90f + 0.10f * hz
                                scaleX = s
                                scaleY = s
                                alpha = (0.86f + 0.14f * hz).coerceIn(0f, 1f)
                            },
                    ) {
                        if (activeTab.isNewTab) {
                        NewTabScreen(
                            isPrivate = activeTab.isPrivate,
                            favorites = bookmarks,
                            onOpenFavorite = { url -> viewModel.navigateActive(url) },
                            onRemoveFavorite = { url -> viewModel.removeBookmark(url, showFeedback = true) },
                        )
                    } else if (activeTab.isCrashed) {
                        CrashRecoveryOverlay(
                            onReload = { viewModel.navigateActive(activeTab.url) },
                        )
                    } else key(activeTab.id, activeTab.crashCount) {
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
                                        blockThirdPartyCookies = settings.blockThirdPartyCookies || activeTab.isPrivate,
                                        desktopMode = activeTab.isDesktopMode,
                                        bfCacheEnabled = settings.bfCacheEnabled,
                                    )
                                    if (activeTab.isPrivate) {
                                        HardenedWebSettings.applyPrivateHardening(webView)
                                    }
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
                                                if (payload.length > 65_536) return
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
                                        isDarkeningEnabled = {
                                            viewModel.settings.value.isDarkTheme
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
                                                onAction = { viewModel.webViewPool.getExisting(activeTab.id)?.loadUrl(httpUrl) },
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
                                            viewModel.onTitleChanged(activeTab.id, t)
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
                }

                if (isBarBottom) addressBarContent()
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

        // Smooth scale + vertical glide transition for the Depth Stack Tab Switcher
        AnimatedVisibility(
            visible = state.overlay == ActiveOverlay.TABS || state.overlay == ActiveOverlay.ARCHIVE,
            enter = if (reducedMotion) {
                fadeIn(tween(100))
            } else {
                fadeIn(tween(220, easing = SereneMotion.EaseOutCubic)) +
                    scaleIn(initialScale = 0.94f, animationSpec = SereneMotion.TabStackEnterSpring) +
                    slideInVertically(
                        animationSpec = SereneMotion.TabStackEnterOffsetSpring,
                        initialOffsetY = { (it * 0.08f).toInt() },
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(tween(80))
            } else {
                fadeOut(tween(180, easing = SereneMotion.EaseInCubic)) +
                    scaleOut(targetScale = 1.04f, animationSpec = SereneMotion.TabStackExitSpring)
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val ap = archiveParallaxProgress.value
                        translationX = -ap * screenWidthPx * 0.28f
                    }
                    .drawWithContent {
                        drawContent()
                        val ap = archiveParallaxProgress.value
                        if (ap > 0.005f) {
                            drawRect(color = Color.Black.copy(alpha = (ap * 0.26f).coerceIn(0f, 0.26f)))
                        }
                    },
            ) {
                DepthStackTabSwitcher(
                    tabs = spaceTabs,
                    activeTabId = state.activeTabId,
                    closedCount = closedTabs.size,
                    thumbnailProvider = { id -> viewModel.getThumbnail(id) },
                    onSelectTab = triggerSelectTab,
                    onCloseTab = { id -> viewModel.closeTab(id) },
                    onToggleMute = { id -> viewModel.toggleAudioMute(id) },
                    onOpenArchive = { viewModel.setOverlay(ActiveOverlay.ARCHIVE) },
                    isPrivateMode = state.isPrivateMode,
                    onTogglePrivate = { viewModel.togglePrivateTab() },
                    onCloseAllPrivate = { viewModel.closeAllPrivateTabs() },
                    onNewTab = triggerNewTab,
                    onDismiss = { viewModel.setOverlay(ActiveOverlay.NONE) },
                )
            }
        }

        // Authentic iOS navigation push/pop full-screen sheets (full 100% slide + edge shadow + parallax)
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
        SheetNavigationHost(
            sheetOverlay = sheetOverlay,
            screenWidthPx = screenWidthPx,
            reducedMotion = reducedMotion,
            sheetParallax = sheetParallaxProgress,
            archiveParallax = archiveParallaxProgress,
            onNavigateBack = { target -> viewModel.setOverlay(target) },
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
                    onOpen = { item ->
                        viewModel.openDownload(item.localUri, item.mimeType, item.fileName)
                    },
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
                    onCheckUpdates = { viewModel.checkForUpdates(BuildConfig.GITHUB_REPO_SLUG, BuildConfig.VERSION_NAME) },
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

        val toastLiftBottom = if (activeTab.isNewTab || settings.addressBarPosition == AddressBarPosition.BOTTOM || state.overlay == ActiveOverlay.TABS) 72.dp else 0.dp
        SereneGlassToastHost(
            toast = state.toast,
            onDismiss = { viewModel.dismissToast() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = toastLiftBottom),
        )
    }
}
