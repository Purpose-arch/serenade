package dev.purpose.serenade.engine

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.adblock.CosmeticResources
import org.json.JSONObject

/**
 * Registers per-origin cosmetic CSS + uBO scriptlets via `DOCUMENT_START_SCRIPT`
 * so Blink applies hiding styles and anti-adblock scriptlets *before first paint*
 * on reloads and subsequent navigations to the same origin.
 *
 * Uses a bounded LRU map (max [MAX_ORIGINS]) to avoid unbounded `ScriptHandler` retention.
 */
class CosmeticScriptInstaller(
    private val maxOrigins: Int = MAX_ORIGINS,
) {
    private data class InstalledEntry(
        val payloadHash: Int,
        val handler: ScriptHandler,
    )

    private val entries = LinkedHashMap<String, InstalledEntry>(maxOrigins + 1, 0.75f, true)

    fun buildPayload(resources: CosmeticResources): String {
        if (resources.hideSelectors.isEmpty() && resources.injectedScript.isBlank()) return ""
        return buildString {
            if (resources.hideSelectors.isNotEmpty()) {
                val css = resources.hideSelectors
                    .asSequence()
                    .filter { it.isNotBlank() && !it.contains('{') && !it.contains('}') }
                    .joinToString(",")
                if (css.isNotEmpty()) {
                    val quotedCss = JSONObject.quote("$css{display:none!important;}")
                    append("(function(){var s=document.getElementById('__serenade_cosmetic');if(!s){s=document.createElement('style');s.id='__serenade_cosmetic';(document.head||document.documentElement).appendChild(s);}s.textContent=")
                    append(quotedCss)
                    append(";})();\n")
                }
            }
            if (resources.injectedScript.isNotBlank()) {
                append(resources.injectedScript)
            }
        }
    }

    /**
     * Installs or refreshes the per-origin `document-start` cosmetic script on [webView].
     * Must be called on the main/UI thread.
     */
    fun installForOrigin(webView: WebView, url: String, payload: String): Boolean {
        if (payload.isEmpty()) return false
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
        val origin = extractOriginRule(url) ?: return false
        val hash = payload.hashCode()

        synchronized(entries) {
            val existing = entries[origin]
            if (existing != null && existing.payloadHash == hash) {
                return true
            }
            existing?.let { runCatching { it.handler.remove() } }

            val handler = runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, payload, setOf(origin))
            }.getOrNull() ?: return false

            entries[origin] = InstalledEntry(hash, handler)
            while (entries.size > maxOrigins) {
                val it = entries.entries.iterator()
                if (!it.hasNext()) break
                val oldest = it.next()
                runCatching { oldest.value.handler.remove() }
                it.remove()
            }
            return true
        }
    }

    fun clear() {
        synchronized(entries) {
            for (entry in entries.values) {
                runCatching { entry.handler.remove() }
            }
            entries.clear()
        }
    }

    private fun extractOriginRule(url: String): String? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port
        return if (port > 0 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
            "$scheme://$host:$port"
        } else {
            "$scheme://$host"
        }
    }

    companion object {
        private const val MAX_ORIGINS = 16
    }
}
