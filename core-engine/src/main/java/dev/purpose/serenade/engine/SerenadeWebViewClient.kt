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
    private var currentPageUrl: String = ""
    private var lastUpgradedHttpUrl: String? = null
    private var lastSslOrigin: String? = null
    private val dominantColorJs by lazy { EngineBootstrap.loadJsAsset(context, "dominant_color.js") }
    private val spaObserverJs by lazy { EngineBootstrap.loadJsAsset(context, "spa_observer.js") }
    private val blobHookJs by lazy { EngineBootstrap.loadJsAsset(context, "blob_download_hook.js") }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val reqUrl = request.url?.toString().orEmpty()
        val reqHost = request.url?.host?.lowercase().orEmpty()
        if (request.isForMainFrame && adblockManager.isPhishingDomain(reqHost)) {
            val html = "<html><body style='background:#000;color:#e5e7eb;font-family:sans-serif;padding:48px 24px;'>" +
                "<h2 style='font-weight:500;'>заблокировано</h2>" +
                "<p style='color:#9ca3af;'>домен найден в локальном списке фишинга</p></body></html>"
            return WebResourceResponse("text/html", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(html.toByteArray()))
        }
        // Never intercept non-GET requests (chat/API POST, PUT, PATCH, DELETE, OPTIONS).
        val method = request.method?.uppercase().orEmpty()
        if (method.isNotEmpty() && method != "GET" && method != "HEAD") {
            return null
        }

        // Never let adblock or forced darkening break Cloudflare Turnstile, hCaptcha, reCAPTCHA or OAuth.
        if (HardenedWebSettings.isAuthOrChallengeUrl(reqUrl) || HardenedWebSettings.isAuthOrChallengeHost(reqHost)) {
            if (request.isForMainFrame || HardenedWebSettings.isChallengeHost(reqHost)) {
                view.post { HardenedWebSettings.applyDarkening(view, false) }
            }
            return null
        }
        return adblockManager.intercept(request, sourceUrl = currentPageUrl.ifBlank { reqUrl })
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
        if (scheme !in setOf("http", "https", "about", "data", "blob", "serenade")) {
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
        if (!fallback.isNullOrBlank()) {
            view.loadUrl(fallback)
        }
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        currentPageUrl = url
        lastSslOrigin = null
        if (HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            HardenedWebSettings.applyDarkening(view, false)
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
        view.postDelayed({ sampleTopColor(view) }, 120L)
    }

    override fun onPageFinished(view: WebView, url: String) {
        currentPageUrl = url
        injectCoreScripts(view, url)
        sampleTopColor(view)
        if (HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            runCatching { CookieManager.getInstance().flush() }
        }
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
        onPageFinishedCallback(url, view.title.orEmpty())
    }

    private fun injectCoreScripts(view: WebView, url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        if (dominantColorJs.isNotBlank()) view.evaluateJavascript(dominantColorJs, null)
        if (spaObserverJs.isNotBlank()) view.evaluateJavascript(spaObserverJs, null)
        if (blobHookJs.isNotBlank()) view.evaluateJavascript(blobHookJs, null)

        // Single cosmetic resources lookup (avoid double Rust bridge call)
        if (!HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            val resources = adblockManager.getCosmeticResources(url)
            if (resources.hideSelectors.isNotEmpty()) {
                val css = resources.hideSelectors.joinToString(",") + "{display:none!important;}"
                val quotedCss = JSONObject.quote(css)
                view.evaluateJavascript(
                    "(function(){var s=document.getElementById('__serenade_cosmetic');if(!s){s=document.createElement('style');s.id='__serenade_cosmetic';(document.head||document.documentElement).appendChild(s);}s.textContent=$quotedCss;})();",
                    null,
                )
            }
            if (resources.injectedScript.isNotBlank()) {
                view.evaluateJavascript(resources.injectedScript, null)
            }
        }
    }

    fun sampleTopColor(view: WebView) = sampleEdgeColor(view)

    fun sampleEdgeColor(view: WebView) {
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
        if (fallback != null && failedUrl.startsWith("https://")) {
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
        if (request.isForMainFrame && status == 403) {
            view.post { HardenedWebSettings.applyDarkening(view, false) }
        }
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
                    handler.cancel()
                    if (view.canGoBack()) view.goBack()
                },
                onProceedOnce = {
                    lastSslOrigin = null
                    handler.proceed()
                },
            ),
        )
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail.didCrash() else true
        Log.e(TAG, "Render process gone for tab=$tabId crashed=$crashed")
        onRenderCrash(tabId)
        return true
    }

    companion object {
        private const val TAG = "serenade.wvc"
    }
}
