package dev.purpose.serenade.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.util.Log
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.purpose.serenade.adblock.AdblockManager
import dev.purpose.serenade.data.search.SearchResolver
import java.io.ByteArrayInputStream

class SerenadeWebViewClient(
    private val context: Context,
    private val tabId: String,
    private val adblockManager: AdblockManager,
    private val isHttpsOnlyEnabled: () -> Boolean,
    private val isBarAtBottom: () -> Boolean = { false },
    private val isDarkeningEnabled: () -> Boolean = { false },
    private val coreScriptsInstalledAtStart: Boolean = false,
    private val onPageStartedCallback: (url: String) -> Unit,
    private val onPageFinishedCallback: (url: String, title: String) -> Unit,
    private val onDominantColorSampled: (hexColor: String) -> Unit,
    private val onHistoryStateChanged: (canBack: Boolean, canForward: Boolean) -> Unit,
    private val onHttpsUpgradeFailed: (httpFallbackUrl: String) -> Unit,
    private val onExternalAppIntent: (label: String, intent: Intent) -> Unit,
    private val onOAuthDetected: (oauthUrl: String) -> Unit,
    private val onSslErrorPrompt: (PendingSslError) -> Unit,
    private val onRenderCrash: (tabId: String) -> Unit,
) : WebViewClient() {

    @Volatile
    var hasActiveChallenge: Boolean = false
        private set

    @Volatile
    private var currentPageUrl: String = ""
    private var lastInjectedUrl: String = ""
    private var lastCosmeticUrl: String = ""
    private var lastUpgradedHttpUrl: String? = null
    private var lastSslOrigin: String? = null
    private var pendingSampleRunnable: Runnable? = null
    private val cosmeticInstaller = CosmeticScriptInstaller()

    private val combinedCoreJs: String by lazy {
        val shield = EngineBootstrap.loadJsAsset(context, "privacy_shield.js")
        val color = EngineBootstrap.loadJsAsset(context, "dominant_color.js")
        val spa = EngineBootstrap.loadJsAsset(context, "spa_observer.js")
        val blob = EngineBootstrap.loadJsAsset(context, "blob_download_hook.js")
        buildString(shield.length + color.length + spa.length + blob.length + 24) {
            if (shield.isNotBlank()) {
                append(shield)
                append('\n')
            }
            if (color.isNotBlank()) {
                append(color)
                append('\n')
            }
            if (spa.isNotBlank()) {
                append(spa)
                append('\n')
            }
            if (blob.isNotBlank()) {
                append(blob)
                append('\n')
            }
        }
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val uri = request.url ?: return null
        val reqHost = uri.host?.lowercase().orEmpty()
        if (request.isForMainFrame && adblockManager.isPhishingDomain(reqHost)) {
            val html = "<html><body style='background:#000;color:#e5e7eb;font-family:sans-serif;padding:48px 24px;'>" +
                "<h2 style='font-weight:500;'>заблокировано</h2>" +
                "<p style='color:#9ca3af;'>домен найден в локальном списке фишинга</p></body></html>"
            return WebResourceResponse("text/html", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
        }
        // Never intercept non-GET requests (chat/API POST, PUT, PATCH, DELETE, OPTIONS).
        val method = request.method
        if (!method.isNullOrEmpty() && !method.equals("GET", ignoreCase = true) && !method.equals("HEAD", ignoreCase = true)) {
            return null
        }

        // Fast-path reuse of parsed Uri (avoids Uri.parse overhead on every page resource).
        if (HardenedWebSettings.isChallengeUri(uri) || HardenedWebSettings.isAuthOrChallengeUri(uri)) {
            return null
        }

        // Pre-warm cosmetic CSS & scriptlets on WebView's IO thread before the document commits
        // so onPageStarted / onPageCommitVisible have a warm cache hit with zero UI-thread stall.
        if (request.isForMainFrame) {
            val mainUrl = uri.toString()
            if (mainUrl.startsWith("https://", ignoreCase = true) || mainUrl.startsWith("http://", ignoreCase = true)) {
                adblockManager.getCosmeticResources(mainUrl)
            }
        }

        return adblockManager.intercept(request, sourceUrl = currentPageUrl.ifBlank { uri.toString() })
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url ?: return false
        val url = uri.toString()
        val scheme = uri.scheme?.lowercase().orEmpty()

        // Handle intent:// cleanly with fallback URL
        if (scheme == "intent") {
            return handleIntentScheme(view, url)
        }

        // External schemes (tg:, tel:, mailto:, geo:) -> gentle glass pill
        if (scheme !in ALLOWED_INTERNAL_SCHEMES) {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val appLabel = uri.scheme ?: "app"
            if (runCatching { intent.resolveActivity(context.packageManager) }.getOrNull() != null) {
                onExternalAppIntent(appLabel, intent)
            }
            return true
        }

        // HTTPS-Only upgrade for non-LAN HTTP hosts
        if (scheme == "http" && isHttpsOnlyEnabled()) {
            val upgraded = SearchResolver.maybeUpgradeHttps(url)
            if (upgraded != url) {
                lastUpgradedHttpUrl = url
                view.loadUrl(upgraded)
                return true
            }
        }
        return false
    }

    private fun handleIntentScheme(view: WebView, rawUrl: String): Boolean {
        val intent = runCatching {
            Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
        }.getOrNull() ?: return true
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val resolved = runCatching { intent.resolveActivity(context.packageManager) }.getOrNull()
        if (resolved != null) {
            val label = intent.`package`?.substringAfterLast('.') ?: "приложении"
            onExternalAppIntent(label, intent)
            return true
        }
        val fallback = intent.getStringExtra("browser_fallback_url")
        if (!fallback.isNullOrBlank() && (fallback.startsWith("https://", ignoreCase = true) || fallback.startsWith("http://", ignoreCase = true))) {
            view.loadUrl(fallback)
        }
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        currentPageUrl = url
        lastInjectedUrl = ""
        lastCosmeticUrl = ""
        lastSslOrigin = null
        // Clear stale HTTPS-upgrade fallback if navigating to a different host.
        val pendingFallback = lastUpgradedHttpUrl
        if (pendingFallback != null && SearchResolver.extractHost(pendingFallback) != SearchResolver.extractHost(url)) {
            lastUpgradedHttpUrl = null
        }
        pendingSampleRunnable?.let { view.removeCallbacks(it) }
        pendingSampleRunnable = null

        hasActiveChallenge = HardenedWebSettings.isAuthOrChallengeUrl(url)
        HardenedWebSettings.applyDarkening(
            webView = view,
            enabled = isDarkeningEnabled(),
        )
        // Register per-origin document-start cosmetic script early using the cache
        // pre-warmed in shouldInterceptRequest(main_frame). Do not evaluateJavascript
        // here because `onPageStarted` can still execute against the previous document;
        // `onPageCommitVisible` guarantees injection onto the newly committed DOM.
        if (!hasActiveChallenge && isHttpUrl(url)) {
            val resources = adblockManager.getCosmeticResources(url)
            val payload = cosmeticInstaller.buildPayload(resources)
            if (payload.isNotEmpty()) {
                cosmeticInstaller.installForOrigin(view, url, payload)
            }
        }
        onPageStartedCallback(url)
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        currentPageUrl = url
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
    }

    override fun onPageCommitVisible(view: WebView, url: String) {
        currentPageUrl = url
        injectCoreScripts(view, url)
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
        pendingSampleRunnable?.let { view.removeCallbacks(it) }
        val r = Runnable {
            pendingSampleRunnable = null
            if (view.isAttachedToWindow) sampleEdgeColor(view)
        }
        pendingSampleRunnable = r
        view.postDelayed(r, 120L)
    }

    override fun onPageFinished(view: WebView, url: String) {
        currentPageUrl = url
        if (url != "about:blank") {
            injectCoreScripts(view, url)
            sampleEdgeColor(view)
        }
        if (HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            runCatching { CookieManager.getInstance().flush() }
        }
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
        if (url != "about:blank") {
            onPageFinishedCallback(url, view.title.orEmpty())
        }
    }

    private fun injectCoreScripts(view: WebView, url: String) {
        if (!isHttpUrl(url)) return
        // When DOCUMENT_START_SCRIPT already registered the core scripts on this WebView,
        // skip redundant per-navigation evaluateJavascript IPC.
        if (!coreScriptsInstalledAtStart && lastInjectedUrl != url) {
            lastInjectedUrl = url
            if (combinedCoreJs.isNotBlank()) {
                view.evaluateJavascript(combinedCoreJs, null)
            }
        }

        // Single cosmetic resources lookup (cached by AdblockManager, skipped if already applied for URL).
        if (lastCosmeticUrl != url && !HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            lastCosmeticUrl = url
            val resources = adblockManager.getCosmeticResources(url)
            val payload = cosmeticInstaller.buildPayload(resources)
            if (payload.isNotEmpty()) {
                cosmeticInstaller.installForOrigin(view, url, payload)
                view.evaluateJavascript(payload, null)
            }
        }
    }

    fun sampleTopColor(view: WebView) = sampleEdgeColor(view)

    fun sampleEdgeColor(view: WebView) {
        if (!isHttpUrl(currentPageUrl)) return
        val edge = if (isBarAtBottom()) "bottom" else "top"
        view.evaluateJavascript(
            "(function(){window.__serenadeBarEdge='$edge';return typeof window.__serenadeSampleEdgeColor==='function'?window.__serenadeSampleEdgeColor('$edge'):'';})()",
        ) { raw ->
            val cleaned = raw?.trim()?.trim('"')?.lowercase().orEmpty()
            if (cleaned.startsWith("#") && cleaned.length == 7) {
                onDominantColorSampled(cleaned)
            }
        }
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        Log.w(
            TAG,
            "WebError main=${request.isForMainFrame} code=${error.errorCode} desc=${error.description} url=${request.url}",
        )
        if (!request.isForMainFrame) return
        val failedUrl = request.url?.toString().orEmpty()
        val fallback = lastUpgradedHttpUrl
        if (fallback != null && failedUrl.startsWith("https://", ignoreCase = true) &&
            SearchResolver.extractHost(fallback) == SearchResolver.extractHost(failedUrl)
        ) {
            lastUpgradedHttpUrl = null
            onHttpsUpgradeFailed(fallback)
        }
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
    ) {
        val status = errorResponse.statusCode
        if (status >= 400) {
            Log.w(
                TAG,
                "HttpError main=${request.isForMainFrame} status=$status url=${request.url}",
            )
        }
    }

    override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError,
    ) {
        val origin = error.url ?: view.url.orEmpty()
        // Never spam interactive SSL modals for broken third-party subresources (trackers/favicons).
        val errorHost = SearchResolver.extractHost(origin).orEmpty()
        val pageHost = SearchResolver.extractHost(currentPageUrl.ifBlank { view.url.orEmpty() }).orEmpty()
        if (errorHost.isNotEmpty() && pageHost.isNotEmpty() && errorHost != pageHost) {
            handler.cancel()
            return
        }
        if (origin.isNotBlank() && origin == lastSslOrigin) {
            handler.cancel()
            return
        }
        lastSslOrigin = origin
        val reason = when (error.primaryError) {
            SslError.SSL_EXPIRED -> "сертификат истёк"
            SslError.SSL_IDMISMATCH -> "несовпадение имени хоста"
            SslError.SSL_UNTRUSTED -> "недоверенный центр сертификации"
            else -> "ошибка ssl-соединения"
        }
        // NEVER silently call handler.proceed()!
        onSslErrorPrompt(
            PendingSslError(
                origin = origin,
                reason = reason,
                onBack = {
                    lastSslOrigin = null
                    runCatching {
                        handler.cancel()
                        if (view.isAttachedToWindow && view.canGoBack()) view.goBack()
                    }
                },
                onProceedOnce = {
                    lastSslOrigin = null
                    runCatching { handler.proceed() }
                },
            ),
        )
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        pendingSampleRunnable?.let { view.removeCallbacks(it) }
        pendingSampleRunnable = null
        cosmeticInstaller.clear()
        val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail.didCrash() else true
        Log.e(TAG, "Render process gone for tab=$tabId crashed=$crashed")
        onRenderCrash(tabId)
        return true
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    companion object {
        private const val TAG = "serenade.wvc"
        private val ALLOWED_INTERNAL_SCHEMES = setOf("http", "https", "about", "data", "blob", "serenade")
    }
}
