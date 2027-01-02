package dev.purpose.serenade.engine

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.purpose.serenade.adblock.CosmeticResources
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Registers per-origin cosmetic CSS + uBO scriptlets via `DOCUMENT_START_SCRIPT`
 * so Blink applies hiding styles and anti-adblock scriptlets *before first paint*
 * on reloads and subsequent navigations to the same origin.
 *
 * Uses:
 * - per-instance randomized `scriptKey` so pages cannot probe predictable IDs
 * - bounded LRU map (max [MAX_ORIGINS]) to avoid unbounded `ScriptHandler` retention
 * - self-healing `MutationObserver` to restore the `<style>` node if a page removes it
 * - length + SHA-256 comparison and explicit handler removal when rules become empty
 */
class CosmeticScriptInstaller(
    private val maxOrigins: Int = MAX_ORIGINS,
) {
    private data class InstalledEntry(
        val payloadLength: Int,
        val payloadSha256: String,
        val handler: ScriptHandler,
    )

    private val scriptKey = "__sg" + UUID.randomUUID().toString().replace("-", "").take(12)
    private val entries = LinkedHashMap<String, InstalledEntry>(maxOrigins + 1, 0.75f, true)

    fun buildPayload(resources: CosmeticResources, extraUserSelectors: List<String> = emptyList()): String {
        val validSelectors = (resources.hideSelectors + extraUserSelectors)
            .asSequence()
            .filter { isSafeSelector(it) }
            .distinct()
            .toList()
        if (validSelectors.isEmpty() && resources.injectedScript.isBlank()) return ""

        return buildString {
            if (validSelectors.isNotEmpty()) {
                val jsonArray = JSONArray()
                for (sel in validSelectors) jsonArray.put(sel)
                val qKey = JSONObject.quote(scriptKey)
                append("(function(__k){try{")
                append("var list=")
                append(jsonArray.toString())
                append(";function ensure(){var s=document.getElementById(__k);")
                append("if(!s){s=document.createElement('style');s.id=__k;s.setAttribute('data-s','1');")
                append("var root=document.head||document.documentElement;if(!root)return false;root.appendChild(s);}")
                append("var sh=s.sheet;if(!sh)return false;if(sh.cssRules.length>0)return true;")
                append("for(var i=0;i<list.length;i+=24){var ch=list.slice(i,i+24);")
                append("try{sh.insertRule(ch.join(',')+'{display:none!important;}',sh.cssRules.length);}catch(_){")
                append("for(var j=0;j<ch.length;j++){try{sh.insertRule(ch[j]+'{display:none!important;}',sh.cssRules.length);}catch(__){}}}}")
                append("return true;}ensure();")
                append("if(typeof MutationObserver==='function'&&!window[__k+'_o']){")
                append("var obsRoot=document.head||document.documentElement;")
                append("if(obsRoot){window[__k+'_o']=1;var t=0;new MutationObserver(function(){if(t)return;t=setTimeout(function(){t=0;if(!document.getElementById(__k))ensure();},120);})")
                append(".observe(obsRoot,{childList:true,subtree:false});}}")
                append("}catch(_){}})($qKey);\n")
            }
            if (resources.injectedScript.isNotBlank()) {
                append(resources.injectedScript)
            }
        }
    }

    /**
     * Installs or refreshes the per-origin `document-start` cosmetic script on [webView].
     * When [payload] is empty, removes any previously installed script for that origin.
     * Must be called on the main/UI thread.
     */
    fun installForOrigin(webView: WebView, url: String, payload: String): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return false
        val origin = extractOriginRule(url) ?: return false

        if (payload.isEmpty()) {
            synchronized(entries) {
                entries.remove(origin)?.let { runCatching { it.handler.remove() } }
            }
            return false
        }

        val length = payload.length
        val digest = sha256Hex(payload)

        synchronized(entries) {
            val existing = entries[origin]
            if (existing != null && existing.payloadLength == length && existing.payloadSha256 == digest) {
                return true
            }
            existing?.let { runCatching { it.handler.remove() } }

            val handler = runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, payload, setOf(origin))
            }.getOrNull() ?: return false

            entries[origin] = InstalledEntry(length, digest, handler)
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

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    private fun extractOriginRule(url: String): String? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port
        return if (port > 0 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
            "$scheme://$host:$port"
        } else {
            "$scheme://$host"
        }
    }

    companion object {
        private const val MAX_ORIGINS = 16
        private const val MAX_SELECTOR_LENGTH = 512
        const val USER_RULES_STYLE_ID = "__serenade_user_rules"

        fun isSafeSelector(selector: String): Boolean {
            if (selector.isBlank() || selector.length > MAX_SELECTOR_LENGTH) return false
            if (selector.contains('{') || selector.contains('}') || selector.contains(';')) return false
            if (selector.contains('\u0000') || selector.contains("/*") || selector.contains("*/")) return false
            return true
        }

        fun buildUserRulesScript(selectors: List<String>): String {
            val valid = selectors.asSequence()
                .filter { isSafeSelector(it) }
                .distinct()
                .toList()
            val arr = JSONArray(valid).toString()
            return "(function(){try{var id='$USER_RULES_STYLE_ID';var s=document.getElementById(id);" +
                "var list=$arr;if(!list.length){if(s)s.remove();return;}" +
                "if(!s){s=document.createElement('style');s.id=id;s.setAttribute('data-s','1');" +
                "var r=document.head||document.documentElement;if(!r)return;r.appendChild(s);}" +
                "s.textContent='';var sh=s.sheet;if(sh){for(var i=0;i<list.length;i++){try{sh.insertRule(list[i]+'{display:none!important;}',sh.cssRules.length);}catch(_){}}}" +
                "else{s.textContent=list.map(function(x){return x+'{display:none!important;}';}).join('\\n');}" +
                "}catch(_){}})();"
        }
    }
}
