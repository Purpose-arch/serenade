package dev.purpose.serenade.engine

import android.content.Context
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.data.db.UserscriptEntity

/**
 * Injects GreasyFork-compatible `.user.js` scripts with mandatory `GM_addStyle`
 * / `GM_getValue` / `GM_setValue` polyfills.
 */
object UserscriptInjector {
    fun installDocumentStartPolyfill(context: Context, webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        val polyfill = EngineBootstrap.loadJsAsset(context, "gm_polyfill.js")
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
        val polyfill = EngineBootstrap.loadJsAsset(context, "gm_polyfill.js")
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
                val regex = buildString {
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
                runCatching { Regex(regex, RegexOption.IGNORE_CASE).matches(url) }.getOrDefault(false)
            }
        }
    }
}
