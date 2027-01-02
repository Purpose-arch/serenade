package dev.purpose.serenade.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.CustomHeader
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.Locale

/**
 * Hardened, production-grade WebView configuration combining:
 * - Fulguris: profile-level X-Requested-With suppression, autofill/focus defaults,
 *   setNeedInitialFocus(false), explicit opt-in darkening strategy.
 * - Lightning-Browser: clean LAYER_TYPE_NONE rendering and mobile viewport defaults.
 * - Serenade: strict file/content/mixed-content hardening and local phishing replacement.
 */
object HardenedWebSettings {
    private const val HEADER_REQUESTED_WITH = "X-Requested-With"
    private const val HEADER_SEC_GPC = "Sec-GPC"
    private const val HEADER_DNT = "DNT"

    @Volatile
    private var cachedMobileUserAgent: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun apply(
        webView: WebView,
        darkeningEnabled: Boolean,
        blockThirdPartyCookies: Boolean,
        desktopMode: Boolean,
        bfCacheEnabled: Boolean,
        allowAutoplay: Boolean = false,
    ) {
        // View-level defaults aligned with Fulguris & Lightning-Browser
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.isSaveEnabled = true
        webView.isScrollbarFadingEnabled = true
        webView.setNetworkAvailable(true)
        webView.setLayerType(View.LAYER_TYPE_NONE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            webView.defaultFocusHighlightEnabled = false
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        @Suppress("DEPRECATION")
        settings.databaseEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = !allowAutoplay
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setNeedInitialFocus(false)
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = desktopMode
        settings.loadWithOverviewMode = desktopMode
        settings.textZoom = 100
        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settings.offscreenPreRaster = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = true
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
        }

        applyProfileHeaders(webView)
        applyDarkening(webView, darkeningEnabled)
        applyBfCache(webView, bfCacheEnabled)
        applyDesktopMode(webView, desktopMode)
        applyCookiePolicy(webView, blockThirdPartyCookies)
    }

