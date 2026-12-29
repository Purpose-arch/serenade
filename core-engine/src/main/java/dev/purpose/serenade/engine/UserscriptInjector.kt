package dev.purpose.serenade.engine

import android.content.Context
import android.util.LruCache
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.data.db.UserscriptEntity

/**
 * Injects GreasyFork-compatible `.user.js` scripts with mandatory `GM_addStyle`
 * / `GM_getValue` / `GM_setValue` polyfills only when enabled scripts exist.
 */
object UserscriptInjector {
    @Volatile
    private var cachedPolyfill: String? = null
    private val compiledPatternCache = LruCache<String, Regex>(128)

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
    ) {
        if (!hasEnabledScripts) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        val polyfill = getPolyfill(context)
        if (polyfill.isBlank()) return
        runCatching {
            WebViewCompat.addDocumentStartJavaScript(webView, polyfill, setOf("*"))
        }
    }

    fun injectMatching(
        context: Context,
        webView: WebView,
        url: String,
        scripts: List<UserscriptEntity>,
    ) {
        if (scripts.isEmpty()) return
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return
        val enabledScripts = scripts.filter { it.enabled && matches(url, it.matchPatterns) }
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
        val patterns = rawPatterns.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
        if (patterns.isEmpty()) return false
        return patterns.any { pattern ->
            val candidates = if (pattern.contains("://*.")) {
                listOf(pattern, pattern.replace("://*.", "://"))
            } else {
                listOf(pattern)
            }
            candidates.any { candidate ->
                val regex = synchronized(compiledPatternCache) {
                    compiledPatternCache.get(candidate) ?: buildPatternRegex(candidate).also {
                        compiledPatternCache.put(candidate, it)
                    }
                }
                regex.matches(url)
            }
        }
    }

    private fun buildPatternRegex(candidate: String): Regex {
        val expr = buildString(candidate.length + 16) {
            append('^')
            var prevStar = false
            for (ch in candidate) {
                when (ch) {
                    '*' -> {
                        if (!prevStar) {
                            append(".*")
                            prevStar = true
                        }
                    }
                    '?' -> {
                        append('.')
                        prevStar = false
                    }
                    '.', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                        append('\\')
                        append(ch)
                        prevStar = false
                    }
                    else -> {
                        append(ch)
                        prevStar = false
                    }
                }
            }
            append('$')
        }
        return runCatching { Regex(expr, RegexOption.IGNORE_CASE) }
            .getOrDefault(NEVER_MATCH_REGEX)
    }

    private val NEVER_MATCH_REGEX = Regex("a^")
}
