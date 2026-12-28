package dev.purpose.serenade.engine

import android.content.Context
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.data.db.UserscriptEntity
import java.util.concurrent.ConcurrentHashMap

/**
 * Injects GreasyFork-compatible `.user.js` scripts with mandatory `GM_addStyle`
 * / `GM_getValue` / `GM_setValue` polyfills only when enabled scripts exist.
 */
object UserscriptInjector {
    @Volatile
    private var cachedPolyfill: String? = null
    private val compiledPatternCache = ConcurrentHashMap<String, Regex>()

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
        val enabledScripts = scripts.filter { it.enabled && matches(url, it.matchPatterns) }
        if (enabledScripts.isEmpty()) return
        val polyfill = getPolyfill(context)
        enabledScripts.forEach { script ->
            val wrapped = "(function(){$polyfill\ntry{\n${script.source}\n}catch(e){console.warn('serenade userscript',e);}})();"
            webView.evaluateJavascript(wrapped, null)
        }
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
                val regex = compiledPatternCache.getOrPut(candidate) {
                    val expr = buildString {
                        append("^")
                        candidate.forEach { ch ->
                            when (ch) {
                                '*' -> append(".*")
                                '?' -> append(".")
                                '.', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                                    append('\\')
                                    append(ch)
                                }
                                else -> append(ch)
                            }
                        }
                        append("$")
                    }
                    runCatching { Regex(expr, RegexOption.IGNORE_CASE) }
                        .getOrDefault(Regex("a^"))
                }
                regex.matches(url)
            }
        }
    }
}