    /**
     * Suppresses the `X-Requested-With: <packageName>` header and sends standard
     * privacy signals (`Sec-GPC: 1`, `DNT: 1`) at the WebView profile level.
     * Mirrors Fulguris's profile-level CustomHeader approach so loadUrl(url, headers) is never
     * needed and browser history stays clean.
     */
    fun applyProfileHeaders(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.CUSTOM_REQUEST_HEADERS) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        ) {
            runCatching {
                val profile = WebViewCompat.getProfile(webView)
                profile.addCustomHeader(CustomHeader(HEADER_REQUESTED_WITH, "", setOf("*")))
                profile.addCustomHeader(CustomHeader(HEADER_SEC_GPC, "1", setOf("*")))
                profile.addCustomHeader(CustomHeader(HEADER_DNT, "1", setOf("*")))
            }
        }
    }

    /**
     * Extra privacy hardening for incognito tabs:
     * no disk cache, no saved form data, no geolocation, and forced third-party cookie blocking.
     */
    @Suppress("DEPRECATION")
    fun applyPrivateHardening(webView: WebView) {
        val settings = webView.settings
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.saveFormData = false
        settings.savePassword = false
        settings.setGeolocationEnabled(false)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)
    }

    @Suppress("DEPRECATION")
    fun applyDarkening(webView: WebView, enabled: Boolean) {
        val settings = webView.settings
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            webView.isForceDarkAllowed = false
        }
        // On Android 13+, prefer ALGORITHMIC_DARKENING alone to avoid FORCE_DARK conflicts on dark sites with light iframes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
        ) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, enabled)
            return
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
            WebSettingsCompat.setForceDarkStrategy(
                settings,
                WebSettingsCompat.DARK_STRATEGY_WEB_THEME_DARKENING_ONLY,
            )
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(
                settings,
                if (enabled) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF,
            )
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, enabled)
        }
    }

    fun applyBfCache(webView: WebView, enabled: Boolean) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
            WebSettingsCompat.setBackForwardCacheEnabled(webView.settings, enabled)
        }
    }

    fun applyCookiePolicy(webView: WebView, blockThirdPartyCookies: Boolean) {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, !blockThirdPartyCookies)
        }
    }

    private fun resolveMobileUserAgent(context: Context): String {
        cachedMobileUserAgent?.let { return it }
        val defaultUa = WebSettings.getDefaultUserAgent(context.applicationContext)
        return defaultUa
            .replace("; wv)", ")")
            .replace("; wv;", ";")
            .replace(" wv ", " ")
            .replace(VERSION_UA_REGEX, "")
            .also { cachedMobileUserAgent = it }
    }

    fun applyDesktopMode(webView: WebView, desktopMode: Boolean) {
        val settings = webView.settings
        if (desktopMode) {
            settings.userAgentString = DESKTOP_USER_AGENT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
        } else {
            settings.userAgentString = resolveMobileUserAgent(webView.context)
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
        }
    }

    /**
     * Matches interactive captcha / bot-challenge hosts and endpoints so adblock never
     * interferes with Turnstile, reCAPTCHA, hCaptcha, or Arkose/FunCaptcha.
     */
    fun isChallengeUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isNotEmpty() && CHALLENGE_SUFFIXES.any { host == it || host.endsWith(".$it") }) {
            return true
        }
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        if (path.isEmpty()) return false
        if ((host == "google.com" || host.endsWith(".google.com")) && path.startsWith("/recaptcha")) {
            return true
        }
        return path.contains("cdn-cgi/challenge-platform") || path.contains("turnstile")
    }

    /**
     * Fast-path overload that reuses an already-parsed [Uri] (zero `Uri.parse` allocation
     * on hot `shouldInterceptRequest` calls).
     */
    fun isAuthOrChallengeUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (isAuthOrChallengeHostLower(host)) return true
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        if (path.isEmpty()) return false
        if ((host == "google.com" || host.endsWith(".google.com")) &&
            (path.startsWith("/recaptcha") || path.startsWith("/o/oauth2") || path.startsWith("/signin"))
        ) {
            return true
        }
        return path.contains("cdn-cgi/challenge-platform") || path.contains("turnstile")
    }

    fun isAuthOrChallengeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.contains("google", ignoreCase = true) &&
            !url.contains("cloudflare", ignoreCase = true) &&
            !url.contains("captcha", ignoreCase = true) &&
            !url.contains("turnstile", ignoreCase = true) &&
            !url.contains("cdn-cgi/challenge-platform", ignoreCase = true) &&
            !url.contains("arkoselabs", ignoreCase = true) &&
            !url.contains("appleid.apple.com", ignoreCase = true) &&
            !url.contains("gstatic.com", ignoreCase = true) &&
            !url.contains("googleusercontent.com", ignoreCase = true)
        ) {
            return false
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return isAuthOrChallengeUri(uri)
    }

    fun isChallengeHost(host: String): Boolean {
        if (host.isBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        return CHALLENGE_SUFFIXES.any { suffix ->
            lower == suffix || lower.endsWith(".$suffix")
        }
    }

    fun isAuthOrChallengeHost(host: String): Boolean {
        if (host.isBlank()) return false
        return isAuthOrChallengeHostLower(host.lowercase(Locale.ROOT))
    }

    private fun isAuthOrChallengeHostLower(lower: String): Boolean {
        if (lower.isEmpty()) return false
        if (CHALLENGE_SUFFIXES.any { lower == it || lower.endsWith(".$it") }) return true
        if (lower.startsWith("accounts.google.") && GOOGLE_ACCOUNTS_REGEX.matches(lower)) return true
        return AUTH_SUFFIXES.any { suffix ->
            lower == suffix || lower.endsWith(".$suffix")
        }
    }

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val VERSION_UA_REGEX = Regex("\\sVersion/\\d+\\.\\d+")
    private val GOOGLE_ACCOUNTS_REGEX = Regex("^accounts\\.google\\.[a-z.]+$")

    private val CHALLENGE_SUFFIXES = arrayOf(
        "challenges.cloudflare.com",
        "turnstile.cloudflare.com",
        "recaptcha.net",
        "hcaptcha.com",
        "arkoselabs.com",
        "funcaptcha.com",
    )

    private val AUTH_SUFFIXES = arrayOf(
        "accounts.google.com",
        "apis.google.com",
        "oauth2.googleapis.com",
        "consent.google.com",
        "myaccount.google.com",
        "lh3.googleusercontent.com",
        "gstatic.com",
        "appleid.apple.com",
    )
}
