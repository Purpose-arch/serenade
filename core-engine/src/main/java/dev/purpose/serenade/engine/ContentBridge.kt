package dev.purpose.serenade.engine

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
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
    private val windowStartMs = AtomicLong(0L)
    private val windowCount = AtomicInteger(0)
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
                if (!allowRate()) return@addWebMessageListener
                val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
                val type = obj.optString("type", "")
                if (type.isEmpty()) return@addWebMessageListener
                if (!isMainFrame && type in MAIN_FRAME_ONLY_TYPES) return@addWebMessageListener

                for (plugin in plugins) {
                    if (type in plugin.supportedTypes) {
                        if (plugin.requiresMainFrame && !isMainFrame) return@addWebMessageListener
                        plugin.onMessage(type, obj, sourceOrigin, isMainFrame, replyProxy)
                        return@addWebMessageListener
                    }
                }
                onMessage(type, obj, sourceOrigin, isMainFrame, replyProxy)
            }
            true
        }.getOrDefault(false)
    }

    private fun allowRate(): Boolean {
        val now = System.currentTimeMillis()
        while (true) {
            val start = windowStartMs.get()
            if (now - start >= RATE_WINDOW_MS) {
                if (windowStartMs.compareAndSet(start, now)) {
                    windowCount.set(1)
                    return true
                }
            } else {
                return windowCount.incrementAndGet() <= MAX_MESSAGES_PER_WINDOW
            }
        }
    }

    companion object {
        const val BRIDGE_NAME = "SerenadeContentBridge"
        private const val MAX_PAYLOAD_BYTES = 65_536
        private const val RATE_WINDOW_MS = 1_000L
        private const val MAX_MESSAGES_PER_WINDOW = 40

        val MAIN_FRAME_ONLY_TYPES = setOf(
            "element_rule_add",
            "element_rule_remove",
            "media_state",
            "pip_state",
            "spa_route",
            "edge_color",
            "ptr_state",
            "blob_download",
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
            val quoted = args.joinToString(",") { JSONObject.quote(it) }
            return "if(typeof $fnName==='function'){$fnName($quoted);}"
        }
    }
}
