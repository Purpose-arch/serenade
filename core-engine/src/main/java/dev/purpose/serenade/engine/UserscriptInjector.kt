package dev.purpose.serenade.engine

import android.content.Context
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.data.db.UserscriptEntity
import java.util.Collections
import java.util.WeakHashMap

/**
 * Injects GreasyFork-compatible `.user.js` scripts with mandatory `GM_addStyle`
 * / `GM_getValue` / `GM_setValue` polyfills only when enabled scripts exist.
 */
object UserscriptInjector {
    private const val MAX_PATTERN_LENGTH = 512
    private const val MAX_URL_LENGTH = 4096

    @Volatile
    private var cachedPolyfill: String? = null
    private val polyfillHandlers: MutableMap<WebView, ScriptHandler> =
        Collections.synchronizedMap(WeakHashMap())

    private fun getPolyfill(context: Context): String {
        cachedPolyfill?.let { return it }
        return EngineBootstrap.loadJsAsset(context, "gm_polyfill.js").also {
            if (it.isNotBlank()) cachedPolyfill = it
        }
    }

    fun installDocumentStartPolyfill(
        context: Context,
        webView: WebView,
        hasEnabledScripts: Boolean = false,
        enabledScripts: List<UserscriptEntity> = emptyList(),
    ) {
        uninstallDocumentStartPolyfill(webView)
        if (!hasEnabledScripts && enabledScripts.none { it.enabled }) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        val polyfill = getPolyfill(context)
        if (polyfill.isBlank()) return
        val origins = resolveAllowedOriginRules(enabledScripts)
        runCatching {
            val handler = WebViewCompat.addDocumentStartJavaScript(webView, polyfill, origins)
            polyfillHandlers[webView] = handler
        }
    }

    fun uninstallDocumentStartPolyfill(webView: WebView) {
        val existing = polyfillHandlers.remove(webView) ?: return
        runCatching { existing.remove() }
    }

    private fun resolveAllowedOriginRules(scripts: List<UserscriptEntity>): Set<String> {
        val enabled = scripts.filter { it.enabled }
        if (enabled.isEmpty()) return setOf("*")
        val origins = linkedSetOf<String>()
        for (script in enabled) {
            val meta = UserscriptMetadataParser.parse(script.source)
            val allPatterns = (script.matchPatterns.split('\n', ',') + meta.matches + meta.includes)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (allPatterns.isEmpty()) return setOf("*")
            for (pattern in allPatterns) {
                val origin = extractOriginRule(pattern) ?: return setOf("*")
                origins.add(origin)
            }
        }
        return if (origins.isEmpty()) setOf("*") else origins
    }

    private fun extractOriginRule(pattern: String): String? {
        if (pattern == "<all_urls>" || pattern.startsWith("*://")) return null
        val schemeEnd = pattern.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = pattern.substring(0, schemeEnd).lowercase(java.util.Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val rest = pattern.substring(schemeEnd + 3)
        val hostPart = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (hostPart.isBlank() || hostPart == "*") return null
        return "$scheme://$hostPart"
    }

    fun injectMatching(
        context: Context,
        webView: WebView,
        url: String,
        scripts: List<UserscriptEntity>,
        runAtFilter: String? = null,
    ) {
        if (scripts.isEmpty()) return
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
        val enabledScripts = scripts.filter { script ->
            if (!script.enabled) return@filter false
            val meta = UserscriptMetadataParser.parse(script.source)
            if (runAtFilter != null && meta.runAt != runAtFilter) return@filter false
            val matchText = buildString {
                append(script.matchPatterns)
                if (meta.matches.isNotEmpty()) { append('\n'); append(meta.matches.joinToString("\n")) }
                if (meta.includes.isNotEmpty()) { append('\n'); append(meta.includes.joinToString("\n")) }
            }
            if (!matches(url, matchText)) return@filter false
            if (meta.excludes.isNotEmpty() && matches(url, meta.excludes.joinToString("\n"))) return@filter false
            true
        }
        if (enabledScripts.isEmpty()) return
        val polyfill = getPolyfill(context)
        val combined = buildString {
            if (polyfill.isNotBlank()) {
                append("if(!window.__serenadeGmInstalled){")
                append(polyfill)
                append("}\n")
            }
            enabledScripts.forEach { script ->
                append("(function(){try{\n")
                append(script.source)
                append("\n}catch(e){console.warn('serenade userscript',e);}})();\n")
            }
        }
        webView.evaluateJavascript(combined, null)
    }

    fun matches(url: String, rawPatterns: String): Boolean {
        if (url.length > MAX_URL_LENGTH) return false
        val patterns = rawPatterns.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
        if (patterns.isEmpty()) return false
        return patterns.any { pattern ->
            if (pattern.length > MAX_PATTERN_LENGTH) return@any false
            val candidates = if (pattern.contains("://*.")) {
                listOf(pattern, pattern.replace("://*.", "://"))
            } else {
                listOf(pattern)
            }
            candidates.any { candidate -> globMatchesIgnoreCase(url, candidate) }
        }
    }

    /**
     * Linear-time two-pointer glob matcher supporting `*` and `?` (case-insensitive)
     * to eliminate ReDoS backtracking on complex `@match`/`@include` rules.
     */
    private fun globMatchesIgnoreCase(text: String, pattern: String): Boolean {
        var ti = 0
        var pi = 0
        var starIdx = -1
        var matchIdx = 0
        val tLen = text.length
        val pLen = pattern.length

        while (ti < tLen) {
            if (pi < pLen && (pattern[pi] == '?' || pattern[pi].equals(text[ti], ignoreCase = true))) {
                ti++
                pi++
            } else if (pi < pLen && pattern[pi] == '*') {
                starIdx = pi
                matchIdx = ti
                pi++
            } else if (starIdx != -1) {
                pi = starIdx + 1
                matchIdx++
                ti = matchIdx
            } else {
                return false
            }
        }

        while (pi < pLen && pattern[pi] == '*') {
            pi++
        }
        return pi == pLen
    }
}
