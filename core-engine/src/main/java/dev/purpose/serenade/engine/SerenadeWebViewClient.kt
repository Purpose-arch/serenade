package dev.purpose.serenade.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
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
import java.util.Locale

class SerenadeWebViewClient(
    private val context: Context,
    private val tabId: String,
    private val adblockManager: AdblockManager,
    private val isHttpsOnlyEnabled: () -> Boolean,
    private val isBarAtBottom: () -> Boolean = { false },
    private val isDarkeningEnabled: () -> Boolean = { false },
    private val getUserRulesForHost: (host: String) -> List<String> = { emptyList() },
    private val isSiteRelaxed: (host: String) -> Boolean = { false },
    private val coreScriptsInstalledAtStart: Boolean = false,
    private val onPageStartedCallback: (url: String) -> Unit,
    private val onPageFinishedCallback: (url: String, title: String) -> Unit,
    private val onDominantColorSampled: (hexColor: String) -> Unit,
    private val onHistoryStateChanged: (canBack: Boolean, canForward: Boolean) -> Unit,
    private val onHttpsUpgradeFailed: (httpFallbackUrl: String) -> Unit,
    private val onExternalAppIntent: (label: String, targetSummary: String, intent: Intent, onStay: () -> Unit) -> Unit,
    private val onNoAppForScheme: (scheme: String) -> Unit = {},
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
    private var lastSampledEdgeUrl: String = ""
    private var lastUpgradedHttpUrl: String? = null
    private var lastSslOrigin: String? = null
    private var pendingSampleRunnable: Runnable? = null
    private val allowedInBrowserOnce = mutableSetOf<String>()
    private val cosmeticInstaller = CosmeticScriptInstaller()
    private val httpsUpgradeCache = HttpsUpgradeCache()

    private val combinedCoreJs: String by lazy {
        val shield = EngineBootstrap.loadJsAsset(context, "privacy_shield.js")
        val color = EngineBootstrap.loadJsAsset(context, "dominant_color.js")
        val spa = EngineBootstrap.loadJsAsset(context, "spa_observer.js")
        val blob = EngineBootstrap.loadJsAsset(context, "blob_download_hook.js")
        buildString(shield.length + color.length + spa.length + blob.length + 16) {
            if (shield.isNotBlank()) { append(shield); append('\n') }
            if (color.isNotBlank()) { append(color); append('\n') }
            if (spa.isNotBlank()) { append(spa); append('\n') }
            if (blob.isNotBlank()) { append(blob); append('\n') }
        }
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val uri = request.url ?: return null
        val reqHost = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (request.isForMainFrame && adblockManager.isPhishingDomain(reqHost)) {
            val html = "<html><body style='background:#000;color:#e5e7eb;font-family:sans-serif;padding:48px 24px;'>" +
                "<h2 style='font-weight:500;'>blocked</h2>" +
                "<p style='color:#9ca3af;'>domain found in local phishing list</p></body></html>"
            return WebResourceResponse("text/html", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
        }
        if (!adblockManager.enabled) {
            return null
        }
        // Check GET/HEAD and subresource POST (sendBeacon/trackers); skip main-frame POST forms & other methods.
        val method = request.method?.trim()?.uppercase(Locale.ROOT).orEmpty().ifEmpty { "GET" }
        val isAllowedMethod = method == "GET" || method == "HEAD" || (method == "POST" && !request.isForMainFrame)
        if (!isAllowedMethod) {
            return null
        }

        if (HardenedWebSettings.isChallengeUri(uri) || HardenedWebSettings.isAuthOrChallengeUri(uri)) {
            return null
        }

        val effectiveSourceUrl = if (request.isForMainFrame) {
            uri.toString()
        } else {
            val referer = request.requestHeaders?.entries
                ?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                ?.value
                ?.takeIf { it.isNotBlank() }
            referer ?: currentPageUrl.ifBlank { uri.toString() }
        }
        val pageHost = if (request.isForMainFrame) {
            reqHost
        } else {
            SearchResolver.extractHost(effectiveSourceUrl).orEmpty()
        }
        if (pageHost.isNotEmpty() && isSiteRelaxed(pageHost)) {
            return null
        }

        return adblockManager.intercept(
            request = request,
            sourceUrl = effectiveSourceUrl,
            tabId = tabId,
        )
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url ?: return false
        val url = uri.toString()
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()

        // Handle intent:// cleanly with app selection dialog and fallback URL.
        if (scheme == "intent") {
            return handleIntentScheme(view, url)
        }

        // Handle custom schemes (tg:, tel:, mailto:, geo:, sms:, market:, etc.) via selection dialog.
        if (scheme !in ALLOWED_INTERNAL_SCHEMES) {
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = resolveNonSelfApp(intent)
            if (resolved != null) {
                val (label, targetIntent) = resolved
                val summary = uri.host?.takeIf { it.isNotBlank() } ?: uri.scheme.orEmpty()
                onExternalAppIntent(label, summary, targetIntent) {}
            } else if (scheme.isNotBlank()) {
                onNoAppForScheme(scheme)
            }
            return true
        }

        // HTTPS-Only upgrade for non-LAN HTTP hosts (skip known HTTP-only hosts cached for 6h).
        if (scheme == "http" && isHttpsOnlyEnabled()) {
            val reqHost = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (reqHost.isNotEmpty() && !httpsUpgradeCache.isHttpOnly(reqHost)) {
                val upgraded = SearchResolver.maybeUpgradeHttps(url)
                if (upgraded != url) {
                    lastUpgradedHttpUrl = url
                    view.loadUrl(upgraded)
                    return true
                }
            }
        }

        // Universal http/https app links on user gesture -> offer choice to open in native app or stay.
        if ((scheme == "http" || scheme == "https") && request.isForMainFrame && request.hasGesture()) {
            if (allowedInBrowserOnce.remove(url)) {
                return false
            }
            if (!HardenedWebSettings.isAuthOrChallengeUri(uri)) {
                val nativeMatch = findNativeAppForHttpUri(uri)
                if (nativeMatch != null) {
                    val (label, targetIntent) = nativeMatch
                    val summary = uri.host?.lowercase(Locale.ROOT).orEmpty()
                    onExternalAppIntent(label, summary, targetIntent) {
                        allowedInBrowserOnce.add(url)
                        view.post { view.loadUrl(url) }
                    }
                    return true
                }
            }
        }

        return false
    }

    private fun handleIntentScheme(view: WebView, rawUrl: String): Boolean {
        val intent = runCatching {
            Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
        }.getOrNull() ?: return true
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallback = intent.getStringExtra("browser_fallback_url")
            ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

        val resolved = resolveNonSelfApp(intent)
        if (resolved != null) {
            val (label, targetIntent) = resolved
            val summary = intent.data?.host?.takeIf { it.isNotBlank() }
                ?: fallback?.let { SearchResolver.extractHost(it) }
                ?: intent.`package`.orEmpty()
            onExternalAppIntent(label, summary, targetIntent) {
                if (fallback != null) {
                    allowedInBrowserOnce.add(fallback)
                    view.post { view.loadUrl(fallback) }
                }
            }
            return true
        }
        if (fallback != null) {
            view.loadUrl(fallback)
        }
        return true
    }

    private fun resolveNonSelfApp(intent: Intent): Pair<String, Intent>? {
        val pm = context.packageManager
        val info = runCatching {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull() ?: return null
        val pkg = info.activityInfo?.packageName ?: return null
        if (pkg == context.packageName) return null
        val label = runCatching { info.loadLabel(pm).toString() }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: pkg.substringAfterLast('.')
        return label.lowercase(Locale.ROOT) to Intent(intent).setPackage(pkg)
    }

    private fun findNativeAppForHttpUri(uri: Uri): Pair<String, Intent>? {
        val pm = context.packageManager
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        val candidates = runCatching {
            pm.queryIntentActivities(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return null

        val genericBrowsers = queryGenericBrowserPackages(pm)
        val currentHost = SearchResolver.extractHost(currentPageUrl).orEmpty()
        val targetHost = uri.host?.lowercase(Locale.ROOT).orEmpty()
        // Never prompt when navigating within the same site (e.g. clicking inside an already-open web app).
        if (currentHost.isNotEmpty() && targetHost.isNotEmpty() && currentHost == targetHost) {
            return null
        }

        val nativeMatch = candidates.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@firstOrNull false
            pkg != context.packageName && pkg !in genericBrowsers
        } ?: return null

        val pkg = nativeMatch.activityInfo.packageName
        val label = runCatching { nativeMatch.loadLabel(pm).toString() }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: pkg.substringAfterLast('.')
        val launchIntent = Intent(Intent.ACTION_VIEW, uri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return label.lowercase(Locale.ROOT) to launchIntent
    }

    private fun queryGenericBrowserPackages(pm: PackageManager): Set<String> {
        val now = System.currentTimeMillis()
        val cached = cachedGenericBrowsers
        if (cached != null && now - cachedGenericBrowsersAtMs < GENERIC_BROWSERS_TTL_MS) {
            return cached
        }
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return runCatching {
            pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet()).also {
            if (it.isNotEmpty()) {
                cachedGenericBrowsers = it
                cachedGenericBrowsersAtMs = now
            }
        }
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        currentPageUrl = url
        lastInjectedUrl = ""
        lastCosmeticUrl = ""
        lastSampledEdgeUrl = ""
        lastSslOrigin = null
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
        val startHost = SearchResolver.extractHost(url).orEmpty()
        val startRelaxed = startHost.isNotEmpty() && isSiteRelaxed(startHost)
        if (!hasActiveChallenge && !startRelaxed && isHttpUrl(url)) {
            val userRules = if (startHost.isNotEmpty()) getUserRulesForHost(startHost) else emptyList()
            cosmeticExecutor.execute {
                val resources = adblockManager.getCosmeticResources(url)
                val payload = cosmeticInstaller.buildPayload(resources, userRules)
                if (payload.isNotEmpty()) {
                    view.post {
                        if (currentPageUrl != url || !view.isAttachedToWindow) return@post
                        cosmeticInstaller.installForOrigin(view, url, payload)
                    }
                }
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
            if (lastSampledEdgeUrl != url) {
                sampleEdgeColor(view)
            }
        }
        if (HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            cookieFlushExecutor.execute {
                runCatching { CookieManager.getInstance().flush() }
            }
        }
        onHistoryStateChanged(view.canGoBack(), view.canGoForward())
        if (url != "about:blank") {
            onPageFinishedCallback(url, view.title.orEmpty())
        }
    }

    private fun injectCoreScripts(view: WebView, url: String) {
        if (!isHttpUrl(url)) return
        if (!coreScriptsInstalledAtStart && lastInjectedUrl != url) {
            lastInjectedUrl = url
            if (combinedCoreJs.isNotBlank()) {
                view.evaluateJavascript(combinedCoreJs, null)
            }
        }
        val edge = if (isBarAtBottom()) "bottom" else "top"
        view.evaluateJavascript("(function(){window.__serenadeBarEdge='$edge';})()", null)
        val host = SearchResolver.extractHost(url).orEmpty()
        val relaxed = host.isNotEmpty() && isSiteRelaxed(host)
        val userRules = if (host.isNotEmpty() && !relaxed) getUserRulesForHost(host) else emptyList()
        if (!relaxed && lastCosmeticUrl != url && !HardenedWebSettings.isAuthOrChallengeUrl(url)) {
            lastCosmeticUrl = url
            cosmeticExecutor.execute {
                val resources = adblockManager.getCosmeticResources(url)
                val payload = cosmeticInstaller.buildPayload(resources, userRules)
                if (payload.isNotEmpty()) {
                    view.post {
                        if (currentPageUrl != url || !view.isAttachedToWindow) return@post
                        cosmeticInstaller.installForOrigin(view, url, payload)
                        view.evaluateJavascript(payload, null)
                    }
                }
            }
        }
    }

    fun sampleTopColor(view: WebView) = sampleEdgeColor(view)

    fun sampleEdgeColor(view: WebView) {
        val pageUrl = currentPageUrl
        if (!isHttpUrl(pageUrl)) return
        val edge = if (isBarAtBottom()) "bottom" else "top"
        view.evaluateJavascript(
            "(function(){window.__serenadeBarEdge='$edge';return typeof window.__serenadeSampleEdgeColor==='function'?window.__serenadeSampleEdgeColor('$edge'):'';})()",
        ) { raw ->
            if (currentPageUrl != pageUrl) return@evaluateJavascript
            val cleaned = raw?.trim()?.trim('"')?.lowercase(Locale.ROOT).orEmpty()
            if (cleaned.startsWith("#") && cleaned.length == 7) {
                lastSampledEdgeUrl = pageUrl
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
        val isTlsOrConnectFailure = error.errorCode == ERROR_FAILED_SSL_HANDSHAKE ||
            error.errorCode == ERROR_CONNECT
        if (isTlsOrConnectFailure &&
            fallback != null &&
            failedUrl.startsWith("https://", ignoreCase = true) &&
            SearchResolver.extractHost(fallback) == SearchResolver.extractHost(failedUrl)
        ) {
            SearchResolver.extractHost(failedUrl)?.let { httpsUpgradeCache.markHttpOnly(it) }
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
            SslError.SSL_EXPIRED -> "certificate expired"
            SslError.SSL_IDMISMATCH -> "hostname mismatch"
            SslError.SSL_UNTRUSTED -> "untrusted certificate authority"
            else -> "ssl connection error"
        }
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

    fun onDestroy(view: WebView) {
        pendingSampleRunnable?.let { view.removeCallbacks(it) }
        pendingSampleRunnable = null
        cosmeticInstaller.clear()
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onDestroy(view)
        val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail.didCrash() else true
        Log.e(TAG, "Render process gone for tab=$tabId crashed=$crashed")
        onRenderCrash(tabId)
        return true
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    companion object {
        private const val TAG = "serenade.wvc"
        private const val GENERIC_BROWSERS_TTL_MS = 5L * 60L * 1000L
        private val ALLOWED_INTERNAL_SCHEMES = setOf("http", "https", "about", "data", "blob", "serenade")

        @Volatile
        private var cachedGenericBrowsers: Set<String>? = null

        @Volatile
        private var cachedGenericBrowsersAtMs: Long = 0L

        private val cookieFlushExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "serenade-cookie-flush").apply { isDaemon = true }
        }

        private val cosmeticExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "serenade-cosmetic").apply { isDaemon = true }
        }
    }
}
