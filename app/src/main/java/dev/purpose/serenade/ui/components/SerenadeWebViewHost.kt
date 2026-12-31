package dev.purpose.serenade.ui.components

import android.app.Activity
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.data.prefs.AddressBarPosition
import dev.purpose.serenade.design.theme.LocalSerenePalette
import dev.purpose.serenade.design.theme.SereneMotion
import dev.purpose.serenade.design.theme.SereneMotionMode
import dev.purpose.serenade.design.theme.SereneShapes
import dev.purpose.serenade.design.theme.performSereneSegmentTick
import dev.purpose.serenade.design.theme.rememberMotionMode
import dev.purpose.serenade.design.theme.sereneGlass
import androidx.compose.ui.graphics.toArgb
import dev.purpose.serenade.engine.BrowserTab
import dev.purpose.serenade.engine.EngineBootstrap
import dev.purpose.serenade.engine.HardenedWebSettings
import dev.purpose.serenade.engine.SerenadeWebChromeClient
import dev.purpose.serenade.engine.SerenadeWebViewClient
import dev.purpose.serenade.engine.UserscriptInjector
import dev.purpose.serenade.ui.BrowserViewModel
import org.json.JSONObject

@Composable
fun SerenadeWebViewHost(
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    darkeningActive: Boolean,
    blockThirdPartyCookies: Boolean,
    bfCacheEnabled: Boolean,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
    onHideCustomView: () -> Unit,
    onRequestFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
    isBarDissolved: Boolean = false,
    onScrollDirectionChanged: (scrolledDown: Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val hostView = LocalView.current
    val palette = LocalSerenePalette.current
    val density = LocalDensity.current
    val motionMode = rememberMotionMode()
    val currentBarDissolved by androidx.compose.runtime.rememberUpdatedState(isBarDissolved)
    val currentOnScrollDirectionChanged by androidx.compose.runtime.rememberUpdatedState(onScrollDirectionChanged)
    val effectiveDarkening = activeTab.darkModeOverride ?: darkeningActive
    var pullFraction by remember(activeTab.id) { mutableFloatStateOf(0f) }
    var isPullReloading by remember(activeTab.id) { mutableStateOf(false) }
    LaunchedEffect(isPullReloading) {
        if (isPullReloading) {
            delay(560L)
            isPullReloading = false
        }
    }
    val effectivePull = if (isPullReloading) 0.82f else pullFraction
    val smoothPull by animateFloatAsState(
        targetValue = effectivePull,
        animationSpec = when {
            motionMode == SereneMotionMode.OFF -> androidx.compose.animation.core.snap()
            pullFraction > 0.01f && !isPullReloading -> SereneMotion.TouchSpring
            else -> SereneMotion.SettleSpring
        },
        label = "pullToReload",
    )
    val spinAngle = if (isPullReloading && motionMode == SereneMotionMode.FULL) {
        val inf = rememberInfiniteTransition(label = "pullSpin")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(640, easing = LinearEasing), RepeatMode.Restart),
            label = "pullSpinDeg",
        ).value
    } else 0f

    Box(modifier = Modifier.fillMaxSize()) {
        key(activeTab.id, activeTab.crashCount) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { _ ->
                    val wv = viewModel.webViewPool.getOrCreate(
                        tabId = activeTab.id,
                        isPrivate = activeTab.isPrivate,
                        initialContext = activity ?: context,
                    ) { webView ->
                        HardenedWebSettings.apply(
                            webView = webView,
                            darkeningEnabled = effectiveDarkening,
                            blockThirdPartyCookies = blockThirdPartyCookies || activeTab.isPrivate,
                            desktopMode = activeTab.isDesktopMode,
                            bfCacheEnabled = bfCacheEnabled,
                        )
                        if (activeTab.isPrivate) {
                            HardenedWebSettings.applyPrivateHardening(webView)
                        }
                        val coreScriptsInstalledAtStart = installCoreDocumentStartScripts(context, webView)
                        UserscriptInjector.installDocumentStartPolyfill(
                            context = context,
                            webView = webView,
                            hasEnabledScripts = viewModel.userscripts.value.any { it.enabled },
                        )
                        val handlePageMessage: (JSONObject) -> Unit = { obj ->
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
                                "ptr_state" -> {
                                    PullToReloadContainer.setPageAllowsPull(
                                        webView = webView,
                                        allowed = obj.optBoolean("allowed", true),
                                    )
                                }
                                "media_state" -> {
                                    val playing = obj.optBoolean("playing", false)
                                    webView.post {
                                        viewModel.onAudioPlayingChanged(activeTab.id, playing)
                                    }
                                }
                                "pip_state" -> {
                                    val act = activity
                                    if (act != null) {
                                        val w = obj.optInt("width", 16)
                                        val h = obj.optInt("height", 9)
                                        val playing = obj.optBoolean("playing", true)
                                        val rate = obj.optDouble("rate", 1.0).toFloat()
                                        webView.post {
                                            dev.purpose.serenade.media.pip.PipController.updateFromJs(
                                                activity = act,
                                                width = w,
                                                height = h,
                                                isPlaying = playing,
                                                rate = rate,
                                            )
                                        }
                                    }
                                }
                                "element_rule_add" -> {
                                    val host = obj.optString("host", "").lowercase().trim()
                                    val selector = obj.optString("selector", "").trim()
                                    if (host.isNotEmpty() && selector.isNotEmpty()) {
                                        webView.post {
                                            viewModel.addElementRule(host, selector)
                                        }
                                    }
                                }
                                "element_rule_remove" -> {
                                    val host = obj.optString("host", "").lowercase().trim()
                                    val selector = obj.optString("selector", "").trim()
                                    if (host.isNotEmpty() && selector.isNotEmpty()) {
                                        webView.post {
                                            viewModel.removeElementRule(host, selector)
                                        }
                                    }
                                }
                            }
                        }
                        val contentBridgeInstalled = dev.purpose.serenade.engine.ContentBridge { type, obj, _, isMainFrame, _ ->
                            if (type == "blob_download") {
                                if (!isMainFrame) return@ContentBridge
                                val name = obj.optString("name", "download.bin")
                                val mime = obj.optString("mime", "application/octet-stream")
                                val dataUrl = obj.optString("dataUrl", "")
                                if (dataUrl.isNotBlank()) viewModel.saveBlobDownload(name, mime, dataUrl)
                            } else {
                                handlePageMessage(obj)
                            }
                        }.install(webView)
                        if (!contentBridgeInstalled) {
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
                                        runCatching { handlePageMessage(JSONObject(payload)) }
                                    }
                                },
                                "SerenadePageBridge",
                            )
                        }
                        webView.addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun shouldBlockWebSocket(wsUrl: String, pageUrl: String): Boolean {
                                    if (HardenedWebSettings.isAuthOrChallengeUrl(pageUrl)) return false
                                    val host = dev.purpose.serenade.data.search.SearchResolver.extractHost(pageUrl).orEmpty()
                                    if (host.isNotEmpty() && viewModel.sitePolicy.isTemporarilyRelaxed(host)) return false
                                    return viewModel.adblockManager.shouldBlockWebSocket(wsUrl, pageUrl)
                                }
                            },
                            "SerenadeShieldBridge",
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
                                viewModel.uiState.value.tabs
                                    .firstOrNull { it.id == activeTab.id }
                                    ?.darkModeOverride
                                    ?: false
                            },
                            getUserRulesForHost = { host -> viewModel.getElementRulesForHostSync(host) },
                            isSiteRelaxed = { host -> viewModel.sitePolicy.isTemporarilyRelaxed(host) },
                            coreScriptsInstalledAtStart = coreScriptsInstalledAtStart,
                            onPageStartedCallback = { u ->
                                viewModel.onPageStarted(activeTab.id, u)
                                UserscriptInjector.injectMatching(
                                    context,
                                    webView,
                                    u,
                                    viewModel.userscripts.value,
                                    runAtFilter = "document-start",
                                )
                            },
                            onPageFinishedCallback = { u, t ->
                                viewModel.onPageFinished(activeTab.id, u, t)
                                UserscriptInjector.injectMatching(
                                    context,
                                    webView,
                                    u,
                                    viewModel.userscripts.value,
                                    runAtFilter = "document-end",
                                )
                                UserscriptInjector.injectMatching(
                                    context,
                                    webView,
                                    u,
                                    viewModel.userscripts.value,
                                    runAtFilter = "document-idle",
                                )
                            },
                            onDominantColorSampled = { c -> viewModel.onDominantColor(activeTab.id, c) },
                            onHistoryStateChanged = { b, f -> viewModel.onHistoryState(activeTab.id, b, f) },
                            onHttpsUpgradeFailed = { httpUrl ->
                                viewModel.showToast(
                                    message = "site has no https",
                                    actionLabel = "open http?",
                                    onAction = { viewModel.webViewPool.getExisting(activeTab.id)?.loadUrl(httpUrl) },
                                )
                            },
                            onExternalAppIntent = { label, targetSummary, intent, onStay ->
                                viewModel.offerExternalApp(label, targetSummary, intent, onStay)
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

                    val d = density.density
                    val topBarInsetPx = with(density) {
                        (dev.purpose.serenade.design.theme.SereneTokens.AddressCapsuleHeight + 12.dp).roundToPx()
                    }
                    val topShowZonePx = (12f * d).toInt()
                    val collapseMinScrollPx = topBarInsetPx + topShowZonePx + (12f * d).toInt()
                    val collapseDeltaPx = (36f * d).toInt()
                    val expandDeltaPx = (48f * d).toInt()
                    var lastScrollY = wv.scrollY
                    var accumDy = 0
                    var lastToggleMs = 0L
                    wv.setOnScrollChangeListener { _, _, scrollY, _, _ ->
                        val dy = scrollY - lastScrollY
                        lastScrollY = scrollY
                        val now = android.os.SystemClock.uptimeMillis()
                        val barHidden = currentBarDissolved
                        // Ignore layout-resize/clamp scroll events during the bar morph animation.
                        if (now - lastToggleMs < 450L) {
                            accumDy = 0
                            return@setOnScrollChangeListener
                        }
                        if (scrollY <= topShowZonePx) {
                            accumDy = 0
                            if (barHidden) {
                                lastToggleMs = now
                                currentOnScrollDirectionChanged(false)
                            }
                            return@setOnScrollChangeListener
                        }
                        if ((dy > 0 && accumDy < 0) || (dy < 0 && accumDy > 0)) {
                            accumDy = 0
                        }
                        // Ignore small downward-to-bottom overscroll rebound / resize clamp ticks.
                        if (barHidden && dy < 0 && !wv.canScrollVertically(1) && accumDy == 0) {
                            return@setOnScrollChangeListener
                        }
                        accumDy += dy
                        val nextHidden = when {
                            !barHidden && accumDy > collapseDeltaPx && scrollY > collapseMinScrollPx -> true
                            barHidden && accumDy < -expandDeltaPx -> false
                            else -> barHidden
                        }
                        if (nextHidden != barHidden) {
                            accumDy = 0
                            lastToggleMs = now
                            // Compensate WebView scrollY by the exact discrete topBarInset delta so
                            // visible page content stays anchored instead of jumping/flickering ±56dp.
                            if (viewModel.settings.value.addressBarPosition == AddressBarPosition.TOP) {
                                val scrollDelta = if (nextHidden) -topBarInsetPx else topBarInsetPx
                                wv.scrollBy(0, scrollDelta)
                                lastScrollY = wv.scrollY
                            }
                            currentOnScrollDirectionChanged(nextHidden)
                        }
                    }

                    // Long-press on any image -> Share, Copy, Download sheet
                    wv.setOnLongClickListener { view ->
                        val wvInstance = view as? WebView ?: return@setOnLongClickListener false
                        val hit = wvInstance.hitTestResult
                        val imageUrl = when (hit.type) {
                            WebView.HitTestResult.IMAGE_TYPE,
                            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
                            -> hit.extra
                            else -> null
                        }
                        if (!imageUrl.isNullOrBlank()) {
                            hostView.performSereneSegmentTick()
                            viewModel.openImageContextMenu(imageUrl)
                            true
                        } else {
                            false
                        }
                    }

                    if (activity != null) {
                        viewModel.webViewPool.attachToActivity(activeTab.id, activity)
                    }
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.setBackgroundColor(palette.background.toArgb())
                    wv.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    PullToReloadContainer(
                        context = activity ?: context,
                        webView = wv,
                        onPullFractionChanged = { f -> pullFraction = f },
                        onTriggerReload = {
                            hostView.performSereneSegmentTick()
                            isPullReloading = true
                            wv.reload()
                        },
                        onThresholdCrossed = {
                            hostView.performSereneSegmentTick()
                        },
                    ).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        addView(wv)
                    }
                },
                onRelease = {
                    pullFraction = 0f
                    viewModel.webViewPool.detachFromActivity(
                        tabId = activeTab.id,
                        keepAliveForMedia = activeTab.isAudioPlaying,
                    )
                },
            )
        }

        // Liquid Glass floating pull-to-reload indicator (zero recomposition outside graphicsLayer)
        if (smoothPull > 0.01f) {
            val dropPx = with(density) { 68.dp.toPx() }
            val ready = smoothPull >= PullToReloadContainer.TRIGGER_THRESHOLD_FRACTION || isPullReloading
            val indicatorColor = if (ready) palette.accent else palette.textPrimary
            val orbScale = if (ready && !isPullReloading) 1.09f else 1f
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .graphicsLayer {
                        val p = smoothPull.coerceIn(0f, 1.05f)
                        translationY = (p * dropPx) - (18f * density.density)
                        val s = ((0.68f + 0.32f * p) * orbScale).coerceIn(0.68f, 1.14f)
                        scaleX = s
                        scaleY = s
                        alpha = (p * 1.75f).coerceIn(0f, 1f)
                    }
                    .size(42.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = SereneShapes.Capsule,
                        ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.25f),
                        spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.25f),
                    )
                    .sereneGlass(
                        shape = SereneShapes.Capsule,
                        fillColor = palette.surfaceElevated.copy(alpha = 0.94f),
                        rimTop = palette.rimTop,
                        rimBottom = palette.rimBottom,
                        rimWidth = 0.7.dp,
                        specularTopAlpha = 0.12f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val sweep = if (isPullReloading) 265f else (smoothPull.coerceIn(0f, 1f) * 300f).coerceAtLeast(28f)
                    val startAngle = if (isPullReloading) (-90f + spinAngle) else (-90f + smoothPull * 220f)
                    drawArc(
                        color = indicatorColor,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = if (ready) 2.5.dp.toPx() else 2.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

private fun installCoreDocumentStartScripts(
    context: android.content.Context,
    webView: android.webkit.WebView,
): Boolean {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
    val shield = EngineBootstrap.loadJsAsset(context, "privacy_shield.js")
    val color = EngineBootstrap.loadJsAsset(context, "dominant_color.js")
    val spa = EngineBootstrap.loadJsAsset(context, "spa_observer.js")
    val blob = EngineBootstrap.loadJsAsset(context, "blob_download_hook.js")
    val pip = EngineBootstrap.loadJsAsset(context, "pip_hook.js")
    val fsGuard = EngineBootstrap.loadJsAsset(context, "fullscreen_popup_guard.js")
    val unpicker = EngineBootstrap.loadJsAsset(context, "unpicker.js")
    val findScan = EngineBootstrap.loadJsAsset(context, "find_scan.js")
    val bgPlayback = EngineBootstrap.loadJsAsset(context, "background_playback.js")
    val floatingAnchor = EngineBootstrap.loadJsAsset(context, "floating_anchor.js")
    val topClearance = EngineBootstrap.loadJsAsset(context, "top_bar_clearance.js")
    val combined = buildString(
        shield.length + color.length + spa.length + blob.length + pip.length +
            fsGuard.length + unpicker.length + findScan.length +
            bgPlayback.length + floatingAnchor.length + topClearance.length + 96,
    ) {
        if (shield.isNotBlank()) { append(shield); append('\n') }
        if (color.isNotBlank()) { append(color); append('\n') }
        if (spa.isNotBlank()) { append(spa); append('\n') }
        if (blob.isNotBlank()) { append(blob); append('\n') }
        if (pip.isNotBlank()) { append(pip); append('\n') }
        if (fsGuard.isNotBlank()) { append(fsGuard); append('\n') }
        if (unpicker.isNotBlank()) { append(unpicker); append('\n') }
        if (findScan.isNotBlank()) { append(findScan); append('\n') }
        if (bgPlayback.isNotBlank()) { append(bgPlayback); append('\n') }
        if (floatingAnchor.isNotBlank()) { append(floatingAnchor); append('\n') }
        if (topClearance.isNotBlank()) { append(topClearance); append('\n') }
    }
    if (combined.isBlank()) return false
    return runCatching {
        WebViewCompat.addDocumentStartJavaScript(webView, combined, setOf("*"))
    }.isSuccess
}
