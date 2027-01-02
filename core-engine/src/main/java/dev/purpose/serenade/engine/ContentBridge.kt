package dev.purpose.serenade.engine

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject

/**
 * Plugin contract modeled on `duckduckgo-android/js-messaging` so new content
 * features attach to the single origin-aware bridge without editing WebViewHost.
 */
interface MessageHandlerPlugin {
    val supportedTypes: Set<String>
    val requiresMainFrame: Boolean get() = true
    fun onMessage(
        type: String,
        payload: JSONObject,
        sourceOrigin: Uri,
        isMainFrame: Boolean,
        reply: JavaScriptReplyProxy?,
    )
}

/**
 * Origin-aware WebMessageListener bridge modeled after
 * `.ref/compose-webview/.../AndroidOriginAwareWebViewJsBridgeRuntime.kt`.
 *
 * Enforces:
 * - `isMainFrame` restriction for privileged browser commands
 * - payload size cap (`MAX_PAYLOAD_BYTES`)
 * - per-second rate limiting to protect Room and the main thread from abusive pages
 * - Promise-based reply envelope (`requestId` + `JavaScriptReplyProxy`)
 */
class ContentBridge(
    private val onMessage: (type: String, payload: JSONObject, sourceOrigin: Uri, isMainFrame: Boolean, reply: JavaScriptReplyProxy?) -> Unit,
) {
    private data class RateBucket(val windowStartMs: Long, val count: Int)
    private val rateBuckets = ConcurrentHashMap<String, RateBucket>()
    private val plugins = CopyOnWriteArrayList<MessageHandlerPlugin>()

    fun registerPlugin(plugin: MessageHandlerPlugin) {
        plugins.add(plugin)
    }

    fun unregisterPlugin(plugin: MessageHandlerPlugin) {
        plugins.remove(plugin)
    }

    fun install(webView: WebView, name: String = BRIDGE_NAME): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            return false
        }
        return runCatching {
            WebViewCompat.addWebMessageListener(
                webView,
                name,
                setOf("*"),
            ) { _, message: WebMessageCompat, sourceOrigin: Uri, isMainFrame: Boolean, replyProxy: JavaScriptReplyProxy ->
                val raw = message.data ?: return@addWebMessageListener
                if (raw.length > MAX_PAYLOAD_BYTES) return@addWebMessageListener
                if (raw.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) return@addWebMessageListener
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
                val type = obj.optString("type", "")
                if (type.isEmpty()) return@addWebMessageListener
                if (!allowRate(sourceOrigin, isMainFrame, type)) return@addWebMessageListener
                if (!isMainFrame && type in MAIN_FRAME_ONLY_TYPES) return@addWebMessageListener

                for (plugin in plugins) {
                    if (type in plugin.supportedTypes) {
                        if (plugin.requiresMainFrame && !isMainFrame) return@addWebMessageListener
                        plugin.onMessage(type, obj, sourceOrigin, isMainFrame, replyProxy)
                        return@addWebMessageListener
                    }
                }
                if (!isMainFrame && type !in IFRAME_ALLOWED_TYPES) return@addWebMessageListener
                onMessage(type, obj, sourceOrigin, isMainFrame, replyProxy)
            }
            true
        }.getOrDefault(false)
    }

    private fun allowRate(sourceOrigin: Uri, isMainFrame: Boolean, type: String): Boolean {
        val now = System.currentTimeMillis()
        if (rateBuckets.size > MAX_RATE_BUCKETS) {
            rateBuckets.entries.removeIf { now - it.value.windowStartMs >= RATE_WINDOW_MS }
            if (rateBuckets.size > MAX_RATE_BUCKETS) {
                rateBuckets.clear()
            }
        }
        val isBlobChunk = isMainFrame && type == "blob_download_chunk"
        val key = when {
            isBlobChunk -> "blob:$sourceOrigin"
            isMainFrame -> "main:$sourceOrigin"
            else -> "sub:$sourceOrigin"
        }
        val limit = when {
            isBlobChunk -> MAX_BLOB_CHUNKS_PER_WINDOW
            isMainFrame -> MAX_MESSAGES_PER_WINDOW
            else -> MAX_IFRAME_MESSAGES_PER_WINDOW
        }
        var allowed = false
        rateBuckets.compute(key) { _, existing ->
            if (existing == null || now - existing.windowStartMs >= RATE_WINDOW_MS) {
                allowed = true
                RateBucket(now, 1)
            } else {
                val nextCount = existing.count + 1
                allowed = nextCount <= limit
                existing.copy(count = nextCount)
            }
        }
        return allowed
    }

    companion object {
        const val BRIDGE_NAME = "SerenadeContentBridge"
        private const val MAX_PAYLOAD_BYTES = 65_536
        private const val RATE_WINDOW_MS = 1_000L
        private const val MAX_MESSAGES_PER_WINDOW = 40
        private const val MAX_BLOB_CHUNKS_PER_WINDOW = 200
        private const val MAX_IFRAME_MESSAGES_PER_WINDOW = 10
        private const val MAX_RATE_BUCKETS = 64
        private val SAFE_JS_FN_NAME_REGEX = Regex("^[A-Za-z_$][A-Za-z0-9_.$]*$")

        val IFRAME_ALLOWED_TYPES = setOf(
            "media_state_subframe",
        )

        val MAIN_FRAME_ONLY_TYPES = setOf(
            "element_rule_add",
            "element_rule_remove",
            "media_state",
            "pip_state",
            "spa_route",
            "edge_color",
            "ptr_state",
            "blob_download",
            "blob_download_start",
            "blob_download_chunk",
            "blob_download_end",
            "autoconsent_result",
            "clipboard_read_attempt",
        )

        /**
         * Sends a structured Promise-compatible reply back to JS over `JavaScriptReplyProxy`.
         */
        fun replyJson(
            replyProxy: JavaScriptReplyProxy?,
            requestId: String,
            ok: Boolean,
            data: Any? = null,
            error: String? = null,
        ) {
            if (replyProxy == null || requestId.isBlank()) return
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
            val envelope = JSONObject().apply {
                put("requestId", requestId)
                put("ok", ok)
                if (data != null) put("data", data)
                if (error != null) put("error", error)
            }.toString()
            runCatching { replyProxy.postMessage(envelope) }
        }

        /**
         * Builds a safe `evaluateJavascript` call with every string argument JSON-quoted.
         */
        fun buildSafeJsCall(fnName: String, vararg args: String): String {
            require(SAFE_JS_FN_NAME_REGEX.matches(fnName)) { "Unsafe JS function name: $fnName" }
            val quoted = args.joinToString(",") { JSONObject.quote(it) }
            return "if(typeof $fnName==='function'){$fnName($quoted);}"
        }
    }
}
