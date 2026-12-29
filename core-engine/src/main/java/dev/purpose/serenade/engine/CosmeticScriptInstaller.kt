package dev.purpose.serenade.engine

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.adblock.CosmeticResources
import org.json.JSONArray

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
        val validSelectors = resources.hideSelectors
            .asSequence()
            .filter { it.isNotBlank() && !it.contains('{') && !it.contains('}') }
            .distinct()
            .toList()
        if (validSelectors.isEmpty() && resources.injectedScript.isBlank()) return ""

        return buildString {
            if (validSelectors.isNotEmpty()) {
                val jsonArray = JSONArray()
                for (sel in validSelectors) jsonArray.put(sel)
                // Insert rules in small chunks via CSSStyleSheet.insertRule() with per-selector
                // fallback on error so one invalid/unsupported selector never drops the whole sheet.
                append("(function(){try{var s=document.getElementById('__serenade_cosmetic');")
                append("if(!s){s=document.createElement('style');s.id='__serenade_cosmetic';")
                append("(document.head||document.documentElement).appendChild(s);}")
                append("var sh=s.sheet;if(!sh)return;")
                append("var list=")
                append(jsonArray.toString())
                append(";for(var i=0;i<list.length;i+=24){var ch=list.slice(i,i+24);")
                append("try{sh.insertRule(ch.join(',')+'{display:none!important;}',sh.cssRules.length);}catch(_){")
                append("for(var j=0;j<ch.length;j++){try{sh.insertRule(ch[j]+'{display:none!important;}',sh.cssRules.length);}catch(__){}}")
                append("}}}catch(_){}})();\n")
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
