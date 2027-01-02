package dev.purpose.serenade.ui.components

import android.app.Activity
import android.content.MutableContextWrapper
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
import java.util.Locale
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
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val hostView = LocalView.current
    val palette = LocalSerenePalette.current
    val density = LocalDensity.current
    val motionMode = rememberMotionMode()
    val effectiveDarkening = activeTab.darkModeOverride ?: darkeningActive
    var pullFraction by remember(activeTab.id) { mutableFloatStateOf(0f) }
    var isPullReloading by remember(activeTab.id) { mutableStateOf(false) }
    LaunchedEffect(activeTab.isLoading) {
        if (!activeTab.isLoading && isPullReloading) {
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
                            enabledScripts = viewModel.userscripts.value,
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
                                    val color = obj.optString("color", "").lowercase(Locale.ROOT)
                                    if (color.startsWith("#") && color.length == 7) {
                                        webView.post {
                                            viewModel.onDominantColor(activeTab.id, color)
                                        }
                                    }
                                }

                                "media_state" -> {
                                    val playing = obj.optBoolean("playing", false)
                                    webView.post {
                                        viewModel.onAudioPlayingChanged(activeTab.id, playing)
                                    }
                                }
                                "pip_state" -> {
                                    val w = obj.optInt("width", 16)
                                    val h = obj.optInt("height", 9)
                                    val playing = obj.optBoolean("playing", true)
                                    val rate = obj.optDouble("rate", 1.0).toFloat()
                                    webView.post {
                                        val act = (webView.context as? MutableContextWrapper)?.baseContext as? Activity
                                            ?: webView.context as? Activity
                                        if (act != null && !act.isDestroyed && !act.isFinishing) {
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
                                    val host = obj.optString("host", "").lowercase(Locale.ROOT).trim()
                                    val selector = obj.optString("selector", "").trim()
                                    if (host.isNotEmpty() && selector.isNotEmpty()) {
                                        webView.post {
                                            viewModel.addElementRule(host, selector)
                                        }
                                    }
                                }
                                "element_rule_remove" -> {
                                    val host = obj.optString("host", "").lowercase(Locale.ROOT).trim()
                                    val selector = obj.optString("selector", "").trim()
                                    if (host.isNotEmpty() && selector.isNotEmpty()) {
                                        webView.post {
                                            viewModel.removeElementRule(host, selector)
                                        }
                                    }
                                }
                            }
                        }
                        val pendingBlobTransfers = PendingBlobTransfers()
                        val contentBridgeInstalled = dev.purpose.serenade.engine.ContentBridge { type, obj, _, isMainFrame, _ ->
                            when (type) {
                                "blob_download" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    val name = obj.optString("name", "download.bin")
                                    val mime = obj.optString("mime", "application/octet-stream")
                                    val dataUrl = obj.optString("dataUrl", "")
                                    if (dataUrl.isNotBlank()) viewModel.saveBlobDownload(name, mime, dataUrl)
                                }
                                "blob_download_start" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    pendingBlobTransfers.start(
                                        id = obj.optString("transferId", ""),
                                        name = obj.optString("name", "download.bin"),
                                        mime = obj.optString("mime", "application/octet-stream"),
                                        prefix = obj.optString("prefix", ""),
                                        totalChunks = obj.optInt("totalChunks", 0),
                                    )
                                }
                                "blob_download_chunk" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    pendingBlobTransfers.addChunk(
                                        id = obj.optString("transferId", ""),
                                        index = obj.optInt("index", -1),
                                        chunk = obj.optString("chunk", ""),
                                    )
                                }
                                "blob_download_end" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    val assembled = pendingBlobTransfers.finish(obj.optString("transferId", ""))
                                    if (assembled != null) {
                                        viewModel.saveBlobDownload(assembled.first, assembled.second, assembled.third)
                                    }
                                }
                                "gm_set_value" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    val scriptId = obj.optLong("scriptId", 0L)
                                    val key = obj.optString("key", "")
                                    val value = obj.optString("value", "")
                                    if (key.isNotEmpty() && key.length <= 256 && value.length <= 16_384) {
                                        viewModel.saveGmValue(scriptId, key, value)
                                    }
                                }
                                "gm_delete_value" -> {
                                    if (!isMainFrame) return@ContentBridge
                                    val scriptId = obj.optLong("scriptId", 0L)
                                    val key = obj.optString("key", "")
                                    if (key.isNotEmpty() && key.length <= 256) {
                                        viewModel.deleteGmValue(scriptId, key)
                                    }
                                }
                                else -> handlePageMessage(obj)
                            }
                        }.install(webView)
                        if (!contentBridgeInstalled) {
                            webView.addJavascriptInterface(
                                object {
                                    private var lastCallMs = 0L
                                    @JavascriptInterface
                                    fun postMessage(payload: String) {
                                        if (payload.length > 65_536 || payload.toByteArray(Charsets.UTF_8).size > 65_536) return
                                        val now = System.currentTimeMillis()
                                        synchronized(this) {
                                            if (now - lastCallMs < 150L) return
                                            lastCallMs = now
                                        }
                                        runCatching {
                                            val obj = JSONObject(payload)
                                            val name = obj.optString("name", "download.bin")
                                            val mime = obj.optString("mime", "application/octet-stream")
                                            val dataUrl = obj.optString("dataUrl", "")
                                            if (dataUrl.startsWith("data:", ignoreCase = true)) {
                                                viewModel.saveBlobDownload(name, mime, dataUrl)
                                            }
                                        }
                                    }
                                },
                                "SerenadeBlobBridge",
                            )
                            webView.addJavascriptInterface(
                                object {
                                    private var windowStartMs = 0L
                                    private var windowCount = 0
                                    @JavascriptInterface
                                    fun postMessage(payload: String) {
                                        if (payload.length > 65_536 || payload.toByteArray(Charsets.UTF_8).size > 65_536) return
                                        val now = System.currentTimeMillis()
                                        synchronized(this) {
                                            if (now - windowStartMs >= 1_000L) {
                                                windowStartMs = now
                                                windowCount = 1
                                            } else if (++windowCount > 40) {
                                                return
                                            }
                                        }
                                        runCatching { handlePageMessage(JSONObject(payload)) }
                                    }
                                },
                                "SerenadePageBridge",
                            )
                        }
                        webView.addJavascriptInterface(
                            object {
                                private var windowStartMs = 0L
                                private var windowCount = 0
                                @JavascriptInterface
                                fun shouldBlockWebSocket(wsUrl: String, pageUrl: String): Boolean {
                                    if (wsUrl.length > 2_048 || pageUrl.length > 2_048) return false
                                    val now = System.currentTimeMillis()
                                    synchronized(this) {
                                        if (now - windowStartMs >= 1_000L) {
                                            windowStartMs = now
                                            windowCount = 1
                                        } else if (++windowCount > 60) {
                                            return false
                                        }
                                    }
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
                                    message = context.getString(dev.purpose.serenade.R.string.site_no_https),
                                    actionLabel = context.getString(dev.purpose.serenade.R.string.open_http_question),
                                    onAction = { viewModel.webViewPool.getExisting(activeTab.id)?.loadUrl(httpUrl) },
                                )
                            },
                            onExternalAppIntent = { label, targetSummary, intent, onStay ->
                                viewModel.offerExternalApp(label, targetSummary, intent, tabId = activeTab.id, onStay = onStay)
                            },
                            onNoAppForScheme = { scheme ->
                                viewModel.showToast(context.getString(dev.purpose.serenade.R.string.no_app_for_scheme, scheme))
                            },
                            onSslErrorPrompt = { err -> viewModel.setSslError(err, tabId = activeTab.id) },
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
                            onPermissionPrompt = { p -> viewModel.setPermissionPrompt(p, tabId = activeTab.id) },
                            onJsDialog = { d -> viewModel.setJsDialog(d, tabId = activeTab.id) },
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
                onRelease = { releasedContainer ->
                    pullFraction = 0f
                    // Guard against a stale onRelease pausing a pooled WebView that was already
                    // re-attached to a newer container in the same frame.
                    if (releasedContainer.childCount > 0) {
                        viewModel.webViewPool.detachFromActivity(
                            tabId = activeTab.id,
                            keepAliveForMedia = activeTab.isAudioPlaying,
                        )
                    }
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
    val combined = buildString(shield.length + color.length + spa.length + blob.length + 16) {
        if (shield.isNotBlank()) { append(shield); append('\n') }
        if (color.isNotBlank()) { append(color); append('\n') }
        if (spa.isNotBlank()) { append(spa); append('\n') }
        if (blob.isNotBlank()) { append(blob); append('\n') }
    }
    if (combined.isBlank()) return false
    return runCatching {
        WebViewCompat.addDocumentStartJavaScript(webView, combined, setOf("*"))
    }.isSuccess
}

private class PendingBlobTransfers {
    private data class Transfer(
        val name: String,
        val mime: String,
        val prefix: String,
        val totalChunks: Int,
        val startedAtMs: Long,
        val chunks: MutableMap<Int, String> = java.util.TreeMap(),
        var totalChars: Int = 0,
    )

    private val map = java.util.concurrent.ConcurrentHashMap<String, Transfer>()
    private val maxTransfers = 4
    private val maxChunks = 1_600
    private val maxTotalChars = 68 * 1024 * 1024
    private val ttlMs = 60_000L

    fun prune(now: Long) {
        map.entries.removeIf { now - it.value.startedAtMs > ttlMs }
    }

    fun start(id: String, name: String, mime: String, prefix: String, totalChunks: Int) {
        if (id.isBlank() || totalChunks !in 1..maxChunks || !prefix.startsWith("data:", ignoreCase = true)) return
        val now = System.currentTimeMillis()
        prune(now)
        if (map.size >= maxTransfers) return
        map[id] = Transfer(name, mime, prefix, totalChunks, now)
    }

    fun addChunk(id: String, index: Int, chunk: String) {
        val t = map[id] ?: return
        if (index !in 0 until t.totalChunks || chunk.isEmpty()) return
        synchronized(t) {
            if (t.totalChars + chunk.length > maxTotalChars) {
                map.remove(id)
                return
            }
            if (t.chunks.put(index, chunk) == null) {
                t.totalChars += chunk.length
            }
        }
    }

    fun finish(id: String): Triple<String, String, String>? {
        val t = map.remove(id) ?: return null
        synchronized(t) {
            if (t.chunks.size != t.totalChunks) return null
            val sb = StringBuilder(t.prefix.length + t.totalChars)
            sb.append(t.prefix)
            for (i in 0 until t.totalChunks) {
                sb.append(t.chunks[i] ?: return null)
            }
            return Triple(t.name, t.mime, sb.toString())
        }
    }
}
