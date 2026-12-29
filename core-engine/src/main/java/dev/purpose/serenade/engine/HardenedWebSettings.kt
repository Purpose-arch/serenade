package dev.purpose.serenade.engine

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Security-hardened WebSettings baseline per SERENADE_MASTER_SPEC Section 11.1.
 * Disables file/content access, mixed content, OEM Force Dark corruption, and
 * Google Safe Browsing (replaced by local phishing list in `core-adblock`).
 */
object HardenedWebSettings {
    @SuppressLint("SetJavaScriptEnabled")
    fun apply(
        webView: WebView,
        darkeningEnabled: Boolean,
        blockThirdPartyCookies: Boolean,
        desktopMode: Boolean,
        bfCacheEnabled: Boolean,
    ) {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.mediaPlaybackRequiresUserGesture = false
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.textZoom = 100
        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        settings.cacheMode = WebSettings.LOAD_DEFAULT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = false
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(settings, false)
        }

        applyDarkening(webView, darkeningEnabled)
        applyBfCache(webView, bfCacheEnabled)
        applyDesktopMode(webView, desktopMode)
        applyCookiePolicy(webView, blockThirdPartyCookies)
    }

    @Suppress("DEPRECATION")
    fun applyDarkening(webView: WebView, enabled: Boolean) {
        val settings = webView.settings
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            webView.isForceDarkAllowed = false
        }
        // On Android 13+, prefer ALGORITHMIC_DARKENING alone to avoid FORCE_DARK conflicts on dark sites with light iframes (e.g. Turnstile).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
        ) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, enabled)
            return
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

    fun applyDesktopMode(webView: WebView, desktopMode: Boolean) {
        val settings = webView.settings
        if (desktopMode) {
            settings.userAgentString = DESKTOP_USER_AGENT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
        } else {
            val defaultUa = WebSettings.getDefaultUserAgent(webView.context)
            settings.userAgentString = defaultUa
                .replace("; wv)", ")")
                .replace("; wv;", ";")
                .replace(" wv ", " ")
                .replace(Regex("\\sVersion/\\d+\\.\\d+"), "")
        }
    }

    fun isAuthOrChallengeUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        if (isAuthOrChallengeHost(host)) return true
        val path = uri.path?.lowercase().orEmpty()
        if ((host == "google.com" || host.endsWith(".google.com")) &&
            (path.startsWith("/recaptcha") || path.startsWith("/o/oauth2") || path.startsWith("/signin"))
        ) {
            return true
        }
        if (path.contains("cdn-cgi/challenge-platform") || path.contains("turnstile")) {
            return true
        }
        return false
    }

    fun isChallengeHost(host: String): Boolean {
        val lower = host.lowercase()
        if (lower.isBlank()) return false
        return CHALLENGE_SUFFIXES.any { suffix ->
            lower == suffix || lower.endsWith(".$suffix")
        }
    }

    fun isAuthOrChallengeHost(host: String): Boolean {
        val lower = host.lowercase()
        if (lower.isBlank()) return false
        if (isChallengeHost(lower)) return true
        // Match regional Google Accounts redirects (e.g. accounts.google.ru/accounts/SetSID).
        if (GOOGLE_ACCOUNTS_REGEX.matches(lower)) return true
        return AUTH_SUFFIXES.any { suffix ->
            lower == suffix || lower.endsWith(".$suffix")
        }
    }

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val GOOGLE_ACCOUNTS_REGEX = Regex("^accounts\\.google\\.[a-z.]+$")

    private val CHALLENGE_SUFFIXES = listOf(
        "challenges.cloudflare.com",
        "turnstile.cloudflare.com",
        "static.cloudflareinsights.com",
        "recaptcha.net",
        "hcaptcha.com",
        "arkoselabs.com",
        "funcaptcha.com",
    )

    private val AUTH_SUFFIXES = listOf(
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
