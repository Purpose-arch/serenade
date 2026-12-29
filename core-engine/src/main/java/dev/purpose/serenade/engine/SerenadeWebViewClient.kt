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
import org.json.JSONObject

class SerenadeWebViewClient(
    private val context: Context,
    private val tabId: String,
    private val adblockManager: AdblockManager,
    private val isHttpsOnlyEnabled: () -> Boolean,
    private val isBarAtBottom: () -> Boolean = { false },
    private val isDarkeningEnabled: () -> Boolean = { false },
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

    private val combinedCoreJs: String by lazy {
        val color = EngineBootstrap.loadJsAsset(context, "dominant_color.js")
        val spa = EngineBootstrap.loadJsAsset(context, "spa_observer.js")
        val blob = EngineBootstrap.loadJsAsset(context, "blob_download_hook.js")
        buildString(color.length + spa.length + blob.length + 16) {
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

        // Disable algorithmic darkening when any interactive challenge/captcha iframe or script loads
        // on the current page (Chromium AutoDark corrupts cross-origin Turnstile/captcha widgets).
        if (HardenedWebSettings.isChallengeUri(uri)) {
            if (!hasActiveChallenge) {
                hasActiveChallenge = true
                if (isDarkeningEnabled()) {
                    view.post { HardenedWebSettings.applyDarkening(view, false) }
                }
            }
            return null
        }
        // Fast-path reuse of parsed Uri (avoids Uri.parse overhead on every page resource).
        if (HardenedWebSettings.isAuthOrChallengeUri(uri)) {
            return null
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
            enabled = if (hasActiveChallenge) false else isDarkeningEnabled(),
        )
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
        injectCoreScripts(view, url, isCommitVisible = true)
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
            injectCoreScripts(view, url, isCommitVisible = false)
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

    private fun injectCoreScripts(view: WebView, url: String, isCommitVisible: Boolean) {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
        // Single combined IPC call avoids 3x round-trip overhead per page load.
        if (lastInjectedUrl != url) {
            lastInjectedUrl = url
            if (combinedCoreJs.isNotBlank()) {
                view.evaluateJavascript(combinedCoreJs, null)
            }
        } else if (!isCommitVisible) {
            // On onPageFinished, only re-kick the lightweight viewport sync guard if SPA mounted late.
            view.evaluateJavascript("if(window.__serenadeScheduleViewportSync)window.__serenadeScheduleViewportSync();", null)
        }

        // Single cosmetic resources lookup (cached by AdblockManager, skipped if already applied for URL).
        if (lastCosmeticUrl != url && !HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            lastCosmeticUrl = url
            val resources = adblockManager.getCosmeticResources(url)
            if (resources.hideSelectors.isNotEmpty() || resources.injectedScript.isNotBlank()) {
                val sb = StringBuilder()
                if (resources.hideSelectors.isNotEmpty()) {
                    val css = resources.hideSelectors
                        .asSequence()
                        .filter { it.isNotBlank() && !it.contains('{') && !it.contains('}') }
                        .joinToString(",")
                    if (css.isNotEmpty()) {
                        val quotedCss = JSONObject.quote("$css{display:none!important;}")
                        sb.append("(function(){var s=document.getElementById('__serenade_cosmetic');if(!s){s=document.createElement('style');s.id='__serenade_cosmetic';(document.head||document.documentElement).appendChild(s);}s.textContent=")
                        sb.append(quotedCss)
                        sb.append(";})();\n")
                    }
                }
                if (resources.injectedScript.isNotBlank()) {
                    sb.append(resources.injectedScript)
                }
                if (sb.isNotEmpty()) {
                    view.evaluateJavascript(sb.toString(), null)
                }
            }
        }
    }

    fun sampleTopColor(view: WebView) = sampleEdgeColor(view)

    fun sampleEdgeColor(view: WebView) {
        if (!currentPageUrl.startsWith("http://", ignoreCase = true) &&
            !currentPageUrl.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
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
        val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail.didCrash() else true
        Log.e(TAG, "Render process gone for tab=$tabId crashed=$crashed")
        onRenderCrash(tabId)
        return true
    }

    companion object {
        private const val TAG = "serenade.wvc"
        private val ALLOWED_INTERNAL_SCHEMES = setOf("http", "https", "about", "data", "blob", "serenade")
    }
}
